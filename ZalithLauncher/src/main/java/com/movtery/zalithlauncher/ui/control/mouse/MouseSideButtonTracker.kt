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

package com.movtery.zalithlauncher.ui.control.mouse

import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.setting.ControlSettings
import org.lwjgl.glfw.CallbackBridge

/**
 * 鼠标侧键状态跟踪器。
 *
 * 通过比较 [update] 前后的按键状态，只把真正发生变化的侧键转发给游戏，
 * 这样同一状态被多条事件路径重复上报时也不会重复发送按键事件。
 */
internal class MouseSideButtonTracker {
    /** 当前已经转发给游戏的侧键位掩码（仅包含 BACK / FORWARD） */
    private var heldButtons = 0

    /**
     * 使用最新的鼠标按键状态更新侧键状态。
     * @param newButtonState Android [MotionEvent] 的按键位掩码
     * @param send 发送 GLFW 鼠标按键事件
     */
    fun update(newButtonState: Int, send: (button: Int, pressed: Boolean) -> Unit) {
        val sideState = newButtonState and SIDE_BUTTONS
        val changed = heldButtons xor sideState
        heldButtons = sideState

        if (changed and MotionEvent.BUTTON_BACK != 0) {
            dispatch(MotionEvent.BUTTON_BACK, sideState and MotionEvent.BUTTON_BACK != 0, send)
        }
        if (changed and MotionEvent.BUTTON_FORWARD != 0) {
            dispatch(MotionEvent.BUTTON_FORWARD, sideState and MotionEvent.BUTTON_FORWARD != 0, send)
        }
    }

    /**
     * 释放当前所有已按下的侧键。没有按下的侧键时不会发送任何事件。
     * @param send 发送 GLFW 鼠标按键事件
     */
    fun releaseAll(send: (button: Int, pressed: Boolean) -> Unit) {
        if (heldButtons and MotionEvent.BUTTON_BACK != 0) {
            dispatch(MotionEvent.BUTTON_BACK, false, send)
        }
        if (heldButtons and MotionEvent.BUTTON_FORWARD != 0) {
            dispatch(MotionEvent.BUTTON_FORWARD, false, send)
        }
        heldButtons = 0
    }

    private fun dispatch(
        androidButton: Int,
        pressed: Boolean,
        send: (button: Int, pressed: Boolean) -> Unit
    ) {
        val glfwButton = if (androidButton == MotionEvent.BUTTON_BACK) {
            LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_4.toInt()
        } else {
            LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_5.toInt()
        }
        Log.d(TAG, "Mouse button $glfwButton ${if (pressed) "down" else "up"}")
        send(glfwButton, pressed)
    }

    companion object {
        private const val TAG = "MouseSideBtn"
        private const val SIDE_BUTTONS = MotionEvent.BUTTON_BACK or MotionEvent.BUTTON_FORWARD
    }
}

/**
 * 鼠标侧键分发器。
 *
 * 仅当设置中的鼠标侧键检测开启时才转发按键；关闭时保持原有行为不变。
 * 所有物理鼠标事件路径（指针抓取、普通 MotionEvent、按键事件）共用同一个
 * [MouseSideButtonTracker]，因此同一次侧键按下不会被重复发送。
 */
internal object MouseSideButtons {
    private val tracker = MouseSideButtonTracker()

    /** 来自 MotionEvent.buttonState 的侧键状态 */
    private var motionState = 0

    /** 来自返回/前进按键事件的侧键状态 */
    private var keyState = 0

    /** 鼠标侧键检测是否开启 */
    val isEnabled: Boolean
        get() = ControlSettings.mouseSideButtonDetection.flow.value

    /**
     * 上报当前鼠标按键状态。
     * @param buttonState Android [MotionEvent] 的按键位掩码
     */
    fun onButtonState(buttonState: Int) {
        if (!isEnabled) {
            releaseAll()
            return
        }
        motionState = buttonState and SIDE_BUTTONS
        applyState()
    }

    /**
     * 处理由鼠标侧键产生的返回/前进按键事件。
     * @param keyCode [KeyEvent.KEYCODE_BACK] 或 [KeyEvent.KEYCODE_FORWARD]
     * @param pressed 是否为按下
     */
    fun onKeyEvent(keyCode: Int, pressed: Boolean) {
        if (!isEnabled) {
            releaseAll()
            return
        }
        val button = when (keyCode) {
            KeyEvent.KEYCODE_BACK -> MotionEvent.BUTTON_BACK
            KeyEvent.KEYCODE_FORWARD -> MotionEvent.BUTTON_FORWARD
            else -> return
        }
        keyState = if (pressed) {
            keyState or button
        } else {
            keyState and button.inv()
        }
        applyState()
    }

    /** 释放所有已按下的侧键，用于失去焦点、暂停或切换设置时避免按键卡住 */
    fun releaseAll() {
        motionState = 0
        keyState = 0
        tracker.releaseAll(::send)
    }

    /** 合并不同来源的按键状态，避免其中一条路径的 0 状态误清除另一条路径的按下状态 */
    private fun applyState() {
        tracker.update(motionState or keyState, ::send)
    }

    private fun send(button: Int, pressed: Boolean) {
        CallbackBridge.sendMouseButton(button, pressed)
    }

    private const val SIDE_BUTTONS = MotionEvent.BUTTON_BACK or MotionEvent.BUTTON_FORWARD
}
