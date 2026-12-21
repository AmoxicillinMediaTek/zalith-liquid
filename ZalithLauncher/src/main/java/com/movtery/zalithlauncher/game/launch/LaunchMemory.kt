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

import android.app.ActivityManager
import android.content.Context
import android.os.Parcelable
import androidx.annotation.Keep
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.utils.string.splitPreservingQuotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize

private const val BYTES_PER_MIB = 1024L * 1024L

/**
 * 单次启动时读取到的内存与分配结果，在启动流程中传递，不跨启动缓存。
 */
@Keep
@Parcelize
data class LaunchMemorySnapshot(
    val availMb: Int,
    val totalMb: Int,
    val lowMemory: Boolean,
    val modCount: Int,
    val loaderName: String,
    val autoAllocatorEnabled: Boolean,
    val allocatedMb: Int,
    val autoTier: String? = null
) : Parcelable {
    val shouldWarnLowMemory: Boolean
        get() = availMb < 1024 ||
                lowMemory ||
                (autoAllocatorEnabled && allocatedMb < 1024)
}

/**
 * 启动前读取当前设备内存，并根据版本/全局配置解析本次启动的内存分配。
 * 每次启动都会重新读取 ActivityManager 的 MemoryInfo，不使用缓存。
 */
suspend fun prepareLaunchMemory(
    context: Context,
    version: Version
): LaunchMemorySnapshot {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)

    val availMb = (memoryInfo.availMem / BYTES_PER_MIB).toInt().coerceAtLeast(0)
    val totalMb = (memoryInfo.totalMem / BYTES_PER_MIB).toInt().coerceAtLeast(0)
    val lowMemory = memoryInfo.lowMemory
    val loaderInfo = version.getVersionInfo()?.primaryLoader
    val loaderName = loaderInfo?.loader?.displayName?.takeIf { it.isNotBlank() } ?: "Vanilla"

    return if (version.isAutoAllocatorEnabled()) {
        val modCount = withContext(Dispatchers.IO) {
            AutoAllocator.countMods(VersionFolders.MOD.getDir(version.getGameDir()))
        }
        val result = AutoAllocator.compute(
            AutoAllocatorInput(
                availMb = availMb,
                totalMb = totalMb,
                lowMemory = lowMemory,
                modCount = modCount,
                hasLoader = loaderInfo != null
            )
        )
        LaunchMemorySnapshot(
            availMb = availMb,
            totalMb = totalMb,
            lowMemory = lowMemory,
            modCount = modCount,
            loaderName = loaderName,
            autoAllocatorEnabled = true,
            allocatedMb = result.xmxMb,
            autoTier = result.tier.key
        )
    } else {
        LaunchMemorySnapshot(
            availMb = availMb,
            totalMb = totalMb,
            lowMemory = lowMemory,
            modCount = 0,
            loaderName = loaderName,
            autoAllocatorEnabled = false,
            allocatedMb = version.getRamAllocation(context)
        )
    }
}

/**
 * 从自定义 JVM 参数中查找用户显式指定的 -Xmx（保留最后一个，与 JVM 后覆盖前的语义一致）。
 */
fun findCustomXmxArg(customArgs: String): String? {
    if (customArgs.isBlank()) return null
    return customArgs.splitPreservingQuotes()
        .lastOrNull { it.startsWith("-Xmx") }
}
