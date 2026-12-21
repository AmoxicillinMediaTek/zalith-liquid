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

package com.movtery.zalithlauncher.ui.screens.content.versions

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.ManagedContent
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.CardTitleLayout
import com.movtery.zalithlauncher.ui.components.FastScrollbar
import com.movtery.zalithlauncher.ui.components.PullToRefreshLayout
import com.movtery.zalithlauncher.ui.components.ScalingLabel
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleTextInputField
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.versions.layouts.VersionChunkBackground
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.utils.animation.getAnimateTween
import com.movtery.zalithlauncher.utils.formatDate
import com.movtery.zalithlauncher.utils.file.formatFileSize
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.sendToast
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val TAG = "CrashReportsManager"

/** 崩溃报告预览读取的体积上限，超过则只展示前一部分 */
private const val MAX_CRASH_REPORT_BYTES: Long = 2L * 1024 * 1024
/** 列表摘要最多读取的字节数，崩溃报告头部信息都在这部分内 */
private const val SUMMARY_READ_BYTES = 4 * 1024

private val EXCEPTION_LINE_REGEX = Regex("^[\\w.]+(?:Exception|Error)(?::.*)?\\z")

/** 崩溃报告来源（由文件名后缀判断） */
enum class CrashReportSide {
    CLIENT,
    SERVER
}

/**
 * 单个崩溃报告的信息
 */
data class CrashReportInfo(
    override val file: File,
    val summary: String,
    /** 报告中 Time: 行的内容，没有则为 null */
    val reportTime: String?,
    val lastModified: Long,
    val size: Long,
    val name: String
) : ManagedContent {
    override val key: String get() = file.absolutePath

    val side: CrashReportSide?
        get() = when {
            name.endsWith("-client.txt", ignoreCase = true) ||
                    name.endsWith("-client.log", ignoreCase = true) -> CrashReportSide.CLIENT
            name.endsWith("-server.txt", ignoreCase = true) ||
                    name.endsWith("-server.log", ignoreCase = true) -> CrashReportSide.SERVER
            else -> null
        }

    override fun matchesQuery(query: String, context: Context?): Boolean =
        query.isBlank() ||
                name.contains(query, ignoreCase = true) ||
                summary.contains(query, ignoreCase = true)
}

private data class CachedSummary(
    val lastModified: Long,
    val summary: String,
    val reportTime: String?
)

@HiltViewModel
class CrashReportsViewModel @Inject constructor() : ViewModel() {

    private var crashDir: File? = null
    private var refreshJob: Job? = null

    /** 为 null 表示尚未完成首次扫描 */
    var items by mutableStateOf<List<CrashReportInfo>?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set

    private val summaries = mutableMapOf<String, CachedSummary>()

    /**
     * 记录崩溃报告目录并重新扫描
     *
     * 每次屏幕重新进入组合时都会调用，用于在查看器返回后刷新列表
     */
    fun initDirectory(dir: File) {
        val target = runCatching { dir.canonicalFile }.getOrElse { dir }
        crashDir = target
        refresh()
    }

    fun updateQuery(text: String) {
        query = text
    }

    fun refresh() {
        val dir = crashDir ?: return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            loading = true
            loadFailed = false
            try {
                val scanned = withContext(Dispatchers.IO) { scan(dir) }
                items = scanned
                //只保留仍然存在的选中项，返回查看器后选择状态不丢失
                val existing = scanned.mapTo(HashSet()) { it.key }
                selected = selected.intersect(existing)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to list crash reports", e)
                loadFailed = true
            } finally {
                if (refreshJob === currentJob) {
                    loading = false
                    refreshJob = null
                }
            }
        }
    }

    fun toggleSelected(info: CrashReportInfo) {
        selected = if (info.key in selected) selected - info.key else selected + info.key
    }

    fun selectAll(visible: List<CrashReportInfo>) {
        selected = selected + visible.map { it.key }
    }

    fun clearSelection() {
        selected = emptySet()
    }

    fun selectedItems(): List<CrashReportInfo> {
        val selectedKeys = selected
        return items.orEmpty().filter { it.key in selectedKeys }
    }

    fun deleteReports(
        reports: List<CrashReportInfo>,
        onResult: (Boolean) -> Unit
    ) {
        val dir = crashDir ?: return onResult(false)
        if (reports.isEmpty()) return onResult(false)
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                var allDeleted = true
                reports.forEach { info ->
                    if (!deleteVerified(dir, info.file)) {
                        allDeleted = false
                    }
                }
                allDeleted
            }
            if (deleted) {
                val removed = reports.mapTo(HashSet()) { it.file.absolutePath }
                items = items?.filterNot { it.file.absolutePath in removed }
                selected = selected - reports.mapTo(HashSet()) { it.key }
                synchronized(summaries) { summaries.keys.removeAll(removed) }
            }
            //无论完整删除还是部分失败，都以磁盘为准重新同步
            refresh()
            onResult(deleted)
        }
    }

    private suspend fun CoroutineScope.scan(dir: File): List<CrashReportInfo> {
        val canonicalDir = runCatching { dir.canonicalFile }.getOrNull() ?: return emptyList()
        if (!canonicalDir.isDirectory) {
            synchronized(summaries) { summaries.clear() }
            return emptyList()
        }

        val files = canonicalDir.listFiles { file ->
            file.isFile &&
                    !file.name.startsWith(".") &&
                    (file.extension.equals("txt", ignoreCase = true) ||
                            file.extension.equals("log", ignoreCase = true))
        } ?: throw IOException("Unable to list ${canonicalDir.absolutePath}")

        val result = ArrayList<CrashReportInfo>(files.size)
        files.forEach { file ->
            ensureActive()
            val lastModified = file.lastModified()
            val cached = synchronized(summaries) { summaries[file.absolutePath] }
            val summary = if (cached != null && cached.lastModified == lastModified) {
                cached
            } else {
                readSummary(file).also {
                    synchronized(summaries) { summaries[file.absolutePath] = it }
                }
            }
            result.add(
                CrashReportInfo(
                    file = file,
                    summary = summary.summary.ifBlank { file.name },
                    reportTime = summary.reportTime,
                    lastModified = lastModified,
                    size = file.length(),
                    name = file.name
                )
            )
        }

        //清理已不存在文件的缓存
        val paths = files.mapTo(HashSet()) { it.absolutePath }
        synchronized(summaries) { summaries.keys.retainAll(paths) }

        return result.sortedByDescending { it.lastModified }
    }

    private fun readSummary(file: File): CachedSummary {
        return try {
            val bytes = ByteArray(SUMMARY_READ_BYTES)
            val read = file.inputStream().use { input ->
                var total = 0
                while (total < bytes.size) {
                    val count = input.read(bytes, total, bytes.size - total)
                    if (count < 0) break
                    total += count
                }
                total
            }
            val text = if (read > 0) String(bytes, 0, read, Charsets.UTF_8) else ""

            var description: String? = null
            var time: String? = null
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (description == null && line.startsWith("Description:", ignoreCase = true)) {
                    description = line.substringAfter(':').trim().ifBlank { null }
                }
                if (time == null && line.startsWith("Time:", ignoreCase = true)) {
                    time = line.substringAfter(':').trim().ifBlank { null }
                }
            }
            CachedSummary(file.lastModified(), description.orEmpty(), time)
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to read summary of ${file.name}", e)
            CachedSummary(file.lastModified(), "", null)
        }
    }

    private fun deleteVerified(dir: File, file: File): Boolean {
        return runCatching {
            val canonicalDir = dir.canonicalFile
            val canonicalFile = file.canonicalFile
            if (canonicalFile.parentFile != canonicalDir) return false
            canonicalFile.delete()
        }.getOrDefault(false)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CrashReportsManagerScreen(
    mainScreenKey: TitledNavKey?,
    versionsScreenKey: TitledNavKey?,
    version: Version,
    backToMainScreen: () -> Unit,
    eventViewModel: EventViewModel,
    onOpen: (CrashReportInfo) -> Unit
) {
    if (!version.isValid()) {
        backToMainScreen()
        return
    }

    val crashDir = remember(version) {
        VersionFolders.CRASH_REPORTS.getDir(version.getGameDir())
    }

    BaseScreen(
        levels1 = listOf(
            Pair(NestedNavKey.VersionSettings::class.java, mainScreenKey)
        ),
        Triple(NormalNavKey.Versions.CrashReportsManager, versionsScreenKey, false)
    ) { isVisible ->
        val viewModel: CrashReportsViewModel = hiltViewModel(
            key = version.toString() + "_" + VersionFolders.CRASH_REPORTS.folderName
        )

        LaunchedEffect(crashDir, isVisible) {
            //每次进入屏幕时重新扫描，覆盖首次进入与从查看器返回
            if (isVisible) viewModel.initDirectory(crashDir)
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refresh()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        var deleteTargets by remember { mutableStateOf<List<CrashReportInfo>?>(null) }

        deleteTargets?.let { targets ->
            SimpleAlertDialog(
                title = if (targets.size == 1) {
                    stringResource(R.string.crash_reports_delete_title)
                } else {
                    stringResource(R.string.crash_reports_delete_selected_title, targets.size)
                },
                text = {
                    Column {
                        targets.take(5).forEach { info ->
                            Text(text = info.name)
                        }
                        if (targets.size > 5) {
                            Text(text = stringResource(R.string.crash_reports_delete_more, targets.size - 5))
                        }
                    }
                },
                confirmText = stringResource(R.string.generic_delete),
                dismissText = stringResource(R.string.generic_cancel),
                onConfirm = {
                    val reports = targets
                    deleteTargets = null
                    viewModel.deleteReports(reports) { success ->
                        eventViewModel.sendToast(
                            androidText(
                                if (success) R.string.crash_reports_deleted
                                else R.string.crash_reports_delete_failed
                            )
                        )
                    }
                },
                onCancel = { deleteTargets = null }
            )
        }

        val ctx = rememberAnimatedContext(isVisible = isVisible)

        VersionChunkBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(all = 12.dp)
                .animated(ctx),
            paddingValues = PaddingValues()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val loadingState = viewModel.loading
                val loadFailed = viewModel.loadFailed
                val allItems = viewModel.items
                val query = viewModel.query
                val selected = viewModel.selected

                val visibleItems = remember(allItems, query) {
                    allItems.orEmpty().filter { it.matchesQuery(query, null) }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    CrashReportHeader(
                        modifier = Modifier.fillMaxWidth(),
                        query = query,
                        onQueryChange = { viewModel.updateQuery(it) },
                        isSelectionActive = selected.isNotEmpty(),
                        onDeleteChecked = {
                            viewModel.selectedItems().takeIf { it.isNotEmpty() }?.let {
                                deleteTargets = it
                            }
                        },
                        onSelectAll = {
                            if (loadingState.not()) {
                                viewModel.selectAll(visibleItems)
                            }
                        },
                        onClearSelection = { viewModel.clearSelection() },
                        onRefresh = { viewModel.refresh() },
                        enabled = !loadingState
                    )

                    PullToRefreshLayout(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        isRefreshing = loadingState && allItems != null,
                        enabled = !loadingState,
                        onRefresh = { viewModel.refresh() }
                    ) {
                        when {
                            allItems == null && loadingState -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LoadingIndicator()
                                }
                            }
                            loadFailed -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        ScalingLabel(
                                            text = stringResource(R.string.crash_reports_load_failed)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        ScalingLabel(
                                            text = stringResource(R.string.generic_retry),
                                            onClick = { viewModel.refresh() }
                                        )
                                    }
                                }
                            }
                            else -> {
                                CrashReportGrid(
                                    modifier = Modifier.fillMaxSize(),
                                    allItems = allItems,
                                    visibleItems = visibleItems,
                                    selected = selected,
                                    onToggleSelect = { viewModel.toggleSelected(it) },
                                    onOpen = onOpen
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashReportHeader(
    modifier: Modifier = Modifier,
    query: String,
    onQueryChange: (String) -> Unit,
    isSelectionActive: Boolean,
    onDeleteChecked: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onRefresh: () -> Unit,
    enabled: Boolean = true
) {
    CardTitleLayout(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimpleTextInputField(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
                value = query,
                onValueChange = onQueryChange,
                hint = {
                    Text(
                        text = stringResource(R.string.generic_search),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                color = itemColor(),
                contentColor = onItemColor(),
                singleLine = true,
                enabled = enabled
            )

            AnimatedVisibility(visible = isSelectionActive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDeleteChecked,
                        enabled = enabled
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_outlined),
                            contentDescription = stringResource(R.string.generic_delete)
                        )
                    }
                    IconButton(
                        onClick = onSelectAll,
                        enabled = enabled
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_select_all),
                            contentDescription = null
                        )
                    }
                    IconButton(
                        onClick = onClearSelection,
                        enabled = enabled
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_deselect),
                            contentDescription = null
                        )
                    }
                }
            }

            IconButton(
                onClick = onRefresh,
                enabled = enabled
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.generic_refresh)
                )
            }
        }
    }
}

@Composable
private fun CrashReportGrid(
    modifier: Modifier = Modifier,
    allItems: List<CrashReportInfo>?,
    visibleItems: List<CrashReportInfo>,
    selected: Set<String>,
    onToggleSelect: (CrashReportInfo) -> Unit,
    onOpen: (CrashReportInfo) -> Unit
) {
    if (allItems.isNullOrEmpty()) {
        Box(modifier = Modifier.fillMaxSize()) {
            ScalingLabel(
                modifier = Modifier.align(Alignment.Center),
                text = stringResource(R.string.crash_reports_no_reports)
            )
        }
        return
    }

    if (visibleItems.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize()) {
            ScalingLabel(
                modifier = Modifier.align(Alignment.Center),
                text = stringResource(R.string.generic_no_matching_items)
            )
        }
        return
    }

    val isSelectionMode = selected.isNotEmpty()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 220.dp),
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = visibleItems,
            key = { it.key }
        ) { info ->
            CrashReportItemLayout(
                info = info,
                selected = info.key in selected,
                isSelectionMode = isSelectionMode,
                onToggleSelect = { onToggleSelect(info) },
                onOpen = { onOpen(info) }
            )
        }
    }
}

@Composable
private fun CrashReportItemLayout(
    modifier: Modifier = Modifier,
    info: CrashReportInfo,
    selected: Boolean,
    isSelectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onOpen: () -> Unit,
    itemColor: Color = itemColor(),
    itemContentColor: Color = onItemColor(),
    borderColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = MaterialTheme.shapes.large
) {
    val borderWidth by animateDpAsState(if (selected) 2.dp else (-1).dp)
    val scale = remember { Animatable(initialValue = 0.95f) }

    LaunchedEffect(Unit) {
        scale.animateTo(targetValue = 1f, animationSpec = getAnimateTween())
    }

    Surface(
        modifier = modifier
            .graphicsLayer(scaleY = scale.value, scaleX = scale.value)
            .heightIn(min = 132.dp)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else {
                        onOpen()
                    }
                },
                onLongClick = {
                    if (!isSelectionMode) {
                        onToggleSelect()
                    }
                }
            ),
        shape = shape,
        color = itemColor,
        contentColor = itemContentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        modifier = Modifier.size(22.dp),
                        painter = painterResource(R.drawable.ic_bug_report_outlined),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = info.summary,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        info.side?.let { side ->
                            Spacer(modifier = Modifier.width(6.dp))
                            CrashReportSideChip(side = side)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = info.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = itemContentColor.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val timeText = remember(info.lastModified, info.reportTime) {
                    info.reportTime ?: formatDate(info.lastModified)
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = itemContentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatFileSize(info.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = itemContentColor.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
private fun CrashReportSideChip(side: CrashReportSide) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        contentColor = MaterialTheme.colorScheme.primary
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            text = stringResource(
                if (side == CrashReportSide.CLIENT) R.string.crash_reports_client
                else R.string.crash_reports_server
            ),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

private sealed interface CrashReportContent {
    data object Loading : CrashReportContent
    data class Success(val lines: List<String>) : CrashReportContent
    data object Failed : CrashReportContent
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CrashReportViewerScreen(
    key: NormalNavKey.Versions.CrashReportViewer,
    mainScreenKey: TitledNavKey?,
    versionsScreenKey: TitledNavKey?,
    crashDir: File,
    eventViewModel: EventViewModel,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var attempt by remember(key.filePath) { mutableIntStateOf(0) }
    var content by remember(key.filePath) {
        mutableStateOf<CrashReportContent>(CrashReportContent.Loading)
    }

    LaunchedEffect(key.filePath, attempt) {
        content = CrashReportContent.Loading
        content = withContext(Dispatchers.IO) {
            runCatching {
                readCrashReport(crashDir, File(key.filePath))
            }.fold(
                onSuccess = { CrashReportContent.Success(it) },
                onFailure = { e ->
                    Logger.warning(TAG, "Failed to read crash report ${key.filePath}", e)
                    CrashReportContent.Failed
                }
            )
        }
    }

    var deleteConfirm by remember { mutableStateOf(false) }

    if (deleteConfirm) {
        SimpleAlertDialog(
            title = stringResource(R.string.crash_reports_delete_title),
            text = { Text(text = key.fileName) },
            confirmText = stringResource(R.string.generic_delete),
            dismissText = stringResource(R.string.generic_cancel),
            onConfirm = {
                deleteConfirm = false
                scope.launch {
                    val deleted = withContext(Dispatchers.IO) {
                        runCatching {
                            val file = verifiedCrashFile(crashDir, key.filePath) ?: return@runCatching false
                            file.delete()
                        }.getOrDefault(false)
                    }
                    if (deleted) {
                        eventViewModel.sendToast(androidText(R.string.crash_reports_deleted))
                        onDeleted()
                    } else {
                        eventViewModel.sendToast(androidText(R.string.crash_reports_delete_failed))
                    }
                }
            },
            onCancel = { deleteConfirm = false }
        )
    }

    val downloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val source = verifiedCrashFile(crashDir, key.filePath)
                        ?: error("Crash report is outside of the crash reports directory")
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("Unable to open target document")
                    true
                }.getOrDefault(false)
            }
            eventViewModel.sendToast(
                androidText(
                    if (saved) R.string.generic_saved
                    else R.string.crash_reports_save_failed
                )
            )
        }
    }

    BaseScreen(
        levels1 = listOf(
            Pair(NestedNavKey.VersionSettings::class.java, mainScreenKey)
        ),
        Triple(key, versionsScreenKey, false)
    ) { isVisible ->
        val ctx = rememberAnimatedContext(isVisible = isVisible)

        VersionChunkBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(all = 12.dp)
                .animated(ctx),
            paddingValues = PaddingValues()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = key.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    IconButton(
                        onClick = {
                            scope.launch {
                                val shareable = withContext(Dispatchers.IO) {
                                    runCatching {
                                        verifiedCrashFile(crashDir, key.filePath)
                                            ?.let { resolveShareFile(context, it) }
                                    }.getOrNull()
                                }
                                if (shareable == null) {
                                    eventViewModel.sendToast(androidText(R.string.crash_reports_share_failed))
                                    return@launch
                                }
                                runCatching {
                                    startShare(context, shareable, key.fileName)
                                }.onFailure { e ->
                                    Logger.warning(TAG, "Failed to share crash report", e)
                                    eventViewModel.sendToast(androidText(R.string.crash_reports_share_failed))
                                }
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share_filled),
                            contentDescription = stringResource(R.string.generic_share)
                        )
                    }

                    IconButton(
                        onClick = { downloadLauncher.launch(key.fileName) }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = stringResource(R.string.generic_download)
                        )
                    }

                    IconButton(
                        onClick = { deleteConfirm = true }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_outlined),
                            contentDescription = stringResource(R.string.generic_delete)
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.fillMaxWidth())

                when (val current = content) {
                    is CrashReportContent.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator()
                        }
                    }
                    is CrashReportContent.Failed -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ScalingLabel(text = stringResource(R.string.crash_reports_read_failed))
                                Spacer(modifier = Modifier.height(8.dp))
                                ScalingLabel(
                                    text = stringResource(R.string.generic_retry),
                                    onClick = { attempt++ }
                                )
                            }
                        }
                    }
                    is CrashReportContent.Success -> {
                        CrashReportText(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            lines = current.lines
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashReportText(
    modifier: Modifier = Modifier,
    lines: List<String>
) {
    val listState = rememberLazyListState()
    val gutterWidth = remember(lines.size) {
        (lines.size.toString().length.coerceAtLeast(3) * 8 + 8).dp
    }
    val monoStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp
    )

    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            itemsIndexed(
                items = lines,
                key = { index, _ -> index }
            ) { index, line ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        modifier = Modifier.width(gutterWidth),
                        text = (index + 1).toString(),
                        style = monoStyle,
                        color = onItemColor().copy(alpha = 0.35f),
                        textAlign = TextAlign.End,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        modifier = Modifier.weight(1f),
                        text = line,
                        style = monoStyle,
                        color = highlightColorFor(line),
                        maxLines = Int.MAX_VALUE
                    )
                }
            }
        }
        FastScrollbar(
            listState = listState,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun highlightColorFor(line: String): Color {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("Description:", ignoreCase = true) ||
                trimmed.startsWith("Time:", ignoreCase = true) -> MaterialTheme.colorScheme.primary
        trimmed.startsWith("Caused by:", ignoreCase = true) ||
                EXCEPTION_LINE_REGEX.matches(trimmed) -> MaterialTheme.colorScheme.error
        else -> Color.Unspecified
    }
}

/**
 * 校验目标文件确实位于崩溃报告目录中，避免越界读取或删除
 */
private fun verifiedCrashFile(dir: File, path: String): File? {
    return runCatching {
        val canonicalDir = dir.canonicalFile
        val file = File(path).canonicalFile
        if (file.parentFile != canonicalDir) null else file
    }.getOrNull()
}

/**
 * 读取崩溃报告内容，最多读取 [MAX_CRASH_REPORT_BYTES]，超出时在结尾追加截断提示
 */
private fun readCrashReport(dir: File, file: File): List<String> {
    val canonicalDir = dir.canonicalFile
    val target = file.canonicalFile
    require(target.parentFile == canonicalDir) { "Crash report is outside of the crash reports directory" }

    val length = target.length()
    val truncated = length > MAX_CRASH_REPORT_BYTES
    val readLength = minOf(length, MAX_CRASH_REPORT_BYTES).toInt()

    val bytes = ByteArray(readLength)
    var offset = 0
    target.inputStream().use { input ->
        while (offset < readLength) {
            val read = input.read(bytes, offset, readLength - offset)
            if (read < 0) break
            offset += read
        }
    }

    var text = if (offset > 0) String(bytes, 0, offset, Charsets.UTF_8) else ""
    if (truncated) {
        //丢弃可能被截断的半行，避免展示不完整的数据
        val lastBreak = text.lastIndexOf('\n')
        if (lastBreak >= 0) {
            text = text.substring(0, lastBreak)
        }
    }
    val lines = text.split('\n').map { it.removeSuffix("\r") }.toMutableList()
    if (truncated) {
        lines.add("... file truncated ...")
    }
    return lines
}

/**
 * 发起系统分享
 */
private fun startShare(context: Context, file: File, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

/**
 * FileProvider 仅覆盖 XML 中声明的路径，游戏目录位于其他存储时先复制到缓存目录再分享
 */
private fun resolveShareFile(context: Context, source: File): File {
    val canonical = runCatching { source.canonicalFile }.getOrElse { source }
    val authority = "${context.packageName}.provider"

    //路径已被 FileProvider 覆盖时直接分享原文件
    val covered = runCatching {
        FileProvider.getUriForFile(context, authority, canonical)
    }.isSuccess
    if (covered) return canonical

    val shareDir = File(context.cacheDir, "share")
    shareDir.mkdirs()

    val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
    shareDir.listFiles()?.forEach { cached ->
        if (cached.lastModified() < cutoff) {
            cached.delete()
        }
    }

    val target = File(shareDir, canonical.name)
    canonical.copyTo(target, overwrite = true)
    return target
}
