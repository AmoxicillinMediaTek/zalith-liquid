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

/**
 * 游戏进程内的 JVM 状态。
 *
 * JVM 在同一进程内只能启动一次。任务被划掉后进程可能仍被前台服务保活，
 * 再次进入游戏时必须识别出“进程里已经启动过 JVM”，然后干净地重启进程。
 */
object GameProcessState {
    /** JVM 是否已在当前进程中开始启动（进程级，跨 Activity 有效） */
    @Volatile
    var jvmLaunched: Boolean = false
}