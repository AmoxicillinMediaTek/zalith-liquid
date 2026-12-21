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

package com.movtery.zalithlauncher.ui.screens.main.crashlogs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.FastScrollbar
import com.movtery.zalithlauncher.ui.liquidglass.glass
import com.movtery.zalithlauncher.ui.theme.backgroundColor
import com.movtery.zalithlauncher.ui.theme.onBackgroundColor
import com.movtery.zalithlauncher.utils.file.readLogTail
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 崩溃页面日志查看器最多读取的体积 */
private const val CRASH_LOG_MAX_BYTES: Long = 2L * 1024 * 1024
/** 崩溃页面日志查看器最多展示的行数 */
private const val CRASH_LOG_MAX_LINES = 5000

private sealed interface CrashLogState {
    data object Loading : CrashLogState
    data object Missing : CrashLogState
    data class Loaded(
        val lines: List<String>,
        val truncated: Boolean
    ) : CrashLogState
}

/**
 * 在崩溃页面内部展示运行日志，避免离开当前任务栈。
 */
@Composable
fun CrashLogScreen(
    logFile: File,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var state by remember(logFile) {
        mutableStateOf<CrashLogState>(CrashLogState.Loading)
    }

    LaunchedEffect(logFile) {
        state = CrashLogState.Loading
        state = withContext(Dispatchers.IO) {
            loadLog(logFile)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = backgroundColor(),
        contentColor = onBackgroundColor()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CrashLogTopBar(
                onBack = onBack,
                modifier = Modifier.fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (val current = state) {
                    is CrashLogState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(24.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    is CrashLogState.Missing -> {
                        Text(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(all = 16.dp),
                            text = stringResource(R.string.crash_log_not_found),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    is CrashLogState.Loaded -> {
                        CrashLogList(
                            lines = current.lines,
                            truncated = current.truncated,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashLogTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .height(48.dp)
            .glass(
                shape = RoundedCornerShape(22.dp),
                tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                blurRadius = 10.dp,
                surfaceAlpha = 0.42f
            )
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.generic_back)
            )
        }
        Text(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            text = stringResource(R.string.versions_overview_log),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CrashLogList(
    lines: List<String>,
    truncated: Boolean,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (truncated) {
                item(key = "truncated") {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        text = stringResource(R.string.crash_log_truncated),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            itemsIndexed(
                items = lines,
                key = { index, _ -> "line_$index" }
            ) { _, line ->
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = line,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    )
                )
            }
        }
        FastScrollbar(
            listState = listState,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

private fun loadLog(file: File): CrashLogState {
    if (!file.exists() || !file.isFile) {
        return CrashLogState.Missing
    }

    return runCatching {
        val tail = readLogTail(file, CRASH_LOG_MAX_BYTES)
        val allLines = tail.text.lineSequence().toList()
        val lines = if (allLines.size > CRASH_LOG_MAX_LINES) {
            allLines.takeLast(CRASH_LOG_MAX_LINES)
        } else {
            allLines
        }

        CrashLogState.Loaded(
            lines = lines,
            truncated = tail.truncated || allLines.size > CRASH_LOG_MAX_LINES
        )
    }.getOrElse { error ->
        Logger.warning("ViewLog", "Unable to read log file!", error)
        CrashLogState.Missing
    }
}
