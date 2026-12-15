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

/**
 * “AI 是否可用”的唯一判定入口。
 *
 * 只要有一个服务商填了 Base URL，并且至少启用了一个模型，就算已配置。
 * API Key 可以为空，以兼容本地 OpenAI 兼容服务。
 */
object AiConfig {
    fun isConfigured(providers: List<AiProvider>): Boolean =
        providers.any { provider ->
            AiUrl.normalizeBase(provider.baseUrl).isNotBlank() &&
                    provider.selectableModels().isNotEmpty()
        }
}