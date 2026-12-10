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

package com.movtery.zalithlauncher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.movtery.zalithlauncher.game.music.InGameMusicPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 游戏内音乐播放器的持有者（绑定游戏 Activity 的生命周期）。
 */
class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    val player = InGameMusicPlayer(application)

    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    fun open() {
        player.refreshLibrary()
        _visible.value = true
    }

    fun close() {
        player.saveVolume()
        _visible.value = false
    }

    fun handleBack(): Boolean {
        if (!_visible.value) return false
        close()
        return true
    }

    fun onBackground() = player.onBackground()

    fun onForeground() = player.onForeground()

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}
