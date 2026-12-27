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

import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import com.movtery.zalithlauncher.game.sdl.SdlBridge
import com.movtery.zalithlauncher.setting.ControlSettings
import java.lang.ref.WeakReference

/**
 * 输入法统一入口
 *
 * 内置键盘开启时，所有“打开输入法”的入口都应经过这里，
 * 由内置键盘代替系统输入法；关闭时保持原有行为不变。
 */
object InputMethodFacade {
    @Volatile
    private var rootViewRef: WeakReference<View>? = null

    /**
     * 记录当前游戏界面的根视图，用于在显示内置键盘前隐藏可能已弹出的系统输入法
     */
    @JvmStatic
    fun attachRootView(view: View?) {
        rootViewRef = view?.let { WeakReference(it) }
    }

    /**
     * 内置键盘是否已启用
     */
    @JvmStatic
    fun isBuiltInEnabled(): Boolean = ControlSettings.builtInKeyboard.flow.value

    /**
     * 将当前游戏使用的字符发送策略交给内置键盘
     */
    @JvmStatic
    fun setSender(sender: CharacterSenderStrategy) {
        BuiltInKeyboardState.sender = sender
    }

    /**
     * 显示内置键盘，同时隐藏可能已经弹出的系统输入法
     */
    @JvmStatic
    fun show() {
        hideSystemIme()
        // SDL 渲染路径下，启动器主动唤起键盘时确保 native 文本输入通道已激活，
        // 否则字符会被 SDL 丢弃（与 SdlImeController 启动器唤起时的处理一致）
        if (SdlBridge.sdlEnabled && SdlBridge.isSdlRenderActive() && !SdlBridge.isNativeTextInputActive()) {
            runCatching {
                SdlBridge.setNativeTextInputActive(true)
            }
        }
        BuiltInKeyboardState.setVisible(true)
    }

    /**
     * 隐藏内置键盘并松开所有按下的按键
     */
    @JvmStatic
    fun hide() {
        BuiltInKeyboardState.setVisible(false)
    }

    /**
     * 切换内置键盘的显示状态
     */
    @JvmStatic
    fun toggle() {
        if (BuiltInKeyboardState.isVisible()) {
            hide()
        } else {
            show()
        }
    }

    /**
     * 隐藏系统输入法
     */
    @JvmStatic
    fun hideSystemIme() {
        val view = rootViewRef?.get() ?: return
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        runCatching {
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }
}
