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

import android.os.Build
import androidx.compose.foundation.background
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
import com.movtery.zalithlauncher.setting.LauncherSettings

/**
 * 根界面记录下来的背景层，供所有液态玻璃组件折射采样。
 * 没有提供者时（预览、独立 Activity、弹窗窗口）组件自动回退为普通表面。
 */
val LocalGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

enum class GlassCapability {
    /** Android 11 及以下：没有 RenderEffect，使用普通半透明表面 */
    NONE,

    /** Android 12/12L：可模糊与调色，但没有运行时着色器 */
    BLUR,

    /** Android 13+：完整效果（模糊 + 折射透镜） */
    FULL
}

fun currentGlassCapability(): GlassCapability = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassCapability.FULL
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlassCapability.BLUR
    else -> GlassCapability.NONE
}

/**
 * 用户是否开启了液态玻璃外观。
 *
 * 注意：低版本系统上开启后不会折射/模糊，而是使用半透明表面回退，
 * 因此这里只反映用户设置，具体效果由 [liquidGlass] 按 [GlassCapability] 选择。
 */
@Composable
fun isLiquidGlassActive(enabled: Boolean = true): Boolean {
    if (!enabled) return false
    return LauncherSettings.launcherLiquidGlass.state
}

/**
 * 当前设备是否支持 RenderEffect（Android 12+），可用于采样背景层。
 */
fun supportsLiquidGlassEffects(): Boolean = currentGlassCapability() != GlassCapability.NONE

/**
 * 液态玻璃表面。
 *
 * - Android 13+：vibrancy + blur + 可选 lens
 * - Android 12/12L：vibrancy + blur，无 lens
 * - 更低版本、用户关闭开关或没有 [LocalGlassBackdrop] 时：普通半透明 Material 表面
 *
 * @param shape 玻璃形状，lens 必须为 [CornerBasedShape]
 * @param tint 表面着色，应来自 MaterialTheme.colorScheme
 * @param surfaceAlpha 着色层不透明度，用于平衡可读性
 * @param lens 是否启用边缘折射（仅小尺寸或胶囊形状建议开启）
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = MaterialTheme.colorScheme.surfaceBright,
    blurRadius: Dp = 8.dp,
    surfaceAlpha: Float = 0.45f,
    lens: Boolean = false,
    lensHeight: Dp = 8.dp,
    lensAmount: Dp = 16.dp,
    hueTint: Boolean = false,
    enabled: Boolean = true
): Modifier {
    val userEnabled = LauncherSettings.launcherLiquidGlass.state
    val capability = currentGlassCapability()
    val backdrop = LocalGlassBackdrop.current

    if (!enabled || !userEnabled) {
        // 用户关闭或组件禁用：保持完全不透明，避免误以为玻璃仍在工作。
        return this.background(color = tint, shape = shape)
    }

    if (capability == GlassCapability.NONE || backdrop == null) {
        // 系统不支持或没有背景层（预览、独立窗口）：普通半透明 Material 表面。
        return this.background(color = tint.copy(alpha = tint.alpha * 0.94f), shape = shape)
    }

    val useLens = lens && capability == GlassCapability.FULL && shape is CornerBasedShape

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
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
 * 启动器背景的液态玻璃底图：跟随主题的柔和渐变与色块。
 * 放在 layerBackdrop 内，让玻璃面板有内容可以折射。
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
