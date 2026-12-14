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

package com.movtery.zalithlauncher.ai

/**
 * OpenAI 兼容服务地址规范化。
 *
 * 用户常见的填写方式：
 * - `api.openai.com`（缺少协议）
 * - `https://api.openai.com/v1/`（多余斜杠）
 * - `https://api.openai.com/v1/chat/completions`（误填完整接口）
 *
 * 统一规范化为 `scheme://host/path`，并去掉末尾的 `/chat/completions`。
 * 该函数是纯函数，便于在任何线程调用。
 */
object AiUrl {
    /**
     * 规范化 Base URL，结果永不包含末尾斜杠。
     * 输入为空时返回空字符串。
     */
    fun normalizeBase(raw: String): String {
        val input = raw.trim()
        if (input.isEmpty()) return ""

        val withScheme = when {
            input.startsWith("http://", ignoreCase = true) -> input
            input.startsWith("https://", ignoreCase = true) -> input
            else -> "https://$input"
        }

        var result = withScheme
        // 去掉重复的斜杠（保留协议中的 ://）
        val schemeEnd = result.indexOf("://")
        if (schemeEnd > 0) {
            val head = result.substring(0, schemeEnd + 3)
            val tail = result.substring(schemeEnd + 3).replace(Regex("/{2,}"), "/")
            result = head + tail
        }

        // 误填完整接口时回退到 /v1
        val lower = result.lowercase()
        val completions = "/chat/completions"
        if (lower.endsWith(completions)) {
            result = result.substring(0, result.length - completions.length)
        }

        return result.trimEnd('/')
    }

    /**
     * 拼接接口路径，例如 [normalizeBase] + `/models`。
     */
    fun join(baseUrl: String, path: String): String {
        val base = normalizeBase(baseUrl)
        val suffix = path.trimStart('/')
        return if (base.isEmpty()) suffix else "$base/$suffix"
    }

    /**
     * 是否使用了明文 http。
     */
    fun isInsecure(baseUrl: String): Boolean =
        normalizeBase(baseUrl).startsWith("http://", ignoreCase = true)
}
