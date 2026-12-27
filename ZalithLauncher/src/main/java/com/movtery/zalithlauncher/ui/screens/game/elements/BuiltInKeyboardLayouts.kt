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

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.inputmap.keycodes.LwjglGlfwKeycode

/** 内置键盘页面 */
enum class KeyboardPage {
    Letters,
    Symbols,
    Function
}

/** 按键外观风格 */
enum class KeyStyle {
    /** 普通字符键 */
    Normal,
    /** 功能键（Tab/Shift/Backspace/?123/Esc/Enter 等） */
    Special,
    /** 强调键（Enter） */
    Accent
}

/** 按键使用的图标（使用 Canvas 绘制，不依赖字体字形） */
enum class KeyIcon {
    None,
    Shift,
    ShiftLock,
    Backspace,
    Enter
}

/** 按键行为类型 */
enum class KeyAction {
    /** 可打印字符键（通过 US 布局表推导键值与 Shift 需求） */
    Char,
    /** 仅按键事件（Esc/Tab/F1 等） */
    Special,
    Space,
    Tab,
    Backspace,
    Enter,
    Shift,
    Ctrl,
    Alt,
    /** 切换到字母页 */
    PageLetters,
    /** 切换到符号页 */
    PageSymbols,
    /** 切换到功能页 */
    PageFunction
}

/**
 * 按键定义
 *
 * @param label 默认显示的字符
 * @param shiftLabel Shift 激活时显示的字符
 * @param base 未按 Shift 时发送的字符
 * @param shifted 按下 Shift 时发送的字符
 * @param keycode 显式指定的 GLFW 键值（仅按键事件使用）
 * @param weight 在所在行中的宽度权重
 * @param style 外观风格
 * @param action 行为类型
 * @param repeat 是否支持按住重复
 * @param icon 按键图标
 */
data class KeyDef(
    val label: String,
    val shiftLabel: String? = null,
    val base: Char? = null,
    val shifted: Char? = null,
    val keycode: Int? = null,
    val weight: Float = 1f,
    val style: KeyStyle = KeyStyle.Normal,
    val action: KeyAction = KeyAction.Char,
    val repeat: Boolean = false,
    val icon: KeyIcon = KeyIcon.None
)

/** US 布局中某个字符对应的键值及是否需要 Shift */
data class UsKey(
    val keycode: Int,
    val needsShift: Boolean
)

/**
 * US QWERTY 布局表：字符 -> GLFW 键值与是否需要 Shift
 */
private val US_LAYOUT: Map<Char, UsKey> = buildMap {
    val digits = charArrayOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0')
    val digitShifted = charArrayOf('!', '@', '#', '$', '%', '^', '&', '*', '(', ')')
    digits.forEachIndexed { index, c ->
        val keycode = LwjglGlfwKeycode.GLFW_KEY_1.toInt() + index
        put(c, UsKey(keycode, false))
        put(digitShifted[index], UsKey(keycode, true))
    }
    for (c in 'a'..'z') {
        val keycode = LwjglGlfwKeycode.GLFW_KEY_A.toInt() + (c - 'a')
        put(c, UsKey(keycode, false))
        put(c.uppercaseChar(), UsKey(keycode, true))
    }
    put(' ', UsKey(LwjglGlfwKeycode.GLFW_KEY_SPACE.toInt(), false))
    put('`', UsKey(LwjglGlfwKeycode.GLFW_KEY_GRAVE_ACCENT.toInt(), false))
    put('~', UsKey(LwjglGlfwKeycode.GLFW_KEY_GRAVE_ACCENT.toInt(), true))
    put('-', UsKey(LwjglGlfwKeycode.GLFW_KEY_MINUS.toInt(), false))
    put('_', UsKey(LwjglGlfwKeycode.GLFW_KEY_MINUS.toInt(), true))
    put('=', UsKey(LwjglGlfwKeycode.GLFW_KEY_EQUAL.toInt(), false))
    put('+', UsKey(LwjglGlfwKeycode.GLFW_KEY_EQUAL.toInt(), true))
    put('[', UsKey(LwjglGlfwKeycode.GLFW_KEY_LEFT_BRACKET.toInt(), false))
    put('{', UsKey(LwjglGlfwKeycode.GLFW_KEY_LEFT_BRACKET.toInt(), true))
    put(']', UsKey(LwjglGlfwKeycode.GLFW_KEY_RIGHT_BRACKET.toInt(), false))
    put('}', UsKey(LwjglGlfwKeycode.GLFW_KEY_RIGHT_BRACKET.toInt(), true))
    put('\\', UsKey(LwjglGlfwKeycode.GLFW_KEY_BACKSLASH.toInt(), false))
    put('|', UsKey(LwjglGlfwKeycode.GLFW_KEY_BACKSLASH.toInt(), true))
    put(';', UsKey(LwjglGlfwKeycode.GLFW_KEY_SEMICOLON.toInt(), false))
    put(':', UsKey(LwjglGlfwKeycode.GLFW_KEY_SEMICOLON.toInt(), true))
    put('\'', UsKey(LwjglGlfwKeycode.GLFW_KEY_APOSTROPHE.toInt(), false))
    put('"', UsKey(LwjglGlfwKeycode.GLFW_KEY_APOSTROPHE.toInt(), true))
    put(',', UsKey(LwjglGlfwKeycode.GLFW_KEY_COMMA.toInt(), false))
    put('<', UsKey(LwjglGlfwKeycode.GLFW_KEY_COMMA.toInt(), true))
    put('.', UsKey(LwjglGlfwKeycode.GLFW_KEY_PERIOD.toInt(), false))
    put('>', UsKey(LwjglGlfwKeycode.GLFW_KEY_PERIOD.toInt(), true))
    put('/', UsKey(LwjglGlfwKeycode.GLFW_KEY_SLASH.toInt(), false))
    put('?', UsKey(LwjglGlfwKeycode.GLFW_KEY_SLASH.toInt(), true))
}

/**
 * 查找字符在 US 布局中的键值与 Shift 需求；表中没有的字符（如 € £ ¥ • °）返回 null，仅发送字符事件
 */
fun lookupUsKey(char: Char): UsKey? = US_LAYOUT[char]

private fun charKey(
    base: Char,
    shifted: Char? = null,
    weight: Float = 1f,
    repeat: Boolean = true,
    style: KeyStyle = KeyStyle.Normal
): KeyDef = KeyDef(
    label = base.toString(),
    shiftLabel = shifted?.toString(),
    base = base,
    shifted = shifted,
    weight = weight,
    style = style,
    action = KeyAction.Char,
    repeat = repeat
)

private fun specialKey(
    label: String,
    keycode: Int,
    action: KeyAction = KeyAction.Special,
    weight: Float = 1f,
    repeat: Boolean = false,
    style: KeyStyle = KeyStyle.Special,
    icon: KeyIcon = KeyIcon.None
): KeyDef = KeyDef(
    label = label,
    keycode = keycode,
    weight = weight,
    style = style,
    action = action,
    repeat = repeat,
    icon = icon
)

private fun pageKey(
    label: String,
    action: KeyAction,
    weight: Float = 1f
): KeyDef = KeyDef(
    label = label,
    weight = weight,
    style = KeyStyle.Special,
    action = action
)

private fun modifierKey(label: String, keycode: Int, action: KeyAction, weight: Float = 1.2f): KeyDef =
    KeyDef(
        label = label,
        keycode = keycode,
        weight = weight,
        style = KeyStyle.Special,
        action = action
    )

private val DIGITS_ROW: List<KeyDef> = listOf(
    charKey('1', '!'), charKey('2', '@'), charKey('3', '#'), charKey('4', '$'), charKey('5', '%'),
    charKey('6', '^'), charKey('7', '&'), charKey('8', '*'), charKey('9', '('), charKey('0', ')')
)

private val BACKSPACE_KEY = specialKey(
    label = "Backspace",
    keycode = LwjglGlfwKeycode.GLFW_KEY_BACKSPACE.toInt(),
    action = KeyAction.Backspace,
    weight = 1.5f,
    repeat = true,
    icon = KeyIcon.Backspace
)

private val SHIFT_KEY = specialKey(
    label = "Shift",
    keycode = LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT.toInt(),
    action = KeyAction.Shift,
    weight = 1.5f,
    icon = KeyIcon.Shift
)

private val ENTER_KEY = specialKey(
    label = "Enter",
    keycode = LwjglGlfwKeycode.GLFW_KEY_ENTER.toInt(),
    action = KeyAction.Enter,
    weight = 1.5f,
    style = KeyStyle.Accent,
    icon = KeyIcon.Enter
)

private val SPACE_KEY = KeyDef(
    label = " ",
    base = ' ',
    weight = 4f,
    action = KeyAction.Space,
    repeat = true
)

private val TAB_KEY = specialKey(
    label = "Tab",
    keycode = LwjglGlfwKeycode.GLFW_KEY_TAB.toInt(),
    action = KeyAction.Tab,
    weight = 1.5f
)

private val ESC_KEY = specialKey(
    label = "Esc",
    keycode = LwjglGlfwKeycode.GLFW_KEY_ESCAPE.toInt(),
    weight = 1.2f
)

/** 字母页 */
private val LETTERS_ROWS: List<List<KeyDef>> = listOf(
    DIGITS_ROW,
    "qwertyuiop".map { charKey(it, it.uppercaseChar()) },
    buildList {
        add(TAB_KEY)
        "asdfghjkl".forEach { add(charKey(it, it.uppercaseChar())) }
        add(BACKSPACE_KEY)
    },
    buildList {
        add(SHIFT_KEY)
        "zxcvbnm".forEach { add(charKey(it, it.uppercaseChar())) }
        add(charKey(',', '<'))
        add(charKey('.', '>'))
    },
    listOf(
        pageKey("?123", KeyAction.PageSymbols, weight = 1.5f),
        ESC_KEY,
        charKey('/', '?'),
        SPACE_KEY,
        charKey('\'', '"'),
        ENTER_KEY
    )
)

/** 符号页 */
private val SYMBOLS_ROWS: List<List<KeyDef>> = listOf(
    DIGITS_ROW,
    "!@#$%^&*()".map { charKey(it) },
    buildList {
        add(TAB_KEY)
        listOf('-', '_', '=', '+', '[', ']', '{', '}', '\\', '|').forEach { add(charKey(it)) }
        add(BACKSPACE_KEY)
    },
    ";:\'\"`~,.<>/?".map { charKey(it) },
    listOf('€', '£', '¥', '•', '°').map { charKey(it, weight = 1.4f) },
    listOf(
        pageKey("ABC", KeyAction.PageLetters, weight = 1.5f),
        pageKey("Fn", KeyAction.PageFunction, weight = 1f),
        ESC_KEY,
        SPACE_KEY,
        ENTER_KEY
    )
)

/** 功能页 */
private val FUNCTION_ROWS: List<List<KeyDef>> = listOf(
    listOf(
        specialKey("F1", LwjglGlfwKeycode.GLFW_KEY_F1.toInt()),
        specialKey("F2", LwjglGlfwKeycode.GLFW_KEY_F2.toInt()),
        specialKey("F3", LwjglGlfwKeycode.GLFW_KEY_F3.toInt()),
        specialKey("F4", LwjglGlfwKeycode.GLFW_KEY_F4.toInt()),
        specialKey("F5", LwjglGlfwKeycode.GLFW_KEY_F5.toInt()),
        specialKey("F6", LwjglGlfwKeycode.GLFW_KEY_F6.toInt())
    ),
    listOf(
        specialKey("F7", LwjglGlfwKeycode.GLFW_KEY_F7.toInt()),
        specialKey("F8", LwjglGlfwKeycode.GLFW_KEY_F8.toInt()),
        specialKey("F9", LwjglGlfwKeycode.GLFW_KEY_F9.toInt()),
        specialKey("F10", LwjglGlfwKeycode.GLFW_KEY_F10.toInt()),
        specialKey("F11", LwjglGlfwKeycode.GLFW_KEY_F11.toInt()),
        specialKey("F12", LwjglGlfwKeycode.GLFW_KEY_F12.toInt())
    ),
    listOf(
        ESC_KEY,
        TAB_KEY,
        specialKey("Ins", LwjglGlfwKeycode.GLFW_KEY_INSERT.toInt()),
        specialKey("Del", LwjglGlfwKeycode.GLFW_KEY_DELETE.toInt()),
        specialKey("Home", LwjglGlfwKeycode.GLFW_KEY_HOME.toInt()),
        specialKey("End", LwjglGlfwKeycode.GLFW_KEY_END.toInt())
    ),
    listOf(
        specialKey("PgUp", LwjglGlfwKeycode.GLFW_KEY_PAGE_UP.toInt()),
        specialKey("PgDn", LwjglGlfwKeycode.GLFW_KEY_PAGE_DOWN.toInt()),
        specialKey("←", LwjglGlfwKeycode.GLFW_KEY_LEFT.toInt(), repeat = true),
        specialKey("↑", LwjglGlfwKeycode.GLFW_KEY_UP.toInt(), repeat = true),
        specialKey("↓", LwjglGlfwKeycode.GLFW_KEY_DOWN.toInt(), repeat = true),
        specialKey("→", LwjglGlfwKeycode.GLFW_KEY_RIGHT.toInt(), repeat = true)
    ),
    listOf(
        modifierKey("Ctrl", LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL.toInt(), KeyAction.Ctrl),
        modifierKey("Alt", LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT.toInt(), KeyAction.Alt),
        modifierKey("Shift", LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT.toInt(), KeyAction.Shift, weight = 1.2f).let {
            it.copy(icon = KeyIcon.Shift)
        },
        SPACE_KEY.copy(weight = 2.5f),
        specialKey(
            label = "Backspace",
            keycode = LwjglGlfwKeycode.GLFW_KEY_BACKSPACE.toInt(),
            action = KeyAction.Backspace,
            weight = 1.2f,
            repeat = true,
            icon = KeyIcon.Backspace
        ),
        ENTER_KEY.copy(weight = 1.2f),
        pageKey("ABC", KeyAction.PageLetters, weight = 1.2f)
    )
)

/**
 * 获取指定页面的按键行定义
 */
fun keyboardRowsFor(page: KeyboardPage): List<List<KeyDef>> = when (page) {
    KeyboardPage.Letters -> LETTERS_ROWS
    KeyboardPage.Symbols -> SYMBOLS_ROWS
    KeyboardPage.Function -> FUNCTION_ROWS
}
