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

import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * 一次工具调用（用于持久化与请求重放）。
 */
@Serializable
data class StoredToolCall(
    val id: String = "",
    val name: String = "",
    val arguments: String = "{}"
)

/**
 * 一条聊天消息。
 *
 * [role] 取值：`user` / `assistant` / `tool`。
 * 工具消息使用 [toolName]、[toolArgs]、[toolStatus]、[toolResult] 展示为卡片。
 */
@Serializable
data class ChatMessage(
    val id: String = "",
    val role: String = "assistant",
    val content: String = "",
    val reasoning: String = "",
    val createdAt: Long = 0L,
    val model: String? = null,
    val error: Boolean = false,
    val errorDetail: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val toolStatus: String? = null,
    val toolSummary: String? = null,
    val toolResult: String? = null,
    val toolCallId: String? = null,
    val toolCalls: List<StoredToolCall> = emptyList()
)

@Serializable
data class ChatData(
    val id: String = "",
    val title: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val providerId: String = "",
    val model: String = "",
    val messages: List<ChatMessage> = emptyList()
)

@Serializable
data class ChatIndexEntry(
    val id: String = "",
    val title: String = "",
    val updatedAt: Long = 0L,
    val model: String = "",
    val providerId: String = ""
)

/**
 * 聊天的本地存储。一次聊天一个 JSON 文件，另有一个原子写入的索引文件。
 *
 * 使用 kotlinx.serialization 而不是 Gson 反射，避免 R8 混淆/裁剪泛型签名后
 * 把消息反序列化成 LinkedHashMap。
 */
object ChatRepository {
    private val aiDir: File
        get() = File(PathManager.DIR_FILES_PRIVATE, "ai")

    private val chatsDir: File
        get() = File(aiDir, "chats")

    private val indexFile: File
        get() = File(aiDir, "chats.json")

    private fun safeId(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "").ifEmpty { UUID.randomUUID().toString() }

    private fun chatFile(id: String): File = File(chatsDir, "${safeId(id)}.json")

    fun newId(): String = UUID.randomUUID().toString()

    private fun atomicWrite(target: File, text: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(text)
        runCatching {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.onFailure {
            runCatching {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }.onFailure {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
    }

    suspend fun loadIndex(): List<ChatIndexEntry> = withContext(Dispatchers.IO) {
        runCatching {
            if (!indexFile.exists()) return@runCatching emptyList()
            GLOBAL_JSON.decodeFromString<List<ChatIndexEntry>>(indexFile.readText())
        }.getOrDefault(emptyList())
            .filter { it.id.isNotBlank() }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun saveIndex(entries: List<ChatIndexEntry>) = withContext(Dispatchers.IO) {
        runCatching { atomicWrite(indexFile, GLOBAL_JSON.encodeToString(entries)) }
        Unit
    }

    suspend fun loadChat(id: String): ChatData? = withContext(Dispatchers.IO) {
        runCatching {
            val file = chatFile(id)
            if (!file.exists()) return@runCatching null
            GLOBAL_JSON.decodeFromString<ChatData>(file.readText())
        }.getOrNull()
    }

    suspend fun saveChat(chat: ChatData) = withContext(Dispatchers.IO) {
        if (chat.id.isBlank()) return@withContext
        val updated = chat.copy(updatedAt = System.currentTimeMillis())
        runCatching { atomicWrite(chatFile(updated.id), GLOBAL_JSON.encodeToString(updated)) }
        val entries = loadIndex().toMutableList()
        val entry = ChatIndexEntry(
            id = updated.id,
            title = updated.title.ifBlank { "New chat" },
            updatedAt = updated.updatedAt,
            model = updated.model,
            providerId = updated.providerId
        )
        val index = entries.indexOfFirst { it.id == entry.id }
        if (index >= 0) entries[index] = entry else entries.add(entry)
        saveIndex(entries.sortedByDescending { it.updatedAt })
        Unit
    }

    suspend fun deleteChat(id: String) = withContext(Dispatchers.IO) {
        runCatching { chatFile(id).delete() }
        saveIndex(loadIndex().filterNot { it.id == id })
        Unit
    }

    suspend fun renameChat(id: String, title: String) = withContext(Dispatchers.IO) {
        val chat = loadChat(id) ?: return@withContext
        saveChat(chat.copy(title = title.trim()))
        Unit
    }

    /**
     * 在标题和消息正文中搜索，最多返回 50 条。
     */
    suspend fun search(query: String): List<ChatIndexEntry> = withContext(Dispatchers.IO) {
        val keyword = query.trim()
        if (keyword.isEmpty()) return@withContext emptyList()
        val lower = keyword.lowercase()
        loadIndex().mapNotNull { entry ->
            val chat = loadChat(entry.id) ?: return@mapNotNull null
            val inTitle = chat.title.lowercase().contains(lower)
            val inMessages = chat.messages.any { message ->
                message.content.lowercase().contains(lower) ||
                        message.reasoning.lowercase().contains(lower) ||
                        (message.toolResult ?: "").lowercase().contains(lower)
            }
            if (inTitle || inMessages) entry else null
        }.take(50)
    }
}