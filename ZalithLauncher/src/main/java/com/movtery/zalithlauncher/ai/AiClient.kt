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

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AiToolCall(
    val id: String,
    val name: String,
    val arguments: String
)

data class AiStreamUpdate(
    val content: String,
    val reasoning: String
)

data class AiStreamResult(
    val content: String,
    val reasoning: String,
    val toolCalls: List<AiToolCall>,
    val finishReason: String?
)

/**
 * 服务端返回非 2xx。保留原始响应正文用于错误详情（界面中折叠展示）。
 */
class AiHttpException(
    val code: Int,
    val rawBody: String
) : RuntimeException("HTTP $code")

/**
 * 网络层异常（连接失败、超时、SSE 解析失败等）。
 */
class AiNetworkException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

/**
 * OpenAI 兼容接口客户端。
 *
 * - 模型列表：GET `{base}/models`
 * - 聊天：POST `{base}/chat/completions`，`stream=true`
 * - 手动解析 SSE，支持 `reasoning_content` / `reasoning` / `<think>` 标签
 */
object AiClient {
    private const val TAG = "AiClient"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        createOkHttpClientBuilder { builder ->
            builder.connectTimeout(15, TimeUnit.SECONDS)
            builder.readTimeout(60, TimeUnit.SECONDS)
            builder.writeTimeout(30, TimeUnit.SECONDS)
            // 流式响应不使用整体 callTimeout，依靠 60 秒空闲读超时
            builder.callTimeout(0, TimeUnit.MILLISECONDS)
        }.build()
    }

    private fun requestBuilder(url: String, apiKey: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .apply {
                if (apiKey.isNotBlank()) {
                    header("Authorization", "Bearer $apiKey")
                }
            }

    suspend fun loadModels(provider: AiProvider): List<String> = withContext(Dispatchers.IO) {
        val url = AiUrl.join(provider.baseUrl, "models")
        val request = requestBuilder(url, provider.apiKey()).get().build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    throw AiHttpException(response.code, body)
                }
                parseModels(body)
            }
        } catch (e: AiHttpException) {
            throw e
        } catch (e: Exception) {
            throw AiNetworkException(e.message ?: "network_error", e)
        }
    }

    private fun parseModels(body: String): List<String> {
        val root = runCatching { JsonParser.parseString(body) }.getOrNull()
            ?: throw AiNetworkException("invalid_json")
        val array = when {
            root.isJsonObject && root.asJsonObject.has("data") &&
                    root.asJsonObject.get("data").isJsonArray ->
                root.asJsonObject.getAsJsonArray("data")

            root.isJsonArray -> root.asJsonArray
            else -> JsonArray()
        }
        val result = LinkedHashSet<String>()
        array.forEach { element ->
            if (element.isJsonObject) {
                element.asJsonObject.stringOrNull("id")?.takeIf { it.isNotBlank() }
                    ?.let { result.add(it) }
            } else if (element.isJsonPrimitive) {
                runCatching { element.asString }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?.let { result.add(it) }
            }
        }
        return result.sorted()
    }

    /**
     * 发起一次流式聊天。调用方通过 [onUpdate] 接收已经按 `<think>` 标签拆分好的内容。
     */
    suspend fun streamChat(
        provider: AiProvider,
        model: String,
        messages: JsonArray,
        tools: JsonArray?,
        onUpdate: (AiStreamUpdate) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val url = AiUrl.join(provider.baseUrl, "chat/completions")
        val requestBody = buildRequestBody(model, messages, tools)
        val request = requestBuilder(url, provider.apiKey())
            .header("Accept", "text/event-stream")
            .post(requestBody.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = client.newCall(request)
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val raw = runCatching { response.body.string() }.getOrDefault("")
                    throw AiHttpException(response.code, raw)
                }
                parseSse(response.body.byteStream().bufferedReader(), onUpdate)
            }
        } catch (e: AiHttpException) {
            throw e
        } catch (e: AiNetworkException) {
            throw e
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            throw AiNetworkException(e.message ?: "network_error", e)
        } finally {
            handle?.dispose()
        }
    }

    private fun buildRequestBody(
        model: String,
        messages: JsonArray,
        tools: JsonArray?
    ): JsonObject = JsonObject().apply {
        addProperty("model", model)
        add("messages", messages)
        addProperty("stream", true)
        if (tools != null && tools.size() > 0) {
            add("tools", tools)
            addProperty("tool_choice", "auto")
        }
    }

    private class ToolCallBuilder {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private fun parseSse(
        reader: java.io.BufferedReader,
        onUpdate: (AiStreamUpdate) -> Unit
    ): AiStreamResult {
        val rawContent = StringBuilder()
        val explicitReasoning = StringBuilder()
        val toolCalls = LinkedHashMap<Int, ToolCallBuilder>()
        var finishReason: String? = null
        var eventCount = 0

        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) continue
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty()) continue
            if (payload == "[DONE]") break

            val json = runCatching { JsonParser.parseString(payload) }.getOrNull()
            if (json == null || !json.isJsonObject) continue
            eventCount++

            val root = json.asJsonObject
            val choices = root.getAsJsonArray("choices") ?: continue
            if (choices.size() == 0) continue
            val choice = choices.get(0)
            if (!choice.isJsonObject) continue
            val choiceObject = choice.asJsonObject

            finishReason = choiceObject.stringOrNull("finish_reason") ?: finishReason

            val delta = choiceObject.getAsJsonObject("delta") ?: continue
            delta.stringOrNull("content")?.let { rawContent.append(it) }
            val reasoningChunk = delta.stringOrNull("reasoning_content")
                ?: delta.stringOrNull("reasoning")
            if (!reasoningChunk.isNullOrEmpty()) {
                explicitReasoning.append(reasoningChunk)
            }

            delta.getAsJsonArray("tool_calls")?.forEachIndexed { position, element ->
                if (!element.isJsonObject) return@forEachIndexed
                val item = element.asJsonObject
                val index = item.intOrNull("index") ?: position
                val builder = toolCalls.getOrPut(index) { ToolCallBuilder() }
                item.stringOrNull("id")?.takeIf { it.isNotBlank() }?.let { builder.id = it }
                val function = item.getAsJsonObject("function")
                if (function != null) {
                    function.stringOrNull("name")?.takeIf { it.isNotBlank() }
                        ?.let { builder.name = it }
                    function.stringOrNull("arguments")?.let { builder.arguments.append(it) }
                }
            }

            val parsed = splitThinkTags(rawContent.toString())
            onUpdate(
                AiStreamUpdate(
                    content = parsed.first,
                    reasoning = (explicitReasoning.toString() + parsed.second).trim()
                )
            )
        }

        if (eventCount == 0) {
            throw AiNetworkException("empty_stream")
        }

        val parsed = splitThinkTags(rawContent.toString())
        val calls = toolCalls.toSortedMap().map { (_, builder) ->
            AiToolCall(
                id = builder.id.ifBlank { "call_${UUID.randomUUID()}" },
                name = builder.name,
                arguments = builder.arguments.toString().ifBlank { "{}" }
            )
        }.filter { it.name.isNotBlank() }

        return AiStreamResult(
            content = parsed.first,
            reasoning = (explicitReasoning.toString() + parsed.second).trim(),
            toolCalls = calls,
            finishReason = finishReason
        )
    }

    /**
     * 把内联 `<think>...</think>` 拆成“可见内容 + 思考内容”。
     * 未闭合的 `<think>` 之后全部视为思考内容。
     */
    private fun splitThinkTags(raw: String): Pair<String, String> {
        if (!raw.contains("<think", ignoreCase = true)) return raw to ""
        val closed = Regex(
            "<think(?:ing)?\\s*>([\\s\\S]*?)</think(?:ing)?\\s*>",
            RegexOption.IGNORE_CASE
        )
        val content = StringBuilder()
        val reasoning = StringBuilder()
        var last = 0
        closed.findAll(raw).forEach { match ->
            if (match.range.first > last) {
                content.append(raw, last, match.range.first)
            }
            reasoning.append(match.groupValues[1]).append('\n')
            last = match.range.last + 1
        }
        val rest = raw.substring(last)
        val open = Regex("<think(?:ing)?\\s*>", RegexOption.IGNORE_CASE).find(rest)
        if (open != null) {
            if (open.range.first > 0) content.append(rest, 0, open.range.first)
            reasoning.append(rest.substring(open.range.last + 1))
        } else {
            content.append(rest)
        }
        return content.toString().trimEnd() to reasoning.toString().trim()
    }
}

internal fun JsonObject.stringOrNull(key: String): String? {
    val element = get(key) ?: return null
    if (element.isJsonNull) return null
    return runCatching { element.asString }.getOrNull()
}

internal fun JsonObject.intOrNull(key: String): Int? {
    val element = get(key) ?: return null
    if (element.isJsonNull) return null
    return runCatching { element.asInt }.getOrNull()
}

internal fun JsonElement?.asJsonObjectSafe(): JsonObject? =
    if (this != null && this.isJsonObject) this.asJsonObject else null
