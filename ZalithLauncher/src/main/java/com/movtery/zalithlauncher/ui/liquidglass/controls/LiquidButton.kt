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
 * iOS 26 button design ported from Kyant0/AndroidLiquidGlass (Apache-2.0), tag 2.0.2.
 */

package com.movtery.zalithlauncher.ui.liquidglass.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.movtery.zalithlauncher.ui.liquidglass.GlassTier
import com.movtery.zalithlauncher.ui.liquidglass.LocalGlassBackdrop
import com.movtery.zalithlauncher.ui.liquidglass.LocalGlassTier
import com.movtery.zalithlauncher.ui.liquidglass.glass
import com.movtery.zalithlauncher.ui.liquidglass.utils.InteractiveHighlight
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * iOS 26 capsule button. [LocalGlassTier] chooses the implementation:
 * FULL = full interactive jelly + lens, LITE = translucent capsule with press scale,
 * NONE = plain translucent capsule. Geometry is identical in every tier.
 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    isInteractive: Boolean = true,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit
) {
    // 游戏内覆盖层会提供 NONE，强制纯色控件；启动器界面使用自动检测的档位
    val tier = LocalGlassTier.current
    when {
        !enabled -> PlainLiquidButton(onClick, modifier, enabled, onLongClick, tint, surfaceColor, content)

        tier == GlassTier.FULL && backdrop != null && isInteractive ->
            FullLiquidButton(onClick, backdrop, modifier, enabled, onLongClick, tint, surfaceColor, content)

        tier != GlassTier.NONE ->
            PressLiquidButton(onClick, modifier, enabled, onLongClick, tint, surfaceColor, useGlass = true, content)

        else ->
            PlainLiquidButton(onClick, modifier, enabled, onLongClick, tint, surfaceColor, content)
    }
}

private fun resolvedSurfaceColor(tint: Color, surfaceColor: Color): Color = when {
    tint.isSpecified -> tint
    surfaceColor.isSpecified -> surfaceColor
    else -> Color.Unspecified
}

@Composable
private fun FullLiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier,
    enabled: Boolean,
    onLongClick: (() -> Unit)?,
    tint: Color,
    surfaceColor: Color,
    content: @Composable RowScope.() -> Unit
) {
    val animationScope = rememberCoroutineScope()

    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope
        )
    }

    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(2f.dp.toPx())
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                layerBlock = {
                    val width = size.width
                    val height = size.height

                    val progress = interactiveHighlight.pressProgress
                    val scale = lerp(1f, 1f + 4f.dp.toPx() / size.height, progress)

                    val maxOffset = size.minDimension
                    val initialDerivative = 0.05f
                    val offset = interactiveHighlight.offset
                    translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                    translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)

                    val maxDragScale = 4f.dp.toPx() / size.height
                    val offsetAngle = atan2(offset.y, offset.x)
                    scaleX =
                        scale +
                                maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension) *
                                (width / height).fastCoerceAtMost(1f)
                    scaleY =
                        scale +
                                maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension) *
                                (height / width).fastCoerceAtMost(1f)
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.75f))
                    }
                    if (surfaceColor.isSpecified) {
                        drawRect(surfaceColor)
                    }
                }
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = true,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                }
            )
            .then(
                Modifier
                    .then(interactiveHighlight.modifier)
                    .then(interactiveHighlight.gestureModifier)
            )
            .height(48f.dp)
            .padding(horizontal = 16f.dp),
        horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun PressLiquidButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onLongClick: (() -> Unit)?,
    tint: Color,
    surfaceColor: Color,
    useGlass: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        label = "LiquidButtonScale"
    )

    val effectiveSurface = resolvedSurfaceColor(tint, surfaceColor).let {
        if (it.isSpecified) it else MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Row(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (useGlass) {
                    Modifier.glass(
                        shape = CircleShape,
                        tint = effectiveSurface,
                        blurRadius = 6.dp,
                        surfaceAlpha = 0.75f
                    )
                } else {
                    Modifier.background(effectiveSurface, CircleShape)
                }
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = true,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick
                    )
                }
            )
            .height(48f.dp)
            .padding(horizontal = 16f.dp),
        horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun PlainLiquidButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onLongClick: (() -> Unit)?,
    tint: Color,
    surfaceColor: Color,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        label = "LiquidButtonScale"
    )

    val effectiveSurface = resolvedSurfaceColor(tint, surfaceColor).let {
        if (it.isSpecified) it else MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Row(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.4f)
            .background(effectiveSurface, CircleShape)
            .then(
                if (enabled) {
                    if (onLongClick != null) {
                        Modifier.combinedClickable(
                            enabled = true,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick
                        )
                    } else {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onClick
                        )
                    }
                } else {
                    Modifier
                }
            )
            .height(48f.dp)
            .padding(horizontal = 16f.dp),
        horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
