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

package com.movtery.zalithlauncher.utils.file

import java.io.File
import java.io.RandomAccessFile

/**
 * 日志尾部内容
 * @param text 读取到的文本
 * @param truncated 是否因为体积限制而丢弃了更早的内容
 */
data class LogTail(
    val text: String,
    val truncated: Boolean
)

/**
 * 读取文件末尾的日志内容，避免把超大日志完整读入内存。
 * 当发生截断时，会从首个完整行开始返回，防止开头出现半个字符或半行日志。
 */
fun readLogTail(file: File, maxBytes: Long): LogTail {
    require(maxBytes in 1..Int.MAX_VALUE.toLong()) {
        "maxBytes must be between 1 and Int.MAX_VALUE"
    }

    val size = file.length()
    if (size <= maxBytes) {
        return LogTail(text = file.readText(), truncated = false)
    }

    RandomAccessFile(file, "r").use { raf ->
        raf.seek(size - maxBytes)
        val bytes = ByteArray(maxBytes.toInt())
        raf.readFully(bytes)
        val text = String(bytes, Charsets.UTF_8)
            // 截断位置可能留下不完整的字符，解码成替换字符后去掉
            .trimStart('\uFFFD')

        // 从首个换行处开始，避免截断处留下半个字符导致首行乱码
        // 窗口内没有换行时（超长单行）则不截断，保留内容
        val firstNewline = text.indexOf('\n')
        val content = if (firstNewline >= 0 && firstNewline < text.length - 1) {
            text.substring(firstNewline + 1)
        } else {
            text
        }

        return LogTail(text = content, truncated = true)
    }
}
