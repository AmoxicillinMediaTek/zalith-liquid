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

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 液态玻璃画质档位，由设备性能自动决定，用户不可配置。
 *
 * - [NONE]：Android 12 及以下，或低内存设备。完全不做离屏层捕获，只画普通半透明表面。
 * - [LITE]：Android 13+ 的普通/中端设备。单次模糊 + 调色 + 半透明着色，无透镜折射。
 * - [FULL]：Android 13+ 的高端设备。在 [LITE] 基础上，仅对小尺寸形状启用透镜折射。
 */
enum class GlassTier {
    NONE,
    LITE,
    FULL;

    val usesBackdrop: Boolean
        get() = this != NONE
}

/**
 * 应用启动时计算一次的档位缓存。
 *
 * 计算涉及 [ActivityManager] 查询，绝不能每帧重复执行，因此只在 [init] 中求值一次，
 * 之后所有读取都是常量。
 */
object GlassTierState {
    @Volatile
    private var resolved: GlassTier = GlassTier.NONE

    val current: GlassTier
        get() = resolved

    /** 在 Application.onCreate 中调用一次；任何异常都安全回退为 NONE。 */
    fun init(context: Context) {
        resolved = runCatching { detectGlassTier(context.applicationContext) }
            .getOrDefault(GlassTier.NONE)
    }
}

/** 供预览/独立窗口使用的默认值，避免在未初始化时崩溃。 */
val LocalGlassTier = staticCompositionLocalOf { GlassTierState.current }

/** 当前设备是否启用液态玻璃（即档位不为 NONE）。 */
fun isGlassEnabled(): Boolean = GlassTierState.current.usesBackdrop

private const val FULL_TIER_MIN_RAM_BYTES = 7L * 1024L * 1024L * 1024L
private const val FULL_TIER_MIN_CORES = 8

private val FULL_TIER_SOC_PREFIXES = listOf(
    "sm8",            // 骁龙 8 系（SM8550/SM8650 等）
    "snapdragon 8",
    "dimensity 9",    // 天玑 9000 系
    "tensor",         // Google Tensor
    "exynos 2"        // Exynos 2200/2400 等旗舰
)

/**
 * 计算设备档位。只在启动时调用。
 */
fun detectGlassTier(context: Context): GlassTier {
    // Android 12 及以下没有 RenderEffect / RuntimeShader，直接 NONE。
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return GlassTier.NONE

    val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return GlassTier.LITE

    // 低内存设备即使系统版本够高也回退为普通表面。
    if (activityManager.isLowRamDevice) return GlassTier.NONE

    val totalMemBytes = ActivityManager.MemoryInfo().let { info ->
        activityManager.getMemoryInfo(info)
        info.totalMem
    }
    val cores = Runtime.getRuntime().availableProcessors()

    val highEnd = totalMemBytes >= FULL_TIER_MIN_RAM_BYTES &&
            cores >= FULL_TIER_MIN_CORES &&
            isClearlyHighEnd()

    return if (highEnd) GlassTier.FULL else GlassTier.LITE
}

/**
 * 是否为明确的高端机型。判断保守：任何不确定的情况都返回 false（即 LITE）。
 */
private fun isClearlyHighEnd(): Boolean {
    // Media Performance Class 由系统标注，>= 33 表示达到 Android 13 媒体性能等级。
    val mediaPerformanceClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Build.VERSION.MEDIA_PERFORMANCE_CLASS
    } else {
        0
    }
    if (mediaPerformanceClass >= Build.VERSION_CODES.TIRAMISU) return true

    val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
    val socManufacturer =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER else ""

    val soc = "$socModel $socManufacturer ${Build.HARDWARE}".lowercase()

    return FULL_TIER_SOC_PREFIXES.any { soc.contains(it) }
}
