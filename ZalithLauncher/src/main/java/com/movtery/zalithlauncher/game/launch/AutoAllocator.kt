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

package com.movtery.zalithlauncher.game.launch

import java.io.File

/** Auto Allocator 的档位，同时用于启动日志中的 tier 字段 */
enum class AutoAllocatorTier(val key: String) {
    VANILLA("vanilla"),
    LOADER("loader"),
    LIGHT("light"),
    HEAVY("heavy")
}

data class AutoAllocatorInput(
    val availMb: Int,
    val totalMb: Int,
    val lowMemory: Boolean,
    val modCount: Int,
    val hasLoader: Boolean
)

data class AutoAllocResult(
    val xmxMb: Int,
    val tier: AutoAllocatorTier
)

/**
 * 纯 Kotlin 的 Auto Allocator 算法实现，不依赖 Android API。
 */
object AutoAllocator {
    private const val MIN_XMX_MB = 512
    private const val XMX_STEP_MB = 64

    fun compute(input: AutoAllocatorInput): AutoAllocResult {
        val modCount = input.modCount.coerceAtLeast(0)
        val baseMb: Int
        val tier: AutoAllocatorTier

        when {
            modCount == 0 && !input.hasLoader -> {
                baseMb = 1536
                tier = AutoAllocatorTier.VANILLA
            }
            modCount == 0 -> {
                baseMb = 2048
                tier = AutoAllocatorTier.LOADER
            }
            modCount <= 30 -> {
                // 1..30 个模组：2560..3072 线性增长
                baseMb = 2560 + (modCount - 1) * 512 / 29
                tier = AutoAllocatorTier.LIGHT
            }
            else -> {
                // 超过 30 个模组：每个额外模组 +16MB，最高 6144MB
                baseMb = (4096 + (modCount - 30) * 16).coerceAtMost(6144)
                tier = AutoAllocatorTier.HEAVY
            }
        }

        val availMb = input.availMb.coerceAtLeast(0)
        val totalMb = input.totalMb.coerceAtLeast(0)
        val capMb = minOf(
            (availMb.toLong() * 68L / 100L).toInt(),
            (totalMb.toLong() * 50L / 100L).toInt()
        )

        val xmxMb = (minOf(baseMb, capMb) / XMX_STEP_MB * XMX_STEP_MB)
            .coerceAtLeast(MIN_XMX_MB)

        return AutoAllocResult(
            xmxMb = xmxMb,
            tier = tier
        )
    }

    /**
     * 统计实例 mods 目录下直接存在的 .jar 文件数量（不递归，忽略 .jar.disabled）
     */
    fun countMods(modsDir: File?): Int {
        if (modsDir == null || !modsDir.isDirectory) return 0
        val files = modsDir.listFiles() ?: return 0
        return files.count { file ->
            file.isFile && file.name.endsWith(".jar", ignoreCase = true)
        }
    }
}
