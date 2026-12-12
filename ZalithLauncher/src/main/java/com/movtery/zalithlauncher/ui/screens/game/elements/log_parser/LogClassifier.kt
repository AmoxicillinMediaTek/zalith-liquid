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

package com.movtery.zalithlauncher.ui.screens.game.elements.log_parser

/**
 * 日志等级，按严重程度从低到高排列
 */
enum class LogLevel {
    TRACE,
    DEBUG,
    INFO,
    WARN,
    ERROR
}

/**
 * 单行日志等级识别
 *
 * 识别结果只依赖当前行和上一行的等级，方便在追加日志时一次性完成分类。
 */
object LogClassifier {
    /** Minecraft / Log4j 风格的等级标记，例如 `[main/INFO]` 或 `[Render thread/ERROR]` */
    private val levelMarker = Regex("""\[[^\]/]+/(TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL)\]""")

    /** 不带中括号的 Java 日志前缀 */
    private val errorPrefixes = listOf(
        "ERROR:",
        "SEVERE:",
        "FATAL:",
        "Exception in thread"
    )

    /** 以异常/错误类名加冒号开头的行，例如 NullPointerException: ... */
    private val exceptionAtStart = Regex("""^[A-Za-z_$][\w.$]*(?:Exception|Error):""")

    /** 以 java.lang 包中的 Error/Exception 开头的行，例如 java.lang.OutOfMemoryError */
    private val javaLangErrorAtStart = Regex("""^java\.lang\.[\w.$]*(?:Error|Exception)\b""")

    /**
     * 分类一行日志。
     *
     * 未带等级标记的续行（堆栈、Caused by、Suppressed、普通包裹文本等）继承上一行等级，
     * 没有上一行时按 INFO 处理。
     */
    fun classify(line: String, previous: LogLevel?): LogLevel {
        val marker = levelMarker.find(line)?.groupValues?.get(1)
        if (marker != null) {
            return when (marker) {
                "TRACE" -> LogLevel.TRACE
                "DEBUG" -> LogLevel.DEBUG
                "INFO" -> LogLevel.INFO
                "WARN", "WARNING" -> LogLevel.WARN
                "ERROR", "FATAL" -> LogLevel.ERROR
                else -> LogLevel.INFO
            }
        }

        if (line.startsWith("WARNING:")) return LogLevel.WARN
        if (errorPrefixes.any { line.startsWith(it) }) return LogLevel.ERROR
        if (exceptionAtStart.containsMatchIn(line) || javaLangErrorAtStart.containsMatchIn(line)) {
            return LogLevel.ERROR
        }

        return previous ?: LogLevel.INFO
    }
}
