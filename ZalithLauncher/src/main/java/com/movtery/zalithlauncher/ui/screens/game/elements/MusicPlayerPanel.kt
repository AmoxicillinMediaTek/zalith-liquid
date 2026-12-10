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

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.music.MusicLibrary
import com.movtery.zalithlauncher.game.music.MusicRepeatMode
import com.movtery.zalithlauncher.game.music.MusicTrack
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidButton
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidSlider
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 游戏内音乐播放器覆盖层。
 *
 * 使用纯半透明表面（游戏画面为 SurfaceView，无法参与 backdrop 采样），
 * 全屏遮罩吞掉所有触摸输入；播放/进度/曲库来自 [MusicPlayerViewModel]。
 */
@Composable
fun MusicPlayerPanel(viewModel: MusicPlayerViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = viewModel.player

    val visible by viewModel.visible.collectAsStateWithLifecycle()
    val library by player.library.collectAsStateWithLifecycle()
    val current by player.current.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val position by player.positionMs.collectAsStateWithLifecycle()
    val duration by player.durationMs.collectAsStateWithLifecycle()
    val volume by player.volume.collectAsStateWithLifecycle()
    val repeatMode by player.repeatMode.collectAsStateWithLifecycle()
    val shuffle by player.shuffle.collectAsStateWithLifecycle()
    val error by player.error.collectAsStateWithLifecycle()

    var importing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<MusicTrack?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = visible) {
        viewModel.handleBack()
    }

    //仅在悬浮层可见且正在播放时轮询进度
    LaunchedEffect(visible, isPlaying) {
        while (visible && isPlaying) {
            player.pollPosition()
            delay(250)
        }
    }

    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            player.consumeError()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            importing = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    MusicLibrary.importTracks(context, uris)
                }
                player.refreshLibrary()
                importing = false
                val message = if (result.imported == 0 && result.skipped == 0 && result.failed > 0) {
                    context.getString(R.string.music_player_import_failed)
                } else {
                    context.getString(
                        R.string.music_player_import_result,
                        result.imported,
                        result.skipped,
                        result.failed
                    )
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            //触摸遮罩：吞掉所有点击，避免穿透到游戏与屏幕控制
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {}
                    )
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .fillMaxHeight(0.86f),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false).copy(alpha = 0.95f),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(all = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    //标题栏
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.music_player_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        IconButton(onClick = { viewModel.close() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = null
                            )
                        }
                    }

                    //正在播放
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = current?.title ?: stringResource(R.string.music_player_no_song),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        current?.artist?.let { artist ->
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    //进度条
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatTime(if (dragging) dragValue.toLong() else position),
                            style = MaterialTheme.typography.labelSmall
                        )
                        LiquidSlider(
                            modifier = Modifier.weight(1f),
                            value = { if (dragging) dragValue else position.toFloat() },
                            onValueChange = { value ->
                                dragging = true
                                dragValue = value
                            },
                            onValueChangeFinished = {
                                player.seekTo(dragValue.toLong())
                                dragging = false
                            },
                            valueRange = 0f..(duration.coerceAtLeast(1L)).toFloat()
                        )
                        Text(
                            text = formatTime(duration),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    //传输控制
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransportButton(
                            modifier = Modifier.weight(1f),
                            iconRes = R.drawable.ic_skip_previous_filled,
                            contentDescription = stringResource(R.string.music_player_previous),
                            onClick = { player.previous() }
                        )
                        TransportButton(
                            modifier = Modifier.weight(1f),
                            iconRes = if (isPlaying) R.drawable.ic_pause_filled else R.drawable.ic_play_arrow_filled,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.music_player_pause else R.string.music_player_play
                            ),
                            onClick = { player.toggle() }
                        )
                        TransportButton(
                            modifier = Modifier.weight(1f),
                            iconRes = R.drawable.ic_skip_next_filled,
                            contentDescription = stringResource(R.string.music_player_next),
                            onClick = { player.next() }
                        )
                        TransportButton(
                            modifier = Modifier.weight(1f),
                            iconRes = if (repeatMode == MusicRepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                            contentDescription = stringResource(R.string.music_player_repeat),
                            tint = if (repeatMode == MusicRepeatMode.OFF) null else MaterialTheme.colorScheme.primary,
                            onClick = { player.cycleRepeatMode() }
                        )
                        TransportButton(
                            modifier = Modifier.weight(1f),
                            iconRes = R.drawable.ic_shuffle,
                            contentDescription = stringResource(R.string.music_player_shuffle),
                            tint = if (shuffle) MaterialTheme.colorScheme.primary else null,
                            onClick = { player.setShuffle(!shuffle) }
                        )
                    }

                    //音量
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.music_player_volume),
                            style = MaterialTheme.typography.labelMedium
                        )
                        LiquidSlider(
                            modifier = Modifier.weight(1f),
                            value = { volume.toFloat() },
                            onValueChange = { player.setVolume(it.toInt()) },
                            valueRange = 0f..100f
                        )
                        Text(
                            text = "$volume%",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    //导入
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidButton(
                            onClick = {
                                importLauncher.launch(
                                    arrayOf(
                                        "audio/mpeg",
                                        "audio/mp3",
                                        "audio/ogg",
                                        "application/ogg",
                                        "audio/*",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !importing
                        ) {
                            Text(text = stringResource(R.string.music_player_import))
                        }
                        if (importing) {
                            Text(
                                text = stringResource(R.string.music_player_importing),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider()

                    //曲库
                    if (library.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.music_player_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(library, key = { it.id }) { track ->
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = track.id == current?.id,
                                    isPlaying = isPlaying,
                                    onPlay = { player.play(track) },
                                    onDelete = { pendingDelete = track }
                                )
                            }
                        }
                    }
                }
            }

            //删除确认（组合内，非窗口对话框）
            pendingDelete?.let { track ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { pendingDelete = null }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = cardColor(false),
                        contentColor = onCardColor(),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = {}
                            )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.music_player_delete_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.music_player_delete_message, track.title),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                            ) {
                                LiquidButton(onClick = { pendingDelete = null }) {
                                    Text(text = stringResource(R.string.generic_cancel))
                                }
                                LiquidButton(
                                    onClick = {
                                        player.deleteTrack(track)
                                        pendingDelete = null
                                    }
                                ) {
                                    Text(text = stringResource(R.string.generic_delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    LiquidButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            modifier = Modifier.size(20.dp),
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MusicTrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCurrent) {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            track.artist?.let { artist ->
                Text(
                    text = artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = formatTime(track.durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        IconButton(onClick = onDelete) {
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(R.drawable.ic_delete_outlined),
                contentDescription = stringResource(R.string.generic_delete)
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
