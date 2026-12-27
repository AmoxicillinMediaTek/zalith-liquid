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

import android.view.KeyEvent
import android.view.MotionEvent
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.bridge.ZLBridge

object AWTCharSender : CharacterSenderStrategy {
    override fun sendChar(character: Char) {
        ZLBridge.sendChar(character)
    }

    override fun sendBackspace() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_BACK_SPACE)
    }

    override fun sendLeft() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_LEFT)
    }

    override fun sendRight() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_RIGHT)
    }

    override fun sendUp() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_UP)
    }

    override fun sendDown() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_DOWN)
    }

    override fun sendEnter() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_ENTER)
    }

    override fun sendTab() {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_TAB)
    }

    override fun sendOther(key: KeyEvent) {
        // Ignore
    }

    override fun sendCopy() {
        sendModifierCtrl(true)
        ZLBridge.sendKey(' ', AWTInputEvent.VK_C)
        sendModifierCtrl(false)
    }

    override fun sendCut() {
        sendModifierCtrl(true)
        ZLBridge.sendKey(' ', AWTInputEvent.VK_X)
        sendModifierCtrl(false)
    }

    override fun sendPaste() {
        sendModifierCtrl(true)
        ZLBridge.sendKey(' ', AWTInputEvent.VK_V)
        sendModifierCtrl(false)
    }

    override fun sendSelectAll() {
        sendModifierCtrl(true)
        ZLBridge.sendKey(' ', AWTInputEvent.VK_A)
        sendModifierCtrl(false)
    }

    override fun sendModifierShift(press: Boolean) {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_SHIFT, if (press) 1 else 0)
    }

    override fun sendModifierCtrl(press: Boolean) {
        ZLBridge.sendKey(' ', AWTInputEvent.VK_CONTROL, if (press) 1 else 0)
    }

    /**
     * AWT 按键桥没有修饰键掩码，忽略 modifiers 直接发送字符
     */
    override fun sendChar(character: Char, modifiers: Int) {
        sendChar(character)
    }

    /**
     * 发送独立按键事件
     *
     * AWT 按键桥没有按住/抬起语义，只在按下时发送一次；
     * 只映射 Tab、Escape、Enter、Backspace、方向键、Home/End、PageUp/PageDown、Insert、Delete 与 F1~F12，
     * 其余键（包括字母数字等可打印键，它们通过 [sendChar] 输入）会被忽略，避免重复输入。
     */
    override fun sendKey(glfwKeycode: Int, modifiers: Int, down: Boolean) {
        if (!down) return
        val vk = awtKeycode(glfwKeycode) ?: return
        ZLBridge.sendKey(' ', vk)
    }

    override fun supportsKeyEvents(): Boolean = true

    /**
     * 将 GLFW 键值转换为 AWT 虚拟键值，未映射的键返回 null
     */
    private fun awtKeycode(glfwKeycode: Int): Int? {
        return when (glfwKeycode) {
            LwjglGlfwKeycode.GLFW_KEY_TAB.toInt() -> AWTInputEvent.VK_TAB
            LwjglGlfwKeycode.GLFW_KEY_ESCAPE.toInt() -> AWTInputEvent.VK_ESCAPE
            LwjglGlfwKeycode.GLFW_KEY_ENTER.toInt(),
            LwjglGlfwKeycode.GLFW_KEY_KP_ENTER.toInt() -> AWTInputEvent.VK_ENTER
            LwjglGlfwKeycode.GLFW_KEY_BACKSPACE.toInt() -> AWTInputEvent.VK_BACK_SPACE
            LwjglGlfwKeycode.GLFW_KEY_LEFT.toInt() -> AWTInputEvent.VK_LEFT
            LwjglGlfwKeycode.GLFW_KEY_RIGHT.toInt() -> AWTInputEvent.VK_RIGHT
            LwjglGlfwKeycode.GLFW_KEY_UP.toInt() -> AWTInputEvent.VK_UP
            LwjglGlfwKeycode.GLFW_KEY_DOWN.toInt() -> AWTInputEvent.VK_DOWN
            LwjglGlfwKeycode.GLFW_KEY_HOME.toInt() -> AWTInputEvent.VK_HOME
            LwjglGlfwKeycode.GLFW_KEY_END.toInt() -> AWTInputEvent.VK_END
            LwjglGlfwKeycode.GLFW_KEY_PAGE_UP.toInt() -> AWTInputEvent.VK_PAGE_UP
            LwjglGlfwKeycode.GLFW_KEY_PAGE_DOWN.toInt() -> AWTInputEvent.VK_PAGE_DOWN
            LwjglGlfwKeycode.GLFW_KEY_INSERT.toInt() -> AWTInputEvent.VK_INSERT
            LwjglGlfwKeycode.GLFW_KEY_DELETE.toInt() -> AWTInputEvent.VK_DELETE
            LwjglGlfwKeycode.GLFW_KEY_F1.toInt() -> AWTInputEvent.VK_F1
            LwjglGlfwKeycode.GLFW_KEY_F2.toInt() -> AWTInputEvent.VK_F2
            LwjglGlfwKeycode.GLFW_KEY_F3.toInt() -> AWTInputEvent.VK_F3
            LwjglGlfwKeycode.GLFW_KEY_F4.toInt() -> AWTInputEvent.VK_F4
            LwjglGlfwKeycode.GLFW_KEY_F5.toInt() -> AWTInputEvent.VK_F5
            LwjglGlfwKeycode.GLFW_KEY_F6.toInt() -> AWTInputEvent.VK_F6
            LwjglGlfwKeycode.GLFW_KEY_F7.toInt() -> AWTInputEvent.VK_F7
            LwjglGlfwKeycode.GLFW_KEY_F8.toInt() -> AWTInputEvent.VK_F8
            LwjglGlfwKeycode.GLFW_KEY_F9.toInt() -> AWTInputEvent.VK_F9
            LwjglGlfwKeycode.GLFW_KEY_F10.toInt() -> AWTInputEvent.VK_F10
            LwjglGlfwKeycode.GLFW_KEY_F11.toInt() -> AWTInputEvent.VK_F11
            LwjglGlfwKeycode.GLFW_KEY_F12.toInt() -> AWTInputEvent.VK_F12
            else -> null
        }
    }

    /**
     * 获取 AWT 鼠标点击事件
     */
    fun getMouseButton(button: Int): Int? {
        return when (button) {
            MotionEvent.BUTTON_PRIMARY -> AWTInputEvent.BUTTON1_DOWN_MASK
            MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_STYLUS_SECONDARY -> AWTInputEvent.BUTTON3_DOWN_MASK
            MotionEvent.BUTTON_TERTIARY -> AWTInputEvent.BUTTON2_DOWN_MASK
            else -> null
        }
    }
}