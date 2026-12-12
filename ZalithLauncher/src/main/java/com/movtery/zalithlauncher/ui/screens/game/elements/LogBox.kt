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

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.GameSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.launch

/** 警告标签页的强调色 */
private val WarningColor = Color(0xFFFFC107)

/** 错误标签页的强调色 */
private val ErrorColor = Color(0xFFFF6B6B)

/**
 * 请求滚动到某个标签页的底部
 */
private data class ScrollRequest(val tab: LogTab, val animated: Boolean)

@Composable
fun LogBox(
    enableLog: Boolean,
    onClose: () -> Unit,
    session: LogSession? = null,
    selectedTab: LogTab = LogTab.ALL,
    onTabChange: (LogTab) -> Unit = {},
    showTabs: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activeTab = if (showTabs) selectedTab else LogTab.ALL

    // 游戏会话传入的日志会话由调用方持有；独立使用时（JVM 启动屏）在组合内创建
    val ownsSession = session == null
    val localSession = remember { LogSession() }
    val logSession = session ?: localSession
    val store = logSession.store

    val allListState = rememberLazyListState()
    val warningListState = rememberLazyListState()
    val errorListState = rememberLazyListState()
    val activeListState = when (activeTab) {
        LogTab.ALL -> allListState
        LogTab.WARN -> warningListState
        LogTab.ERROR -> errorListState
    }

    //元素表示该次滚动是否使用动画，自动跟随日志的滚动不带动画
    val scrollChannel = remember { mutableStateOf<Channel<ScrollRequest>?>(null) }

    var autoScrollDown by remember { mutableStateOf(true) }

    val currentTab by rememberUpdatedState(activeTab)
    val currentAutoScroll by rememberUpdatedState(autoScrollDown)

    val textSize = GameSettings.logTextSize.state
    val fontSize = remember(textSize) {
        TextUnit(textSize.toFloat(), TextUnitType.Sp)
    }
    val lineHeight = remember(textSize) {
        TextUnit(textSize.toFloat() * 1.1f, TextUnitType.Sp)
    }

    DisposableEffect(logSession, ownsSession) {
        onDispose {
            if (ownsSession) logSession.stop()
        }
    }

    LaunchedEffect(activeTab) {
        if (autoScrollDown) {
            scrollChannel.value?.trySend(ScrollRequest(activeTab, animated = false))
        }
    }

    LaunchedEffect(enableLog, logSession) {
        if (enableLog) {
            val channel = Channel<ScrollRequest>(capacity = 100)
            scrollChannel.value = channel
            logSession.start()

            //打开面板时，如果正在自动滚动，直接跳到底部
            if (autoScrollDown) {
                channel.trySend(ScrollRequest(activeTab, animated = false))
            }

            //追加日志时，仅当当前标签页有新内容时跟随滚动
            launch(Dispatchers.Main) {
                logSession.updates.collect { appended ->
                    val activeTabChanged = when (currentTab) {
                        LogTab.ALL -> true
                        LogTab.WARN -> appended.hasWarning
                        LogTab.ERROR -> appended.hasError
                    }
                    if (currentAutoScroll && activeTabChanged) {
                        channel.trySend(ScrollRequest(currentTab, animated = false))
                    }
                }
            }

            //自动滚动部分
            launch(Dispatchers.Main) {
                channel.consumeAsFlow().collect { request ->
                    val count = store.count(request.tab)
                    if (count > 0) {
                        val state = when (request.tab) {
                            LogTab.ALL -> allListState
                            LogTab.WARN -> warningListState
                            LogTab.ERROR -> errorListState
                        }
                        runCatching {
                            if (request.animated) state.animateScrollToItem(count - 1)
                            else state.scrollToItem(count - 1)
                        }.onFailure {
                            if (it is CancellationException) throw it
                        }
                    }
                }
            }
        } else {
            scrollChannel.value = null
            //会话由调用方持有时，开启“不压缩”则保留缓冲区并继续捕获
            val retain = !ownsSession && GameSettings.noCompactLog.getValue()
            if (!retain) {
                logSession.stop()
                logSession.clear()
            }
        }
    }

    if (enableLog) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .then(
                    if (showTabs) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (showTabs) {
                    LogTabBar(
                        selectedTab = selectedTab,
                        warningCount = store.warningIndices.size,
                        errorCount = store.errorIndices.size,
                        onTabChange = onTabChange
                    )
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    color = Color.Black.copy(alpha = 0.5f),
                    contentColor = Color.White
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            state = activeListState
                        ) {
                            if (activeTab == LogTab.ALL) {
                                items(store.lines, key = { it.id }) { line ->
                                    LogLineText(
                                        text = line.text,
                                        fontSize = fontSize,
                                        lineHeight = lineHeight
                                    )
                                }
                            } else {
                                val indices = if (activeTab == LogTab.WARN) {
                                    store.warningIndices
                                } else {
                                    store.errorIndices
                                }
                                items(count = indices.size, key = { indices[it] }) { position ->
                                    val absoluteIndex = indices[position]
                                    store.lineAt(absoluteIndex)?.let { line ->
                                        LogLineText(
                                            text = line.text,
                                            fontSize = fontSize,
                                            lineHeight = lineHeight
                                        )
                                    }
                                }
                            }
                        }

                        val emptyText = when {
                            activeTab == LogTab.WARN && store.warningIndices.isEmpty() ->
                                stringResource(R.string.game_log_empty_warnings)
                            activeTab == LogTab.ERROR && store.errorIndices.isEmpty() ->
                                stringResource(R.string.game_log_empty_errors)
                            else -> null
                        }
                        if (emptyText != null) {
                            Text(
                                text = emptyText,
                                modifier = Modifier.align(Alignment.Center),
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            //右侧控制区域
            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                color = Color.White.copy(0.4f)
            )
            Surface(
                modifier = Modifier.fillMaxHeight(),
                color = Color.Black.copy(alpha = 0.7f),
                contentColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 4.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    //关闭
                    LogBoxIconButton(
                        onClick = onClose,
                        toggle = false
                    ) {
                        Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null
                        )
                    }
                    //清理
                    LogBoxIconButton(
                        onClick = {
                            logSession.clear()
                        },
                        toggle = false
                    ) {
                        Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_delete_outlined),
                            contentDescription = null
                        )
                    }
                    //自动滚动
                    LogBoxIconButton(
                        onClick = {
                            val value = !autoScrollDown
                            autoScrollDown = value
                            if (value) {
                                scrollChannel.value?.trySend(
                                    ScrollRequest(activeTab, animated = true)
                                )
                            }
                        },
                        toggle = autoScrollDown,
                    ) {
                        Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_list_down),
                            contentDescription = null
                        )
                    }
                    //滚动到底部
                    LogBoxIconButton(
                        onClick = {
                            scrollChannel.value?.trySend(
                                ScrollRequest(activeTab, animated = true)
                            )
                        },
                        toggle = false
                    ) {
                        Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_arrow_cool_down),
                            contentDescription = null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogTabBar(
    selectedTab: LogTab,
    warningCount: Int,
    errorCount: Int,
    onTabChange: (LogTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(Color.Black.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LogTabItem(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                label = stringResource(R.string.game_log_tab_all),
                selected = selectedTab == LogTab.ALL,
                count = null,
                accent = Color.White,
                onClick = { onTabChange(LogTab.ALL) }
            )
            LogTabItem(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                label = stringResource(R.string.game_log_tab_warnings),
                selected = selectedTab == LogTab.WARN,
                count = warningCount,
                accent = WarningColor,
                onClick = { onTabChange(LogTab.WARN) }
            )
            LogTabItem(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                label = stringResource(R.string.game_log_tab_errors),
                selected = selectedTab == LogTab.ERROR,
                count = errorCount,
                accent = ErrorColor,
                onClick = { onTabChange(LogTab.ERROR) }
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = Color.White.copy(alpha = 0.12f)
        )
    }
}

@Composable
private fun LogTabItem(
    label: String,
    selected: Boolean,
    count: Int?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
        label = "logTabBackground"
    )

    Box(
        modifier = modifier.clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(background)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
            if (count != null && count > 0) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (count > 999) "999+" else count.toString(),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LogLineText(
    text: AnnotatedString,
    fontSize: TextUnit,
    lineHeight: TextUnit
) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        fontSize = fontSize,
        lineHeight = lineHeight
    )
}

@Composable
private fun LogBoxIconButton(
    onClick: () -> Unit,
    toggle: Boolean,
    icon: @Composable (() -> Unit)
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (toggle) {
                Color.White.copy(0.4f)
            } else {
                Color.Transparent
            }
        ),
        shape = MaterialTheme.shapes.medium,
        content = icon
    )
}
