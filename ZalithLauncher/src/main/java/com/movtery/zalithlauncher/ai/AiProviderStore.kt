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
import com.movtery.zalithlauncher.setting.LauncherSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.util.UUID

/**
 * 单个 AI 服务商配置。
 *
 * 注意：[encryptedKey] 只保存 Keystore 加密后的密文，绝不能写入日志。
 */
@Serializable
data class AiProvider(
    val id: String = "",
    val name: String = "",
    val baseUrl: String = "",
    val encryptedKey: String = "",
    val models: List<String> = emptyList(),
    val enabledModels: List<String> = emptyList()
) {
    val hasKey: Boolean get() = encryptedKey.isNotEmpty()

    fun apiKey(): String = AiCrypto.decrypt(encryptedKey)

    /** 下拉框中可选的模型。 */
    fun selectableModels(): List<String> {
        val all = models.distinct()
        val enabled = enabledModels.toSet()
        return all.filter { it in enabled }
    }
}

/**
 * AI 服务商设置的持久化。底层复用 LauncherSettings 的字符串设置。
 */
object AiProviderStore {
    private val _configured = MutableStateFlow(false)

    /** 是否至少有一个可用服务商与模型，供 AI 页面实时响应。 */
    val configured: StateFlow<Boolean> = _configured.asStateFlow()

    @Synchronized
    fun load(): List<AiProvider> {
        val raw = runCatching { LauncherSettings.aiProvidersJson.getValue() }.getOrDefault("[]")
        val providers = runCatching {
            GLOBAL_JSON.decodeFromString<List<AiProvider>>(raw)
        }.getOrDefault(emptyList()).map { provider ->
            provider.copy(baseUrl = AiUrl.normalizeBase(provider.baseUrl))
        }
        _configured.value = AiConfig.isConfigured(providers)
        return providers
    }

    /** 从设置中重新读取并同步 [configured]。 */
    fun refresh(): List<AiProvider> = load()

    @Synchronized
    fun save(providers: List<AiProvider>) {
        val sanitized = providers.map {
            it.copy(baseUrl = AiUrl.normalizeBase(it.baseUrl))
        }
        runCatching {
            LauncherSettings.aiProvidersJson.save(GLOBAL_JSON.encodeToString(sanitized))
        }
        _configured.value = AiConfig.isConfigured(sanitized)
    }

    @Synchronized
    fun add(provider: AiProvider): AiProvider {
        val created = provider.copy(id = provider.id.ifBlank { UUID.randomUUID().toString() })
        save(load() + created)
        return created
    }

    @Synchronized
    fun update(provider: AiProvider) {
        val list = load().toMutableList()
        val index = list.indexOfFirst { it.id == provider.id }
        if (index >= 0) list[index] = provider else list.add(provider)
        save(list)
    }

    @Synchronized
    fun remove(id: String) {
        save(load().filterNot { it.id == id })
    }

    fun find(providers: List<AiProvider>, id: String?): AiProvider? =
        providers.firstOrNull { it.id == id } ?: providers.firstOrNull()

    fun privacyAccepted(): Boolean =
        runCatching { LauncherSettings.aiPrivacyAccepted.getValue() }.getOrDefault(false)

    fun acceptPrivacy() {
        runCatching { LauncherSettings.aiPrivacyAccepted.save(true) }
    }
}