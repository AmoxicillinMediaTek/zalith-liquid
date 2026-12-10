/*
 * Zalith Liquid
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
 *
 * iOS 26 slider design ported from Kyant0/AndroidLiquidGlass (Apache-2.0), tag 2.0.2.
 */

package com.movtery.zalithlauncher.ui.liquidglass.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.movtery.zalithlauncher.ui.liquidglass.GlassTier
import com.movtery.zalithlauncher.ui.liquidglass.LocalGlassBackdrop
import com.movtery.zalithlauncher.ui.liquidglass.LocalGlassTier
import com.movtery.zalithlauncher.ui.liquidglass.utils.DampedDragAnimation
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest

private fun sliderAccentColor(isLightTheme: Boolean): Color =
    if (isLightTheme) Color(0xFF0088FF) else Color(0xFF0091FF)

private fun sliderTrackColor(isLightTheme: Boolean): Color =
    if (isLightTheme) Color(0xFF787878).copy(0.2f) else Color(0xFF787880).copy(0.36f)

/**
 * iOS 26 slider。
 *
 * 手势挂在不移动的容器上（整条宽度、最小 48dp 高），不再挂在会跟随手指位移的拇指上，
 * 因此指针坐标不会随拇指移动而收缩；每个移动事件都按绝对坐标计算并消费，父级滚动容器
 * 无法抢走手势。[DampedDragAnimation] 只负责按压、果冻和弹簧视觉。
 */
@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    visibilityThreshold: Float = 0.01f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val tier = LocalGlassTier.current
    val useGlass = enabled && tier == GlassTier.FULL && backdrop != null

    val isLightTheme = !isSystemInDarkTheme()
    val accentColor = sliderAccentColor(isLightTheme)
    val trackColor = sliderTrackColor(isLightTheme)

    val animationScope = rememberCoroutineScope()
    val dampedDragAnimation = remember(animationScope, useGlass, valueRange, visibilityThreshold) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = value().coerceIn(valueRange),
            valueRange = valueRange,
            visibilityThreshold = visibilityThreshold,
            initialScale = 1f,
            pressedScale = if (useGlass) 1.5f else 1.15f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> }
        )
    }

    var isDragging by remember { mutableStateOf(false) }

    val currentValue by rememberUpdatedState(value)
    val currentRange by rememberUpdatedState(valueRange)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentIsLtr by rememberUpdatedState(
        LocalLayoutDirection.current == LayoutDirection.Ltr
    )

    // 外部值（例如音乐播放进度轮询）只在非拖动状态下同步；拖动期间以手指为准
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { currentValue() }
            .collectLatest { externalValue ->
                if (!isDragging && dampedDragAnimation.targetValue != externalValue) {
                    dampedDragAnimation.updateValue(externalValue)
                }
            }
    }

    val gestureModifier = if (enabled) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()

                val width = size.width.toFloat().coerceAtLeast(1f)

                fun fractionOf(x: Float): Float {
                    val position = if (currentIsLtr) x else width - x
                    return (position / width).coerceIn(0f, 1f)
                }

                fun valueOf(fraction: Float): Float {
                    val range = currentRange
                    return range.start + fraction * (range.endInclusive - range.start)
                }

                fun emit(fraction: Float) {
                    val coerced = fraction.coerceIn(0f, 1f)
                    dampedDragAnimation.dragToValue(valueOf(coerced))
                    currentOnValueChange(valueOf(coerced))
                }

                // 按在拇指附近时记住手指与拇指中心的偏移，避免拇指瞬移
                val thumbFraction = dampedDragAnimation.progress.coerceIn(0f, 1f)
                val downFraction = fractionOf(down.position.x)
                val grabOffset =
                    if (abs(downFraction - thumbFraction) * width <= 24.dp.toPx()) {
                        downFraction - thumbFraction
                    } else {
                        0f
                    }

                isDragging = true
                dampedDragAnimation.press()
                emit(downFraction - grabOffset)

                var lastFraction = (downFraction - grabOffset).coerceIn(0f, 1f)

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    change.consume()
                    val fraction = (fractionOf(change.position.x) - grabOffset).coerceIn(0f, 1f)
                    if (fraction != lastFraction) {
                        lastFraction = fraction
                        emit(fraction)
                    }
                }

                // 结束时对齐最终值，然后恢复外部同步
                dampedDragAnimation.dragToValue(valueOf(lastFraction))
                isDragging = false
                dampedDragAnimation.release()
                // 抬起与取消都视为一次完整操作，调用方在此提交 seek / 持久化
                currentOnValueChangeFinished?.invoke()
            }
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 48.dp)
            .then(gestureModifier),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = constraints.maxWidth
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val progress = dampedDragAnimation.progress.coerceIn(0f, 1f)

        if (useGlass && backdrop != null) {
            val trackBackdrop = rememberLayerBackdrop()
            Box(Modifier.layerBackdrop(trackBackdrop)) {
                SliderTrack(progress, trackColor, accentColor)
            }
            SliderGlassThumb(
                progress = progress,
                trackWidth = trackWidth,
                isLtr = isLtr,
                backdrop = backdrop,
                trackBackdrop = trackBackdrop,
                dampedDragAnimation = dampedDragAnimation
            )
        } else {
            SliderTrack(progress, trackColor, accentColor)
            SliderPlainThumb(
                modifier = Modifier.semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(currentValue(), valueRange)
                },
                progress = progress,
                trackWidth = trackWidth,
                isLtr = isLtr,
                dampedDragAnimation = dampedDragAnimation
            )
        }
    }
}

@Composable
private fun SliderTrack(
    progress: Float,
    trackColor: Color,
    accentColor: Color
) {
    Box {
        Box(
            Modifier
                .clip(CircleShape)
                .background(trackColor)
                .height(6f.dp)
                .fillMaxWidth()
        )

        Box(
            Modifier
                .clip(CircleShape)
                .background(accentColor)
                .height(6f.dp)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val width = (constraints.maxWidth * progress).fastRoundToInt()
                    layout(width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
        )
    }
}

@Composable
private fun SliderPlainThumb(
    modifier: Modifier = Modifier,
    progress: Float,
    trackWidth: Int,
    isLtr: Boolean,
    dampedDragAnimation: DampedDragAnimation
) {
    Box(
        modifier
            .graphicsLayer {
                translationX =
                    (-size.width / 2f + trackWidth * progress)
                        .fastCoerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) *
                        if (isLtr) 1f else -1f
                val press = dampedDragAnimation.pressProgress
                scaleX = 1f + 0.15f * press
                scaleY = 1f + 0.15f * press
            }
            .shadow(4.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .drawBehind { drawRect(Color.White) }
            .size(40f.dp, 24f.dp)
    )
}

@Composable
private fun SliderGlassThumb(
    progress: Float,
    trackWidth: Int,
    isLtr: Boolean,
    backdrop: Backdrop,
    trackBackdrop: LayerBackdrop,
    dampedDragAnimation: DampedDragAnimation
) {
    Box(
        Modifier
            .graphicsLayer {
                translationX =
                    (-size.width / 2f + trackWidth * progress)
                        .fastCoerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) *
                        if (isLtr) 1f else -1f
            }
            .drawBackdrop(
                backdrop = rememberCombinedBackdrop(
                    backdrop,
                    rememberBackdrop(trackBackdrop) { drawBackdrop ->
                        val pressProgress = dampedDragAnimation.pressProgress
                        val scaleX = lerp(2f / 3f, 1f, pressProgress)
                        val scaleY = lerp(0f, 1f, pressProgress)
                        scale(scaleX, scaleY) {
                            drawBackdrop()
                        }
                    }
                ),
                shape = { CircleShape },
                effects = {
                    val pressProgress = dampedDragAnimation.pressProgress
                    blur(8f.dp.toPx() * (1f - pressProgress))
                    lens(
                        10f.dp.toPx() * pressProgress,
                        14f.dp.toPx() * pressProgress,
                        chromaticAberration = true
                    )
                },
                highlight = {
                    val pressProgress = dampedDragAnimation.pressProgress
                    Highlight.Ambient.copy(
                        width = Highlight.Ambient.width / 1.5f,
                        blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                        alpha = pressProgress
                    )
                },
                shadow = {
                    Shadow(
                        radius = 4f.dp,
                        color = Color.Black.copy(alpha = 0.05f)
                    )
                },
                innerShadow = {
                    val pressProgress = dampedDragAnimation.pressProgress
                    InnerShadow(
                        radius = 4f.dp * pressProgress,
                        alpha = pressProgress
                    )
                },
                layerBlock = {
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                },
                onDrawSurface = {
                    val pressProgress = dampedDragAnimation.pressProgress
                    drawRect(Color.White.copy(alpha = 1f - pressProgress))
                }
            )
            .size(40f.dp, 24f.dp)
    )
}
