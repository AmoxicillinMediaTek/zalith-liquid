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

import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.music.MusicLibrary
import com.movtery.zalithlauncher.game.music.MusicRepeatMode
import com.movtery.zalithlauncher.game.music.MusicTrack
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.lazyScrollWithBar
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidSlider
import com.movtery.zalithlauncher.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.Locale
import kotlin.math.roundToInt

private val PanelColor = Color(0xFF1C2431)
private val PanelContent = Color(0xFFE9EEF6)
private val SecondaryText = Color(0xFF9CA9BC)
private val AccentColor = Color(0xFF6DB6FF)
private val SongCardColor = Color(0xFF263141)

/**
 * 游戏内音乐播放器覆盖层。
 *
 * 布局沿用 Note Weaver 的双栏面板：左侧曲库、右侧正在播放与传输控制。
 * 游戏画面是 SurfaceView，无法参与 backdrop 采样，因此面板使用固定的深蓝灰表面；
 * 全屏遮罩会吞掉所有触摸，避免点击穿透到游戏与屏幕控制。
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
    val error by player.error.collectAsStateWithLifecycle()

    var importing by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<MusicTrack?>(null) }
    var seeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = visible) {
        viewModel.handleBack()
    }

    LaunchedEffect(visible) {
        if (!visible) {
            pendingDelete = null
            seeking = false
        }
    }

    // 悬浮层可见且正在播放时才轮询；拖动进度时暂停轮询，避免和手指抢位置
    LaunchedEffect(visible, isPlaying, seeking) {
        while (visible && isPlaying && !seeking) {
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
                importing = false
                player.refreshLibrary()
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
            // 触摸遮罩：吞掉所有点击，避免穿透到游戏与屏幕控制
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
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f),
                shape = RoundedCornerShape(40.dp),
                color = PanelColor.copy(alpha = 0.98f),
                contentColor = PanelContent,
                shadowElevation = 16.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LibraryPane(
                            modifier = Modifier
                                .width(300.dp)
                                .fillMaxHeight(),
                            library = library,
                            current = current,
                            isPlaying = isPlaying,
                            importing = importing,
                            refreshing = refreshing,
                            onPlay = { player.play(it) },
                            onDelete = { pendingDelete = it },
                            onBack = { viewModel.close() },
                            onRefresh = {
                                if (!refreshing) {
                                    refreshing = true
                                    scope.launch {
                                        player.revalidateLibrary()
                                        refreshing = false
                                    }
                                }
                            },
                            onImport = {
                                importLauncher.launch(
                                    arrayOf(
                                        "audio/mpeg",
                                        "audio/mp3",
                                        "audio/ogg",
                                        "application/ogg"
                                    )
                                )
                            }
                        )

                        VerticalDivider(color = Color.White.copy(alpha = 0.08f))

                        NowPlayingPane(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            current = current,
                            isPlaying = isPlaying,
                            position = position,
                            duration = duration,
                            volume = volume,
                            repeatMode = repeatMode,
                            seeking = seeking,
                            seekValue = seekValue,
                            onSeekValueChange = {
                                seeking = true
                                seekValue = it
                            },
                            onSeekFinished = {
                                player.seekTo(seekValue.toLong())
                                seeking = false
                            },
                            onPrevious = { player.previous() },
                            onToggle = { player.toggle() },
                            onNext = { player.next() },
                            onCycleRepeat = { player.cycleRepeatMode() },
                            onVolumeChange = { player.setVolume(it) },
                            onVolumeFinished = { player.saveVolume() }
                        )
                    }

                    // 关闭
                    IconButton(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(all = 8.dp),
                        onClick = { viewModel.close() }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            tint = PanelContent
                        )
                    }
                }
            }

            pendingDelete?.let { track ->
                DeleteConfirmDialog(
                    track = track,
                    onCancel = { pendingDelete = null },
                    onConfirm = {
                        player.deleteTrack(track)
                        pendingDelete = null
                    }
                )
            }
        }
    }
}

@Composable
private fun LibraryPane(
    library: List<MusicTrack>,
    current: MusicTrack?,
    isPlaying: Boolean,
    importing: Boolean,
    refreshing: Boolean,
    onPlay: (MusicTrack) -> Unit,
    onDelete: (MusicTrack) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                    tint = PanelContent
                )
            }
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.music_player_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (library.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp,
                            color = AccentColor
                        )
                    }
                    Text(
                        text = stringResource(R.string.music_player_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = PanelContent
                    )
                    Text(
                        text = stringResource(R.string.music_player_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    modifier = Modifier
                        .fadeEdge(listState)
                        .lazyScrollWithBar(listState)
                        .fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(library, key = { it.id }) { track ->
                        SongCard(
                            track = track,
                            isCurrent = track.id == current?.id,
                            isPlaying = isPlaying,
                            onPlay = { onPlay(track) },
                            onDelete = { onDelete(track) }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onRefresh,
                enabled = !refreshing
            ) {
                if (refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = AccentColor
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        tint = SecondaryText
                    )
                }
            }
        }

        OutlinedButton(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 8.dp)
                .fillMaxWidth()
                .height(48.dp),
            onClick = onImport,
            enabled = !importing,
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = PanelContent)
        ) {
            if (importing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = AccentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.music_player_importing))
            } else {
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.music_player_import))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongCard(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onDelete
            ),
        shape = shape,
        color = if (isCurrent) AccentColor.copy(alpha = 0.16f) else SongCardColor.copy(alpha = 0.6f),
        contentColor = PanelContent
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(
                track = track,
                isCurrent = isCurrent
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                    color = if (isCurrent) AccentColor else PanelContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = trackDescription(track),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (isCurrent && isPlaying) {
                Icon(
                    modifier = Modifier.size(14.dp),
                    painter = painterResource(R.drawable.ic_play_arrow_filled),
                    contentDescription = null,
                    tint = AccentColor
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = SecondaryText
            )
        }
    }
}

@Composable
private fun AlbumArt(
    track: MusicTrack,
    isCurrent: Boolean
) {
    val context = LocalContext.current
    var artwork by remember(track.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(track.id) {
        artwork = AlbumArtCache.load(context, track)
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isCurrent) AccentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)
            ),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = artwork
        if (bitmap != null) {
            Image(
                modifier = Modifier.fillMaxSize(),
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = if (isCurrent) AccentColor else SecondaryText
            )
        }
    }
}

@Composable
private fun NowPlayingPane(
    current: MusicTrack?,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    volume: Int,
    repeatMode: MusicRepeatMode,
    seeking: Boolean,
    seekValue: Float,
    onSeekValueChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onVolumeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var volumeExpanded by remember { mutableStateOf(false) }

    val shownPosition = if (seeking) seekValue.toLong() else position
    val sliderMax = duration.coerceAtLeast(1L).toFloat()

    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = current?.title ?: stringResource(R.string.music_player_no_song),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = PanelContent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            modifier = Modifier.padding(top = 4.dp),
            text = current?.let { trackDescription(it) }
                ?: stringResource(R.string.music_player_select_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(16.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            LiquidSlider(
                modifier = Modifier.fillMaxWidth(),
                value = { if (seeking) seekValue else position.toFloat() },
                onValueChange = onSeekValueChange,
                valueRange = 0f..sliderMax,
                enabled = current != null && duration > 0,
                onValueChangeFinished = onSeekFinished
            )

            Row(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = formatClock(shownPosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = SecondaryText
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatClock(duration),
                    style = MaterialTheme.typography.labelMedium,
                    color = SecondaryText
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedVisibility(
            visible = volumeExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_volume_down),
                    contentDescription = null,
                    tint = SecondaryText
                )
                LiquidSlider(
                    modifier = Modifier.weight(1f),
                    value = { volume.toFloat() },
                    onValueChange = { onVolumeChange(it.roundToInt()) },
                    valueRange = 0f..100f,
                    onValueChangeFinished = onVolumeFinished
                )
                Text(
                    text = "$volume%",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryText,
                    modifier = Modifier.width(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                RepeatButton(
                    mode = repeatMode,
                    onClick = onCycleRepeat
                )
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        modifier = Modifier.size(30.dp),
                        painter = painterResource(R.drawable.ic_skip_previous_filled),
                        contentDescription = stringResource(R.string.music_player_previous),
                        tint = PanelContent
                    )
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                FilledIconButton(
                    modifier = Modifier.size(64.dp),
                    onClick = onToggle,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentColor,
                        contentColor = PanelColor
                    )
                ) {
                    Icon(
                        modifier = Modifier.size(34.dp),
                        painter = painterResource(
                            if (isPlaying) R.drawable.ic_pause_filled
                            else R.drawable.ic_play_arrow_filled
                        ),
                        contentDescription = stringResource(
                            if (isPlaying) R.string.music_player_pause
                            else R.string.music_player_play
                        )
                    )
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(onClick = onNext) {
                    Icon(
                        modifier = Modifier.size(30.dp),
                        painter = painterResource(R.drawable.ic_skip_next_filled),
                        contentDescription = stringResource(R.string.music_player_next),
                        tint = PanelContent
                    )
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(onClick = { volumeExpanded = !volumeExpanded }) {
                    Icon(
                        modifier = Modifier.size(24.dp),
                        painter = painterResource(R.drawable.ic_volume_down),
                        contentDescription = stringResource(R.string.music_player_volume),
                        tint = if (volumeExpanded) AccentColor else PanelContent
                    )
                }
            }
        }
    }
}

@Composable
private fun RepeatButton(
    mode: MusicRepeatMode,
    onClick: () -> Unit
) {
    val active = mode != MusicRepeatMode.OFF
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_repeat),
                contentDescription = stringResource(R.string.music_player_repeat),
                tint = if (active) AccentColor else PanelContent
            )
        }

        if (mode == MusicRepeatMode.ONE) {
            Text(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 4.dp)
                    .background(AccentColor, CircleShape)
                    .padding(horizontal = 3.dp, vertical = 1.dp),
                text = "1",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = PanelColor
            )
        }
    }
}

@Composable
private fun DeleteConfirmDialog(
    track: MusicTrack,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onCancel
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.42f)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            color = PanelColor,
            contentColor = PanelContent,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.music_player_delete_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = SecondaryText)
                    ) {
                        Text(text = stringResource(R.string.generic_cancel))
                    }
                    TextButton(
                        onClick = onConfirm,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF7A7A))
                    ) {
                        Text(text = stringResource(R.string.generic_delete))
                    }
                }
            }
        }
    }
}

/**
 * 专辑封面缓存：只保留已解码的小图，避免滚动时反复读取文件。
 */
private object AlbumArtCache {
    private val cache = LruCache<String, ImageBitmap>(24)
    private val missing = Collections.synchronizedSet(mutableSetOf<String>())

    suspend fun load(context: android.content.Context, track: MusicTrack): ImageBitmap? {
        cache.get(track.id)?.let { return it }
        if (track.id in missing) return null
        return withContext(Dispatchers.IO) {
            val bytes = MusicLibrary.readEmbeddedPicture(context, track)
            val bitmap = bytes?.let { decode(it) }
            if (bitmap != null) {
                cache.put(track.id, bitmap)
            } else {
                missing.add(track.id)
            }
            bitmap
        }
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= 96 && bounds.outHeight / (sampleSize * 2) >= 96) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }
}

private fun trackDescription(track: MusicTrack): String {
    val artist = track.artist?.takeIf { it.isNotBlank() }
    if (artist != null) return artist

    val extension = track.fileName
        .substringAfterLast('.', "")
        .uppercase(Locale.US)
        .ifBlank { "AUDIO" }
    return "$extension • ${formatSize(track.size)}"
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatClock(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}
