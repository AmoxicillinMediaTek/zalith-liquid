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

package com.movtery.zalithlauncher.game.input

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 内置键盘的会话状态（进程内共享，不随重组或旋转丢失）
 */
object BuiltInKeyboardState {
    private val _visible = MutableStateFlow(false)

    /** 内置键盘是否处于显示状态 */
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /** 当前游戏使用的字符发送策略 */
    @Volatile
    var sender: CharacterSenderStrategy = LWJGLCharSender

    /** 由键盘界面注册的“松开所有按键”回调 */
    @Volatile
    private var releaseAllHandler: (() -> Unit)? = null

    fun isVisible(): Boolean = _visible.value

    fun setReleaseAllHandler(handler: (() -> Unit)?) {
        releaseAllHandler = handler
    }

    /**
     * 修改显示状态
     *
     * 隐藏时先通知键盘界面松开所有仍处于按下状态的按键与修饰键，避免游戏内按键卡住。
     */
    fun setVisible(value: Boolean) {
        if (!value) {
            releaseAllHandler?.invoke()
        }
        _visible.value = value
    }
}
