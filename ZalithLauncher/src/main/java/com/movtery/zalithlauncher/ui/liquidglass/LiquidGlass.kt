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
 */

package com.movtery.zalithlauncher.ui.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * 根界面记录下来的背景层，供所有液态玻璃组件折射采样。
 * 没有提供者时（预览、独立 Activity、弹窗窗口）组件自动回退为普通表面。
 */
val LocalGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/**
 * 液态玻璃表面。所有界面只调用这一个入口，绝不直接使用 drawBackdrop。
 *
 * 效果按 [GlassTierState] 自动选择：
 * - [GlassTier.NONE] 或没有背景层：[tint] 半透明表面 + 1dp 细描边，不创建离屏层。
 * - [GlassTier.LITE]：vibrancy + 单次模糊 + 着色，无透镜折射。
 * - [GlassTier.FULL]：在 LITE 基础上，仅当 [lens] 为 true 且形状为 [CornerBasedShape] 时叠加透镜折射。
 *
 * @param shape 玻璃形状，lens 必须为 [CornerBasedShape]
 * @param tint 表面着色，应来自 [MaterialTheme.colorScheme]
 * @param surfaceAlpha 着色层不透明度，用于平衡可读性
 * @param lens 是否允许边缘折射（仅小尺寸或胶囊形状建议开启，FULL 档位才生效）
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = MaterialTheme.colorScheme.surfaceBright,
    blurRadius: Dp = 10.dp,
    surfaceAlpha: Float = 0.55f,
    lens: Boolean = false,
    lensHeight: Dp = 8.dp,
    lensAmount: Dp = 16.dp,
    hueTint: Boolean = false,
    enabled: Boolean = true
): Modifier {
    val tier = LocalGlassTier.current
    val backdrop = LocalGlassBackdrop.current

    if (!enabled || tier == GlassTier.NONE || backdrop == null) {
        // 普通半透明 Material 表面 + 细描边，保证低端机上文字依然清晰。
        val surface = tint.copy(alpha = tint.alpha * 0.85f)
        return this
            .background(color = surface, shape = shape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                shape = shape
            )
    }

    val useLens = tier == GlassTier.FULL && lens && shape is CornerBasedShape

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            // 顺序必须为：颜色滤镜 -> 模糊 -> 折射。
            vibrancy()
            blur(blurRadius.toPx())
            if (useLens) {
                lens(lensHeight.toPx(), lensAmount.toPx())
            }
        },
        onDrawSurface = {
            if (hueTint) {
                drawRect(color = tint, blendMode = BlendMode.Hue)
            }
            drawRect(color = tint.copy(alpha = surfaceAlpha))
        }
    )
}

/**
 * 启动器背景的液态玻璃底图：跟随主题的柔和静态渐变与色块。
 * 放在 layerBackdrop 内，让玻璃面板有内容可以折射；不含任何动画。
 */
@Composable
fun LiquidGlassWallpaper(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.drawBehind {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        scheme.surfaceContainerLowest,
                        scheme.surfaceContainer,
                        scheme.surfaceContainerHigh
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            drawCircle(
                color = scheme.primary.copy(alpha = 0.18f),
                radius = size.maxDimension * 0.45f,
                center = Offset(size.width * 0.12f, size.height * 0.08f)
            )
            drawCircle(
                color = scheme.tertiary.copy(alpha = 0.14f),
                radius = size.maxDimension * 0.38f,
                center = Offset(size.width * 0.86f, size.height * 0.28f)
            )
            drawCircle(
                color = scheme.secondary.copy(alpha = 0.12f),
                radius = size.maxDimension * 0.5f,
                center = Offset(size.width * 0.55f, size.height * 1.02f)
            )
        }
    )
}
