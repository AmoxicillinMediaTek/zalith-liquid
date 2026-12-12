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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import com.movtery.zalithlauncher.bridge.LoggerBridge
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.screens.game.elements.log_parser.LogClassifier
import com.movtery.zalithlauncher.ui.screens.game.elements.log_parser.LogHighlighter
import com.movtery.zalithlauncher.ui.screens.game.elements.log_parser.LogLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds

/** 游戏日志的最大保留行数 */
private const val MAX_LOG_LINES = 2048

/**
 * 单条游戏日志
 */
data class LogLine(
    val id: Long,
    val text: AnnotatedString,
    /** 追加时分类得到的等级，用于后续索引与筛选 */
    val level: LogLevel
)

/**
 * 本次追加是否包含警告/错误
 */
data class AppendResult(val hasWarning: Boolean, val hasError: Boolean)

/**
 * 日志缓冲区、每行等级以及警告/错误索引
 *
 * 警告和错误索引使用不会因淘汰而改变绝对序号，配合 [evictedCount] 映射回当前缓冲区。
 */
class LogStore {
    val lines = mutableStateListOf<LogLine>()
    val warningIndices = mutableStateListOf<Int>()
    val errorIndices = mutableStateListOf<Int>()

    private var evictedCountState by mutableIntStateOf(0)
    val evictedCount: Int get() = evictedCountState

    private val lineId = AtomicLong(0)
    private var nextIndex = 0
    private var lastLevel: LogLevel? = null

    fun append(texts: List<AnnotatedString>): AppendResult {
        if (texts.isEmpty()) return AppendResult(hasWarning = false, hasError = false)

        val newLines = ArrayList<LogLine>(texts.size)
        val newWarnings = ArrayList<Int>()
        val newErrors = ArrayList<Int>()

        for (text in texts) {
            val level = LogClassifier.classify(text.text, lastLevel)
            lastLevel = level
            val index = nextIndex++
            newLines.add(LogLine(lineId.incrementAndGet(), text, level))
            when (level) {
                LogLevel.WARN -> newWarnings.add(index)
                LogLevel.ERROR -> newErrors.add(index)
                else -> Unit
            }
        }

        lines.addAll(newLines)
        if (newWarnings.isNotEmpty()) warningIndices.addAll(newWarnings)
        if (newErrors.isNotEmpty()) errorIndices.addAll(newErrors)

        val overflow = lines.size - MAX_LOG_LINES
        if (overflow > 0) {
            lines.subList(0, overflow).clear()
            evictedCountState += overflow
            warningIndices.dropBefore(evictedCountState)
            errorIndices.dropBefore(evictedCountState)
        }

        return AppendResult(
            hasWarning = newWarnings.isNotEmpty(),
            hasError = newErrors.isNotEmpty()
        )
    }

    fun lineAt(absoluteIndex: Int): LogLine? =
        lines.getOrNull(absoluteIndex - evictedCount)

    fun count(tab: LogTab): Int = when (tab) {
        LogTab.ALL -> lines.size
        LogTab.WARN -> warningIndices.size
        LogTab.ERROR -> errorIndices.size
    }

    fun clear() {
        lines.clear()
        warningIndices.clear()
        errorIndices.clear()
        evictedCountState = 0
        nextIndex = 0
        lastLevel = null
    }
}

/**
 * 丢弃已经被缓冲区淘汰的绝对索引
 */
private fun MutableList<Int>.dropBefore(threshold: Int) {
    var first = 0
    while (first < size && this[first] < threshold) first++
    if (first > 0) subList(0, first).clear()
}

/**
 * 将一次回调中的多行文本拆成逐行日志
 */
private fun splitLogLines(raw: String): List<String> {
    if (raw.isEmpty()) return emptyList()
    val parts = raw.split('\n')
    return if (parts.last().isEmpty()) parts.dropLast(1) else parts
}

/**
 * 游戏会话级别的日志捕获与缓冲区
 *
 * 该对象由游戏处理器持有，生命周期与游戏会话一致，而不是跟随日志面板的显示/隐藏。
 * 是否在关闭面板时停止捕获并清空缓冲区由日志面板根据设置决定。
 */
class LogSession {
    val store = LogStore()

    private val pending = Collections.synchronizedList(mutableListOf<String>())
    private val clearGeneration = AtomicInteger(0)

    private val _updates = MutableSharedFlow<AppendResult>(extraBufferCapacity = 64)
    /** 每次成功追加日志时发出，无订阅者时直接丢弃 */
    val updates: SharedFlow<AppendResult> = _updates.asSharedFlow()

    private var captureJob: Job? = null
    @Volatile
    private var captureId = 0

    /** 开始捕获来自原生日志监听器的输出 */
    @Synchronized
    fun start() {
        if (captureJob?.isActive == true) return

        val id = ++captureId
        val flushInterval = GameSettings.logBufferFlushInterval.getValue().toLong()

        LoggerBridge.setListener { log ->
            synchronized(pending) {
                pending.add(log)
            }
        }

        captureJob = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val highlighter = LogHighlighter()
                while (isActive) {
                    try {
                        ensureActive()
                        delay(flushInterval.milliseconds)
                        val generation = clearGeneration.get()
                        val batch = mutableListOf<String>()

                        synchronized(pending) {
                            if (pending.isNotEmpty()) {
                                batch.addAll(pending)
                                pending.clear()
                            }
                        }
                        if (batch.isEmpty()) continue

                        val texts = batch.flatMap { raw ->
                            splitLogLines(raw).map { line ->
                                highlighter.highlight(line)
                            }
                        }
                        withContext(Dispatchers.Main) {
                            if (generation != clearGeneration.get()) return@withContext
                            if (texts.isEmpty()) return@withContext

                            val appended = store.append(texts)
                            _updates.tryEmit(appended)
                        }
                    } catch (_: CancellationException) {
                        break
                    }
                }
            } finally {
                if (id == captureId) {
                    LoggerBridge.setListener(null)
                }
            }
        }
    }

    /** 停止捕获并解除原生日志监听器 */
    @Synchronized
    fun stop() {
        captureId++
        captureJob?.cancel()
        captureJob = null
        LoggerBridge.setListener(null)
    }

    /** 清空缓冲区与警告/错误索引，正在处理中的一批日志不会在清空后重新出现 */
    @Synchronized
    fun clear() {
        clearGeneration.incrementAndGet()
        store.clear()
        synchronized(pending) {
            pending.clear()
        }
    }
}
