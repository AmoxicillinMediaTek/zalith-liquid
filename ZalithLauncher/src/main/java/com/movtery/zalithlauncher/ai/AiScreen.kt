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

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.OwnOutlinedTextField
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidButton
import com.movtery.zalithlauncher.ui.liquidglass.glass
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.utils.copyText
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun AiScreen(
    backStackViewModel: ScreenBackStackViewModel,
    openSettings: () -> Unit,
    openProject: (Platform, String, PlatformClasses, String?) -> Unit,
    openLink: (String) -> Unit
) {
    val viewModel: ChatViewModel = viewModel()
    val context = LocalContext.current

    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val currentChat by viewModel.currentChat.collectAsStateWithLifecycle()
    val streaming by viewModel.isStreaming.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val selectedProviderId by viewModel.selectedProviderId.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val privacyAccepted by viewModel.privacyAccepted.collectAsStateWithLifecycle()
    val configured by AiProviderStore.configured.collectAsStateWithLifecycle()
    val sidebarOpen by viewModel.sidebarOpen.collectAsStateWithLifecycle()
    val focusComposer by viewModel.focusComposer.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ChatIndexEntry>?>(null) }
    var renameTarget by remember { mutableStateOf<ChatIndexEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<ChatIndexEntry?>(null) }
    val focusRequester = remember { FocusRequester() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadProviders()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.onPageClosed() }
    }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            searchResults = null
        } else {
            delay(250)
            searchResults = ChatRepository.search(query)
        }
    }

    LaunchedEffect(focusComposer) {
        if (configured && currentChat != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    BaseScreen(
        screenKey = NormalNavKey.Ai,
        currentKey = backStackViewModel.mainScreen.currentKey
    ) { isVisible ->
        if (!isVisible) return@BaseScreen
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 720.dp
            val sidebarWidth by animateDpAsState(
                if (sidebarOpen) maxWidth * 0.3f else 0.dp
            )

            LaunchedEffect(isWide) { viewModel.onPageOpened(isWide) }
            BackHandler(enabled = !isWide && sidebarOpen) {
                viewModel.closeSidebar()
            }

            val draftVisible = configured && currentChat != null &&
                    currentChat?.id.isNullOrBlank()
            val draftSelected = currentChat != null && currentChat?.id.isNullOrBlank()

            val onNewChat = {
                if (!configured) {
                    Toast.makeText(
                        context,
                        R.string.ai_add_provider_first,
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    viewModel.newChat()
                    if (!isWide) viewModel.closeSidebar()
                }
            }
            val onOpenChat: (String) -> Unit = {
                viewModel.openChat(it)
                if (!isWide) viewModel.closeSidebar()
            }
            val onOpenDraft = {
                viewModel.newChat()
                if (!isWide) viewModel.closeSidebar()
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (sidebarWidth > 0.dp) {
                        ChatSidebar(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(sidebarWidth)
                                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
                            chats = chats,
                            searchResults = searchResults,
                            query = query,
                            onQueryChange = { query = it },
                            currentChatId = currentChat?.id?.takeIf { it.isNotBlank() },
                            configured = configured,
                            draftVisible = draftVisible,
                            draftSelected = draftSelected,
                            onNewChat = onNewChat,
                            onOpenDraft = onOpenDraft,
                            onOpenChat = onOpenChat,
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it }
                        )
                    }
                    ChatPane(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f)
                            .padding(all = 6.dp),
                        chat = currentChat,
                        configured = configured,
                        streaming = streaming,
                        providers = providers,
                        selectedProviderId = selectedProviderId,
                        selectedModel = selectedModel,
                        pendingApproval = pendingApproval,
                        focusRequester = focusRequester,
                        onToggleSidebar = { viewModel.toggleSidebar() },
                        onProviderSelected = { viewModel.selectProvider(it) },
                        onModelSelected = { viewModel.selectModel(it) },
                        onSend = { viewModel.send(it) },
                        onStop = { viewModel.stop() },
                        onRetry = { viewModel.retryLast() },
                        onApprove = { id, allow -> viewModel.approve(id, allow) },
                        onOpenSettings = openSettings,
                        onOpenProject = openProject,
                        onOpenLink = openLink,
                        onCopy = { text -> copyText(null, text, context, showToast = false) }
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    ChatPane(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(all = 6.dp),
                        chat = currentChat,
                        configured = configured,
                        streaming = streaming,
                        providers = providers,
                        selectedProviderId = selectedProviderId,
                        selectedModel = selectedModel,
                        pendingApproval = pendingApproval,
                        focusRequester = focusRequester,
                        onToggleSidebar = { viewModel.toggleSidebar() },
                        onProviderSelected = { viewModel.selectProvider(it) },
                        onModelSelected = { viewModel.selectModel(it) },
                        onSend = { viewModel.send(it) },
                        onStop = { viewModel.stop() },
                        onRetry = { viewModel.retryLast() },
                        onApprove = { id, allow -> viewModel.approve(id, allow) },
                        onOpenSettings = openSettings,
                        onOpenProject = openProject,
                        onOpenLink = openLink,
                        onCopy = { text -> copyText(null, text, context, showToast = false) }
                    )

                    if (sidebarWidth > 0.dp) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.32f))
                                .clickable { viewModel.closeSidebar() }
                        )
                        ChatSidebar(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(sidebarWidth)
                                .padding(all = 6.dp),
                            chats = chats,
                            searchResults = searchResults,
                            query = query,
                            onQueryChange = { query = it },
                            currentChatId = currentChat?.id?.takeIf { it.isNotBlank() },
                            configured = configured,
                            draftVisible = draftVisible,
                            draftSelected = draftSelected,
                            onNewChat = onNewChat,
                            onOpenDraft = onOpenDraft,
                            onOpenChat = onOpenChat,
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it }
                        )
                    }
                }
            }
        }
    }

    if (!privacyAccepted) {
        SimpleAlertDialog(
            title = stringResource(R.string.ai_privacy_title),
            text = stringResource(R.string.ai_privacy_body),
            onConfirm = { viewModel.acceptPrivacy() },
            onDismiss = { viewModel.acceptPrivacy() }
        )
    }

    renameTarget?.let { target ->
        var value by remember(target.id) { mutableStateOf(target.title) }
        SimpleEditDialog(
            title = stringResource(R.string.ai_rename),
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            onDismissRequest = { renameTarget = null },
            onConfirm = {
                viewModel.renameChat(target.id, value)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        SimpleAlertDialog(
            title = stringResource(R.string.ai_delete),
            text = stringResource(R.string.ai_delete_chat_confirm),
            onConfirm = {
                viewModel.deleteChat(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun ChatSidebar(
    modifier: Modifier = Modifier,
    chats: List<ChatIndexEntry>,
    searchResults: List<ChatIndexEntry>?,
    query: String,
    onQueryChange: (String) -> Unit,
    currentChatId: String?,
    configured: Boolean,
    draftVisible: Boolean,
    draftSelected: Boolean,
    onNewChat: () -> Unit,
    onOpenDraft: () -> Unit,
    onOpenChat: (String) -> Unit,
    onRename: (ChatIndexEntry) -> Unit,
    onDelete: (ChatIndexEntry) -> Unit
) {
    Column(
        modifier = modifier
            .glass(
                shape = RoundedCornerShape(24.dp),
                tint = MaterialTheme.colorScheme.surfaceContainerLow,
                blurRadius = 12.dp,
                surfaceAlpha = 0.35f
            )
            .padding(all = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val grouped = groupedChats(chats)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ai_assistant),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                modifier = Modifier.alpha(if (configured) 1f else 0.4f),
                enabled = configured,
                onClick = onNewChat
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.ai_new_chat)
                )
            }
        }

        if (!configured) {
            Text(
                text = stringResource(R.string.ai_add_provider_first),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OwnOutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.ai_search_chats)) },
            singleLine = true
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (searchResults != null) {
                items(searchResults, key = { it.id }) { entry ->
                    ChatRow(
                        entry = entry,
                        selected = entry.id == currentChatId,
                        onClick = { onOpenChat(entry.id) },
                        onRename = { onRename(entry) },
                        onDelete = { onDelete(entry) }
                    )
                }
            } else {
                if (draftVisible) {
                    item(key = "draft_chat") {
                        DraftChatRow(
                            selected = draftSelected,
                            onClick = onOpenDraft
                        )
                    }
                }
                if (chats.isEmpty()) {
                    if (!draftVisible) {
                        item {
                            Text(
                                text = stringResource(R.string.ai_no_chats),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(all = 8.dp)
                            )
                        }
                    }
                } else {
                    grouped.forEach { (label, entries) ->
                        item(key = "header_$label") {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(entries, key = { it.id }) { entry ->
                            ChatRow(
                                entry = entry,
                                selected = entry.id == currentChatId,
                                onClick = { onOpenChat(entry.id) },
                                onRename = { onRename(entry) },
                                onDelete = { onDelete(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftChatRow(
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)
    ) {
        Text(
            text = stringResource(R.string.ai_new_chat),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ChatRow(
    entry: ChatIndexEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.title.ifBlank { stringResource(R.string.ai_new_chat) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(
                    modifier = Modifier.size(28.dp),
                    onClick = { menuExpanded = true }
                ) {
                    Icon(
                        modifier = Modifier.size(16.dp),
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = null
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_rename)) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_delete)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatPane(
    modifier: Modifier = Modifier,
    chat: ChatData?,
    configured: Boolean,
    streaming: Boolean,
    providers: List<AiProvider>,
    selectedProviderId: String?,
    selectedModel: String,
    pendingApproval: PendingApproval?,
    focusRequester: FocusRequester,
    onToggleSidebar: () -> Unit,
    onProviderSelected: (String) -> Unit,
    onModelSelected: (String) -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onApprove: (String, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProject: (Platform, String, PlatformClasses, String?) -> Unit,
    onOpenLink: (String) -> Unit,
    onCopy: (String) -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        ChatHeader(
            title = when {
                chat == null -> stringResource(R.string.ai_assistant)
                chat.id.isBlank() -> stringResource(R.string.ai_new_chat)
                chat.title.isNotBlank() -> chat.title
                else -> stringResource(R.string.ai_new_chat)
            },
            onToggleSidebar = onToggleSidebar
        )

        if (chat == null) {
            if (!configured) {
                NoProviderEmptyState(onOpenSettings = onOpenSettings)
            }
            return@Column
        }

        val messages = chat.messages
        val listState = rememberLazyListState()
        val atBottom by remember(messages) {
            derivedStateOf {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible >= messages.lastIndex
            }
        }
        var autoScroll by remember { mutableStateOf(true) }
        LaunchedEffect(atBottom) { autoScroll = atBottom }
        LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
            if (autoScroll && messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                when (message.role) {
                    "user" -> UserMessage(message)
                    "tool" -> ToolMessage(
                        message = message,
                        pendingApproval = pendingApproval,
                        onApprove = onApprove,
                        onOpenProject = onOpenProject,
                        onOpenLink = onOpenLink
                    )
                    else -> AssistantMessage(
                        message = message,
                        isStreaming = streaming && message.id == messages.lastOrNull()?.id,
                        onRetry = onRetry,
                        onCopy = onCopy
                    )
                }
            }
        }

        pendingApproval?.let { approval ->
            if (messages.none { it.toolStatus == "pending" }) {
                ApprovalCard(approval = approval, onApprove = onApprove)
            }
        }

        if (!configured) {
            Text(
                text = stringResource(R.string.ai_continue_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Composer(
            configured = configured,
            streaming = streaming,
            providers = providers,
            selectedProviderId = selectedProviderId,
            selectedModel = selectedModel,
            focusRequester = focusRequester,
            onProviderSelected = onProviderSelected,
            onModelSelected = onModelSelected,
            onSend = onSend,
            onStop = onStop
        )
    }
}

@Composable
private fun ChatHeader(
    title: String,
    onToggleSidebar: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            modifier = Modifier.size(48.dp),
            onClick = onToggleSidebar
        ) {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_ai_menu),
                contentDescription = stringResource(R.string.ai_toggle_history)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun NoProviderEmptyState(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            modifier = Modifier.size(48.dp),
            painter = painterResource(R.drawable.ic_ai_assistant),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.ai_configured_empty_title),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.ai_configured_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        LiquidButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.ai_open_settings))
        }
    }
}

@Composable
private fun UserMessage(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.85f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(all = 10.dp)
            )
        }
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessage,
    isStreaming: Boolean,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (message.reasoning.isNotBlank()) {
            ReasoningPanel(message = message, isStreaming = isStreaming)
        }

        if (message.content.isNotBlank() && !message.error) {
            AiMarkdownText(text = message.content)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    modifier = Modifier.size(28.dp),
                    onClick = { onCopy(message.content) }
                ) {
                    Icon(
                        modifier = Modifier.size(16.dp),
                        painter = painterResource(R.drawable.ic_content_copy_filled),
                        contentDescription = stringResource(R.string.ai_copy),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (message.error) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            var showDetail by remember(message.id) { mutableStateOf(false) }
            if (!message.errorDetail.isNullOrBlank()) {
                TextButton(onClick = { showDetail = !showDetail }) {
                    Text(stringResource(R.string.ai_error_detail))
                }
                if (showDetail) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = message.errorDetail,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(all = 8.dp)
                        )
                    }
                }
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.ai_retry))
            }
        }
    }
}

@Composable
private fun ReasoningPanel(message: ChatMessage, isStreaming: Boolean) {
    val active = isStreaming && message.content.isBlank()
    var manual by remember(message.id) { mutableStateOf<Boolean?>(null) }
    var seconds by remember(message.id) { mutableIntStateOf(0) }
    val activeState by rememberUpdatedState(active)

    LaunchedEffect(active) {
        while (activeState) {
            delay(1000)
            seconds++
        }
    }

    val expanded = manual ?: active
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clickable { manual = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (active) {
                    stringResource(R.string.ai_thinking) + if (seconds > 0) " ${seconds}s" else ""
                } else {
                    stringResource(R.string.ai_thought_for, seconds)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(
                    if (expanded) R.drawable.ic_arrow_drop_up_rounded
                    else R.drawable.ic_arrow_drop_down_rounded
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Text(
                text = message.reasoning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }
    }
}

@Composable
private fun ToolMessage(
    message: ChatMessage,
    pendingApproval: PendingApproval?,
    onApprove: (String, Boolean) -> Unit,
    onOpenProject: (Platform, String, PlatformClasses, String?) -> Unit,
    onOpenLink: (String) -> Unit
) {
    val status = message.toolStatus ?: "running"
    val showActions = status == "pending" && pendingApproval != null &&
            pendingApproval.toolName == message.toolName
    val searchPayload = remember(message.id, message.toolResult) {
        val name = message.toolName
        if (name != null && name in SEARCH_TOOL_NAMES) {
            parseSearchPayload(message.toolResult.orEmpty())
        } else null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
    ) {
        Column(modifier = Modifier.padding(all = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_build_outlined),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = message.toolName.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                ToolStatusChip(status)
            }

            message.toolSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            message.toolArgs?.takeIf { it.isNotBlank() }?.let { args ->
                Text(
                    text = args.replace(Regex("\\s+"), " ").take(120),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            if (showActions && pendingApproval != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { onApprove(pendingApproval.id, false) }) {
                        Text(stringResource(R.string.ai_deny))
                    }
                    Button(
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = { onApprove(pendingApproval.id, true) }
                    ) {
                        Text(stringResource(R.string.ai_allow))
                    }
                }
            }

            searchPayload?.let { payload ->
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SearchResultsCard(
                    payload = payload,
                    onOpenProject = onOpenProject,
                    onOpenLink = onOpenLink
                )
            }

            message.toolResult?.takeIf { it.isNotBlank() }?.let { result ->
                var expanded by remember(message.id) { mutableStateOf(false) }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (searchPayload != null) R.string.ai_raw_result
                            else R.string.ai_result
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(
                            stringResource(
                                if (expanded) R.string.ai_show_less else R.string.ai_show_more
                            )
                        )
                    }
                }
                val lines = result.lines()
                val shown = if (expanded || lines.size <= 40) lines else lines.take(40)
                Text(
                    text = shown.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun ToolStatusChip(status: String) {
    val (text, color) = when (status) {
        "pending" -> stringResource(R.string.ai_tool_pending) to MaterialTheme.colorScheme.secondary
        "denied" -> stringResource(R.string.ai_tool_denied) to MaterialTheme.colorScheme.error
        "error" -> stringResource(R.string.ai_tool_error) to MaterialTheme.colorScheme.error
        "done" -> stringResource(R.string.ai_tool_done) to MaterialTheme.colorScheme.primary
        else -> stringResource(R.string.ai_tool_running) to MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ApprovalCard(
    approval: PendingApproval,
    onApprove: (String, Boolean) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(all = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = approval.summary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onApprove(approval.id, false) }) {
                Text(stringResource(R.string.ai_deny))
            }
            Button(
                modifier = Modifier.padding(start = 6.dp),
                onClick = { onApprove(approval.id, true) }
            ) {
                Text(stringResource(R.string.ai_allow))
            }
        }
    }
}

@Composable
private fun Composer(
    configured: Boolean,
    streaming: Boolean,
    providers: List<AiProvider>,
    selectedProviderId: String?,
    selectedModel: String,
    focusRequester: FocusRequester,
    onProviderSelected: (String) -> Unit,
    onModelSelected: (String) -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit
) {
    var text by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (configured) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val provider = providers.firstOrNull { it.id == selectedProviderId }
                PickerChip(
                    label = provider?.name ?: stringResource(R.string.ai_no_provider),
                    modifier = Modifier.weight(1f)
                ) {
                    if (providers.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ai_no_provider)) },
                            onClick = {}
                        )
                    } else {
                        providers.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.name.ifBlank { item.baseUrl }) },
                                onClick = { onProviderSelected(item.id) }
                            )
                        }
                    }
                }

                val models = provider?.selectableModels().orEmpty()
                PickerChip(
                    label = selectedModel.ifBlank { stringResource(R.string.ai_no_model) },
                    modifier = Modifier.weight(1f)
                ) {
                    if (models.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ai_no_model)) },
                            onClick = {}
                        )
                    } else {
                        models.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = { onModelSelected(model) }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OwnOutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                enabled = configured,
                placeholder = { Text(stringResource(R.string.ai_composer_hint)) },
                maxLines = 5,
                minLines = 1
            )
            LiquidButton(
                onClick = {
                    if (streaming) {
                        onStop()
                    } else if (text.isNotBlank()) {
                        onSend(text)
                        text = ""
                    }
                },
                enabled = configured && (streaming || text.isNotBlank())
            ) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(
                        if (streaming) R.drawable.ic_ai_stop else R.drawable.ic_ai_send
                    ),
                    contentDescription = stringResource(
                        if (streaming) R.string.ai_stop else R.string.ai_send
                    )
                )
            }
        }
    }
}

@Composable
private fun PickerChip(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            onClick = { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                    contentDescription = null
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            content()
        }
    }
}

@Composable
private val SEARCH_TOOL_NAMES = setOf(
    AiToolRegistry.TOOL_SEARCH_MOD,
    AiToolRegistry.TOOL_SEARCH_SHADER,
    AiToolRegistry.TOOL_SEARCH_PACK
)

private fun groupedChats(
    chats: List<ChatIndexEntry>
): List<Pair<String, List<ChatIndexEntry>>> {
    val zone = ZoneId.systemDefault()
    val todayLabel = stringResource(R.string.ai_today)
    val yesterdayLabel = stringResource(R.string.ai_yesterday)
    val earlierLabel = stringResource(R.string.ai_earlier)
    val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val yesterdayStart = LocalDate.now(zone).minusDays(1).atStartOfDay(zone)
        .toInstant().toEpochMilli()
    val groups = linkedMapOf(
        todayLabel to mutableListOf<ChatIndexEntry>(),
        yesterdayLabel to mutableListOf<ChatIndexEntry>(),
        earlierLabel to mutableListOf<ChatIndexEntry>()
    )
    chats.forEach { chat ->
        when {
            chat.updatedAt >= todayStart -> groups.getValue(todayLabel).add(chat)
            chat.updatedAt >= yesterdayStart -> groups.getValue(yesterdayLabel).add(chat)
            else -> groups.getValue(earlierLabel).add(chat)
        }
    }
    return groups.entries.filter { it.value.isNotEmpty() }.map { it.key to it.value }
}
