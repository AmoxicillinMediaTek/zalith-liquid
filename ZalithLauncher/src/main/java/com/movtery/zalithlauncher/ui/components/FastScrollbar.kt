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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 日志查看器使用的快速滚动条。
 *
 * 覆盖在内容末尾边缘（RTL 自动镜像），静止时保留一条完整的触摸热区，
 * 拖动或点击轨道可快速跳转到对应行。
 */
@Composable
fun FastScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val canScroll by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            layoutInfo.totalItemsCount > 0 && (listState.canScrollForward || listState.canScrollBackward)
        }
    }
    val totalItems by remember(listState) {
        derivedStateOf { listState.layoutInfo.totalItemsCount }
    }
    val visibleItems by remember(listState) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.size }
    }
    val scrollFraction by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) {
                0f
            } else {
                val first = info.visibleItemsInfo.firstOrNull()
                if (first == null) {
                    0f
                } else {
                    val index = listState.firstVisibleItemIndex
                    val itemSize = first.size.coerceAtLeast(1)
                    val partial = (listState.firstVisibleItemScrollOffset.toFloat() / itemSize)
                        .coerceIn(0f, 1f)
                    ((index + partial) / (total - 1)).coerceIn(0f, 1f)
                }
            }
        }
    }

    var trackHeightPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragLine by remember { mutableIntStateOf(1) }
    var visible by remember { mutableStateOf(false) }
    var bubbleHeightPx by remember { mutableIntStateOf(0) }
    val scrollJobRef = remember { mutableStateOf<Job?>(null) }

    val minThumbHeightPx = with(density) { 40.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx > 0 && totalItems > 0) {
        max(minThumbHeightPx, trackHeightPx * visibleItems.toFloat() / totalItems.toFloat())
            .coerceAtMost(trackHeightPx.toFloat())
    } else {
        0f
    }

    val currentTrackHeight by rememberUpdatedState(trackHeightPx)
    val currentThumbHeight by rememberUpdatedState(thumbHeightPx)
    val currentTotal by rememberUpdatedState(totalItems)
    val currentFraction by rememberUpdatedState(scrollFraction)
    val currentListState by rememberUpdatedState(listState)

    LaunchedEffect(listState.isScrollInProgress, dragging) {
        if (listState.isScrollInProgress || dragging) {
            visible = true
        } else {
            delay(1500)
            visible = false
        }
    }

    val fadeAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 150 else 300),
        label = "fastScrollbarAlpha"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) 8.dp else 6.dp,
        label = "fastScrollbarThumbWidth"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (dragging) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        },
        label = "fastScrollbarThumbColor"
    )
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
            )
            .width(28.dp)
    ) {
        if (canScroll) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { trackHeightPx = it.height }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val trackHeight = currentTrackHeight
                            val thumbHeight = currentThumbHeight
                            val total = currentTotal
                            if (trackHeight <= 0f || thumbHeight <= 0f || total <= 1) {
                                return@awaitEachGesture
                            }

                            val maxOffset = (trackHeight - thumbHeight).coerceAtLeast(0f)
                            val currentThumbTop = currentFraction * maxOffset
                            val onThumb = down.position.y in currentThumbTop..(currentThumbTop + thumbHeight)
                            // 按在滑块上时保留抓取偏移，点击轨道时让滑块中心对齐触点
                            val grabOffset = if (onThumb) {
                                down.position.y - currentThumbTop
                            } else {
                                thumbHeight / 2f
                            }

                            dragging = true
                            visible = true
                            down.consume()

                            fun jumpTo(y: Float) {
                                val top = y - grabOffset
                                val fraction = if (maxOffset <= 0f) {
                                    0f
                                } else {
                                    (top / maxOffset).coerceIn(0f, 1f)
                                }
                                val index = (fraction * (total - 1))
                                    .roundToInt()
                                    .coerceIn(0, total - 1)
                                dragLine = index + 1
                                scrollJobRef.value?.cancel()
                                scrollJobRef.value = coroutineScope.launch {
                                    currentListState.scrollToItem(index)
                                }
                            }

                            try {
                                jumpTo(down.position.y)
                                val pointerId = down.id
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    jumpTo(change.position.y)
                                    change.consume()
                                }
                            } finally {
                                dragging = false
                            }
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(4.dp)
                        .graphicsLayer { alpha = fadeAlpha }
                        .background(
                            color = trackColor,
                            shape = RoundedCornerShape(2.dp)
                        )
                )

                if (totalItems > 0) {
                    val thumbOffsetY = (scrollFraction * (trackHeightPx - thumbHeightPx)).roundToInt()
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset { IntOffset(x = 0, y = thumbOffsetY) }
                            .width(thumbWidth)
                            .height(with(density) { thumbHeightPx.toDp() })
                            .graphicsLayer { alpha = fadeAlpha }
                            .background(
                                color = thumbColor,
                                shape = RoundedCornerShape(4.dp)
                            )
                    )

                    if (dragging) {
                        val bubbleOffsetX = with(density) {
                            (thumbWidth + 8.dp).roundToPx()
                        } * if (layoutDirection == LayoutDirection.Ltr) -1 else 1
                        val bubbleY = if (bubbleHeightPx > 0) {
                            (thumbOffsetY + (thumbHeightPx - bubbleHeightPx) / 2f)
                                .roundToInt()
                                .coerceIn(0, max(0, trackHeightPx - bubbleHeightPx))
                        } else {
                            thumbOffsetY
                        }
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset { IntOffset(x = bubbleOffsetX, y = bubbleY) }
                                .onSizeChanged { bubbleHeightPx = it.height },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 2.dp
                        ) {
                            Text(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                text = stringResource(
                                    R.string.log_viewer_scrollbar_line,
                                    dragLine.coerceIn(1, totalItems),
                                    totalItems
                                ),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}
