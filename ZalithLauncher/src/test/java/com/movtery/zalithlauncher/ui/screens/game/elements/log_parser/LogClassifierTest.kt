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

import org.junit.Assert.assertEquals
import org.junit.Test

class LogClassifierTest {
    @Test
    fun `level markers are classified by their name`() {
        assertEquals(LogLevel.TRACE, LogClassifier.classify("[main/TRACE]: x", null))
        assertEquals(LogLevel.DEBUG, LogClassifier.classify("[main/DEBUG]: x", null))
        assertEquals(LogLevel.INFO, LogClassifier.classify("[main/INFO]: x", null))
        assertEquals(LogLevel.WARN, LogClassifier.classify("[Render thread/WARN]: x", null))
        assertEquals(LogLevel.WARN, LogClassifier.classify("[main/WARNING]: x", null))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("[main/ERROR]: x", null))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("[main/FATAL]: x", null))
    }

    @Test
    fun `the first level marker wins`() {
        assertEquals(
            LogLevel.WARN,
            LogClassifier.classify("[main/WARN]: previous [main/ERROR] in text", null)
        )
    }

    @Test
    fun `java style prefixes are classified without a marker`() {
        assertEquals(LogLevel.WARN, LogClassifier.classify("WARNING: deprecated call", null))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("ERROR: failed", null))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("SEVERE: failed", null))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("FATAL: failed", null))
        assertEquals(
            LogLevel.ERROR,
            LogClassifier.classify("Exception in thread \"main\" java.lang.NullPointerException", null)
        )
    }

    @Test
    fun `exception and error types at the start are classified as errors`() {
        assertEquals(
            LogLevel.ERROR,
            LogClassifier.classify("java.lang.OutOfMemoryError: Java heap space", null)
        )
        assertEquals(
            LogLevel.ERROR,
            LogClassifier.classify("java.lang.NullPointerException: value", null)
        )
        assertEquals(
            LogLevel.ERROR,
            LogClassifier.classify("org.example.ModException: broken", null)
        )
    }

    @Test
    fun `unmarked continuation lines inherit the previous level`() {
        assertEquals(LogLevel.ERROR, LogClassifier.classify("\tat a.b.C.d(C.java:1)", LogLevel.ERROR))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("Caused by: java.lang.RuntimeException", LogLevel.ERROR))
        assertEquals(LogLevel.ERROR, LogClassifier.classify("Suppressed: java.lang.Exception", LogLevel.ERROR))
        assertEquals(LogLevel.WARN, LogClassifier.classify("... 3 more", LogLevel.WARN))
        assertEquals(LogLevel.WARN, LogClassifier.classify("wrapped message", LogLevel.WARN))
    }

    @Test
    fun `unmarked lines default to info without a previous level`() {
        assertEquals(LogLevel.INFO, LogClassifier.classify("plain message", null))
    }
}
