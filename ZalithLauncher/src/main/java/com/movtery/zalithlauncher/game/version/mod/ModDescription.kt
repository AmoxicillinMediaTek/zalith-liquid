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

package com.movtery.zalithlauncher.game.version.mod

/**
 * 模组描述的最大长度
 */
private const val MAX_MOD_DESCRIPTION_LENGTH = 300

/**
 * 简单格式代码（节符号 + 一个字符）
 */
private val FORMAT_CODE_PATTERN = Regex("§[\\s\\S]")

/**
 * 连续的空白字符（换行、制表符、空格等）
 */
private val WHITESPACE_PATTERN = Regex("\\s+")

/**
 * 规范化模组描述
 *
 * 去除换行、制表符与重复空格，将其合并为单个空格；
 * 去除简单格式代码（如 "§a"）；最后裁剪到最大长度。
 *
 * @param raw 模组文件内读取到的原始描述
 * @return 规范化后的描述；没有有效描述时返回 null
 */
fun normalizeModDescription(raw: String?): String? {
    if (raw.isNullOrBlank()) return null

    return try {
        val text = raw
            .replace(FORMAT_CODE_PATTERN, "")
            .replace(WHITESPACE_PATTERN, " ")
            .trim()

        if (text.isEmpty()) null else text.take(MAX_MOD_DESCRIPTION_LENGTH)
    } catch (e: Exception) {
        //单个模组的描述异常不应影响整个列表
        null
    }
}
