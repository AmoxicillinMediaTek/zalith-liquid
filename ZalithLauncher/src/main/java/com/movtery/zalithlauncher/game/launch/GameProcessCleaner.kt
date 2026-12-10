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
import android.os.SystemClock
import android.util.Log
import com.movtery.zalithlauncher.ui.activities.VMActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "GameProcess"
private const val GAME_PROCESS_SUFFIX = ":game"

/**
 * 启动器进程侧的游戏进程清理工具。
 *
 * 任务被划掉后，若 `:game` 进程仍存活（例如前台服务保活），再次启动游戏会复用这个
 * 已经启动过 JVM 的进程并崩溃，因此需要在启动前清理掉没有对应任务的孤儿进程。
 */
object GameProcessCleaner {

    /**
     * 是否存在没有任何任务承载 [VMActivity] 的游戏进程。
     */
    fun hasOrphanGameProcess(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val pids = findGameProcessPids(am, context.packageName)
        if (pids.isEmpty()) return false
        return !hasGameTask(am)
    }

    /**
     * 清掉孤儿游戏进程并等待其退出（最多约 2 秒）。无孤儿时立即返回。
     */
    suspend fun killOrphanGameProcess(context: Context) = withContext(Dispatchers.IO) {
        killOrphanGameProcessBlocking(context)
    }

    fun killOrphanGameProcessBlocking(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val pids = findGameProcessPids(am, context.packageName)
            if (pids.isEmpty()) return
            if (hasGameTask(am)) {
                return
            }

            Log.i(TAG, "Orphan game process found (pid=$pids), killing it")
            pids.forEach { pid ->
                runCatching { android.os.Process.killProcess(pid) }
            }

            val deadline = SystemClock.elapsedRealtime() + 2000L
            while (SystemClock.elapsedRealtime() < deadline) {
                if (findGameProcessPids(am, context.packageName).isEmpty()) {
                    Log.i(TAG, "Orphan game process is gone")
                    return
                }
                SystemClock.sleep(50L)
            }
            Log.w(TAG, "Timed out waiting for the orphan game process to die, continuing anyway")
        }.onFailure {
            Log.w(TAG, "Failed to sweep the orphan game process", it)
        }
    }

    /**
     * 当前是否还有任务承载游戏 Activity。
     */
    fun hasGameTask(am: ActivityManager): Boolean {
        return runCatching {
            am.appTasks.any { task ->
                val info = task.taskInfo ?: return@any false
                val gameClass = VMActivity::class.java.name
                info.topActivity?.className == gameClass ||
                        info.baseActivity?.className == gameClass ||
                        info.baseIntent?.component?.className == gameClass
            }
        }.onFailure {
            Log.w(TAG, "Failed to inspect app tasks", it)
        }.getOrDefault(false)
    }

    private fun findGameProcessPids(am: ActivityManager, packageName: String): List<Int> {
        val target = packageName + GAME_PROCESS_SUFFIX
        return runCatching {
            am.runningAppProcesses
                ?.filter { it.processName == target }
                ?.map { it.pid }
                .orEmpty()
        }.getOrDefault(emptyList())
    }
}