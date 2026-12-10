/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.music

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.movtery.zalithlauncher.setting.GameUiSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

private const val TAG = "InGameMusicPlayer"

enum class MusicRepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): MusicRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

/**
 * 游戏内音乐播放器。
 *
 * - 使用 [MediaPlayer]，[AudioAttributes] 为 USAGE_GAME + CONTENT_TYPE_MUSIC；
 * - 不申请音频焦点，游戏自身的 OpenAL 音频继续播放并与音乐混合；
 * - 只存在于游戏进程，曲库通过磁盘共享；
 * - 播放/进度通过 StateFlow 暴露；后台时暂停，返回时恢复，销毁时释放。
 */
class InGameMusicPlayer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _library = MutableStateFlow<List<MusicTrack>>(emptyList())
    val library: StateFlow<List<MusicTrack>> = _library.asStateFlow()

    private val _current = MutableStateFlow<MusicTrack?>(null)
    val current: StateFlow<MusicTrack?> = _current.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _volume = MutableStateFlow(GameUiSettings.musicVolume.flow.value.coerceIn(0, 100))
    val volume: StateFlow<Int> = _volume.asStateFlow()

    private val _repeatMode = MutableStateFlow(
        MusicRepeatMode.entries.getOrElse(GameUiSettings.musicRepeatMode.flow.value) { MusicRepeatMode.OFF }
    )
    val repeatMode: StateFlow<MusicRepeatMode> = _repeatMode.asStateFlow()

    private val _shuffle = MutableStateFlow(GameUiSettings.musicShuffle.flow.value)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var player: MediaPlayer? = null
    private var pausedForBackground = false
    private var released = false

    init {
        active = this
        _library.value = MusicLibrary.load(context)
    }

    companion object {
        @Volatile
        private var active: InGameMusicPlayer? = null

        /**
         * 释放当前进程中已创建的音乐播放器（如果存在）。
         * 不会创建新的播放器；可安全地重复调用。
         */
        fun releaseActive() {
            active?.release()
        }
    }

    fun refreshLibrary() {
        _library.value = MusicLibrary.load(context)
    }

    fun consumeError() {
        _error.value = null
    }

    fun play(track: MusicTrack) {
        val file = MusicLibrary.trackFile(context, track)
        if (!file.isFile) {
            _error.value = "File not found: ${track.fileName}"
            return
        }
        val mediaPlayer = ensurePlayer() ?: return
        _current.value = track
        _positionMs.value = 0L
        _durationMs.value = track.durationMs
        runCatching {
            mediaPlayer.reset()
            mediaPlayer.setDataSource(file.absolutePath)
            mediaPlayer.prepareAsync()
        }.onFailure { onPlaybackError(it) }
    }

    fun toggle() {
        val mediaPlayer = player
        if (_current.value == null || mediaPlayer == null) {
            val first = _library.value.firstOrNull() ?: return
            if (_current.value == null) play(first) else play(_current.value!!)
            return
        }
        try {
            if (mediaPlayer.isPlaying) {
                mediaPlayer.pause()
                _isPlaying.value = false
            } else {
                mediaPlayer.start()
                _isPlaying.value = true
            }
        } catch (e: IllegalStateException) {
            onPlaybackError(e)
        }
    }

    fun next() = skip(forward = true)
    fun previous() = skip(forward = false)

    private fun skip(forward: Boolean) {
        val list = _library.value
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == _current.value?.id }
        if (_shuffle.value && list.size > 1) {
            var random = index
            while (random == index) random = kotlin.random.Random.nextInt(list.size)
            play(list[random])
            return
        }
        val target = if (forward) {
            when {
                index < 0 -> 0
                index + 1 < list.size -> index + 1
                _repeatMode.value == MusicRepeatMode.ALL -> 0
                else -> -1
            }
        } else {
            when {
                index <= 0 -> if (_repeatMode.value == MusicRepeatMode.ALL) list.lastIndex else 0
                else -> index - 1
            }
        }
        if (target < 0) stop() else play(list[target])
    }

    fun seekTo(positionMs: Long) {
        val mediaPlayer = player ?: return
        runCatching {
            mediaPlayer.seekTo(positionMs.toInt())
            _positionMs.value = positionMs
        }.onFailure { onPlaybackError(it) }
    }

    fun pollPosition() {
        val mediaPlayer = player ?: return
        if (!_isPlaying.value) return
        runCatching {
            _positionMs.value = mediaPlayer.currentPosition.toLong()
            mediaPlayer.duration.takeIf { it > 0 }?.let { _durationMs.value = it.toLong() }
        }
    }

    fun setVolume(value: Int) {
        val v = value.coerceIn(0, 100)
        _volume.value = v
        runCatching { player?.setVolume(v / 100f, v / 100f) }
        GameUiSettings.musicVolume.save(v)
    }

    fun setRepeatMode(mode: MusicRepeatMode) {
        _repeatMode.value = mode
        GameUiSettings.musicRepeatMode.save(mode.ordinal)
    }

    fun cycleRepeatMode() = setRepeatMode(_repeatMode.value.next())

    fun setShuffle(enabled: Boolean) {
        _shuffle.value = enabled
        GameUiSettings.musicShuffle.save(enabled)
    }

    fun deleteTrack(track: MusicTrack) {
        if (_current.value?.id == track.id) {
            stop()
            _current.value = null
        }
        MusicLibrary.delete(context, track)
        refreshLibrary()
    }

    private fun stop() {
        _isPlaying.value = false
        _positionMs.value = 0L
        runCatching {
            player?.let {
                it.reset()
                it.setAudioAttributes(audioAttributes())
            }
        }
    }

    private fun ensurePlayer(): MediaPlayer? {
        player?.let { return it }
        return runCatching {
            MediaPlayer().apply {
                setAudioAttributes(audioAttributes())
                setVolume(_volume.value / 100f, _volume.value / 100f)
                setOnPreparedListener { mp ->
                    _durationMs.value = mp.duration.toLong().coerceAtLeast(0L)
                    mp.setVolume(_volume.value / 100f, _volume.value / 100f)
                    mp.start()
                    _isPlaying.value = true
                }
                setOnCompletionListener { onCompletion() }
                setOnErrorListener { _, what, extra ->
                    onPlaybackError(IllegalStateException("MediaPlayer error ($what/$extra)"))
                    true
                }
            }.also { player = it }
        }.onFailure { onPlaybackError(it) }.getOrNull()
    }

    private fun onCompletion() {
        when (_repeatMode.value) {
            MusicRepeatMode.ONE -> {
                runCatching {
                    player?.seekTo(0)
                    player?.start()
                    _isPlaying.value = true
                }
            }
            else -> skip(forward = true)
        }
    }

    private fun onPlaybackError(throwable: Throwable) {
        Logger.warning(TAG, "Music playback error, skipping", throwable)
        _error.value = throwable.message ?: "Playback error"
        _isPlaying.value = false
        // 跳转到下一首；若仅一首歌则停止
        if (_library.value.size > 1) {
            skip(forward = true)
        } else {
            stop()
        }
    }

    private fun audioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    /** 游戏 Activity 进入后台：仅暂停（保留播放意图），返回时恢复。 */
    fun onBackground() {
        if (_isPlaying.value) {
            pausedForBackground = true
            runCatching { player?.pause() }
        }
    }

    fun onForeground() {
        if (pausedForBackground) {
            pausedForBackground = false
            runCatching {
                player?.start()
                _isPlaying.value = true
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        if (active === this) active = null
        scope.cancel()
        runCatching { player?.release() }
        player = null
        _isPlaying.value = false
    }
}
