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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.ContentCheckBox
import com.movtery.zalithlauncher.ui.components.ImePanContainer
import com.movtery.zalithlauncher.ui.components.OwnOutlinedTextField
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.theme.cardColor
import kotlinx.coroutines.launch

/**
 * 设置 > 启动器 的“AI 服务商”分区。
 */
@Composable
fun AiProviderSettingsSection(modifier: Modifier = Modifier) {
    var providers by remember { mutableStateOf(AiProviderStore.load()) }
    var editing by remember { mutableStateOf<AiProvider?>(null) }

    fun refresh() {
        providers = AiProviderStore.load()
    }

    SettingsCardColumn(modifier = modifier.fillMaxWidth()) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            title = stringResource(R.string.settings_ai_providers),
            summary = stringResource(R.string.settings_ai_providers_summary),
            onClick = { editing = AiProvider() }
        )

        providers.forEachIndexed { index, provider ->
            val position = if (index == providers.lastIndex) {
                CardPosition.Bottom
            } else {
                CardPosition.Middle
            }
            SettingsCard(
                modifier = Modifier.fillMaxWidth(),
                position = position,
                title = provider.name.ifBlank { provider.baseUrl },
                summary = "${provider.baseUrl}  ·  " +
                        stringResource(
                            R.string.settings_ai_selected_count,
                            provider.selectableModels().size
                        ),
                onClick = { editing = provider }
            )
        }

        providers.filter { AiUrl.isInsecure(it.baseUrl) }.forEach { provider ->
            Text(
                text = stringResource(R.string.settings_ai_insecure_warning),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }

    val editor = editing
    if (editor != null) {
        ProviderEditorDialog(
            provider = editor,
            onDismiss = { editing = null },
            onSaved = {
                refresh()
                editing = null
            },
            onRemoved = {
                refresh()
                editing = null
            }
        )
    }
}

@Composable
private fun ProviderEditorDialog(
    provider: AiProvider,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onRemoved: () -> Unit
) {
    val isNew = provider.id.isBlank()
    var nameInput by remember(provider.id) { mutableStateOf(provider.name) }
    var baseUrlInput by remember(provider.id) { mutableStateOf(provider.baseUrl) }
    var keyInput by remember(provider.id) { mutableStateOf("") }
    var models by remember(provider.id) { mutableStateOf(provider.models) }
    var selected by remember(provider.id) {
        mutableStateOf(provider.enabledModels.toSet())
    }
    var query by remember(provider.id) { mutableStateOf("") }
    var loading by remember(provider.id) { mutableStateOf(false) }
    var error by remember(provider.id) { mutableStateOf<String?>(null) }
    var confirmRemove by remember(provider.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val normalized = AiUrl.normalizeBase(baseUrlInput)
    val insecure = AiUrl.isInsecure(baseUrlInput)

    AppDialog(onDismissRequest = onDismiss) {
        ImePanContainer(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(all = 8.dp)
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = rememberDialogMaxHeight()),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(influencedByBackground = false)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(all = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isNew) R.string.settings_ai_add_provider
                            else R.string.settings_ai_edit_provider
                        ),
                        style = MaterialTheme.typography.titleLarge
                    )

                    OwnOutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_ai_provider_name)) },
                        placeholder = { Text(stringResource(R.string.settings_ai_name_hint)) },
                        singleLine = true
                    )

                    OwnOutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_ai_base_url)) },
                        placeholder = { Text(stringResource(R.string.settings_ai_base_url_hint)) },
                        singleLine = true
                    )

                    if (insecure) {
                        Text(
                            text = stringResource(R.string.settings_ai_insecure_warning),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    OwnOutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_ai_api_key)) },
                        placeholder = {
                            Text(
                                if (provider.hasKey) stringResource(R.string.settings_ai_key_encrypted)
                                else ""
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val candidate = provider.copy(
                                    baseUrl = normalized,
                                    encryptedKey = if (keyInput.isNotBlank()) {
                                        AiCrypto.encrypt(keyInput)
                                    } else {
                                        provider.encryptedKey
                                    }
                                )
                                if (candidate.baseUrl.isBlank()) {
                                    error = "Base URL is required."
                                    return@FilledTonalButton
                                }
                                scope.launch {
                                    loading = true
                                    error = null
                                    try {
                                        val loaded = AiClient.loadModels(candidate)
                                        if (loaded.isEmpty()) {
                                            error = "No models returned."
                                        } else {
                                            models = loaded
                                            selected = loaded.toSet()
                                        }
                                    } catch (e: Exception) {
                                        error = e.message ?: e.javaClass.simpleName
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = !loading && normalized.isNotBlank()
                        ) {
                            Text(stringResource(R.string.settings_ai_load_models))
                        }
                        Text(
                            text = stringResource(R.string.settings_ai_selected_count, selected.size),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (loading) {
                        Text(
                            text = stringResource(R.string.settings_ai_load_models) + "…",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    error?.let { message ->
                        Text(
                            text = stringResource(R.string.settings_ai_load_failed, message),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    HorizontalDivider()

                    Text(
                        text = stringResource(R.string.settings_ai_models),
                        style = MaterialTheme.typography.titleSmall
                    )

                    if (models.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_ai_no_models),
                            style = MaterialTheme.typography.labelMedium
                        )
                    } else {
                        OwnOutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.settings_ai_search_models)) },
                            singleLine = true
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = { selected = models.toSet() }) {
                                Text(stringResource(R.string.settings_ai_select_all))
                            }
                            TextButton(onClick = { selected = emptySet() }) {
                                Text(stringResource(R.string.settings_ai_clear_selection))
                            }
                        }
                        val filtered = models.filter {
                            query.isBlank() || it.contains(query, ignoreCase = true)
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filtered.forEach { model ->
                                ContentCheckBox(
                                    checked = model in selected,
                                    onCheckedChange = { checked ->
                                        selected = if (checked) selected + model else selected - model
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(model, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (filtered.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_ai_no_models),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isNew) {
                            TextButton(
                                onClick = { confirmRemove = true },
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text(stringResource(R.string.settings_ai_remove_provider))
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.settings_ai_cancel))
                        }
                        Button(
                            modifier = Modifier.padding(start = 8.dp),
                            onClick = {
                                if (normalized.isBlank()) {
                                    error = "Base URL is required."
                                    return@Button
                                }
                                val allModels = if (models.isNotEmpty()) models else provider.models
                                val saved = provider.copy(
                                    name = nameInput.trim().ifBlank {
                                        normalized
                                            .removePrefix("https://")
                                            .removePrefix("http://")
                                            .substringBefore("/")
                                    },
                                    baseUrl = normalized,
                                    encryptedKey = if (keyInput.isNotBlank()) {
                                        AiCrypto.encrypt(keyInput)
                                    } else {
                                        provider.encryptedKey
                                    },
                                    models = allModels,
                                    enabledModels = allModels.filter { it in selected }
                                )
                                AiProviderStore.update(saved)
                                onSaved()
                            }
                        ) {
                            Text(stringResource(R.string.settings_ai_save))
                        }
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        com.movtery.zalithlauncher.ui.components.SimpleAlertDialog(
            title = stringResource(R.string.settings_ai_remove_provider),
            text = stringResource(R.string.settings_ai_remove_provider_confirm, provider.name),
            onConfirm = {
                confirmRemove = false
                AiProviderStore.remove(provider.id)
                onRemoved()
            },
            onDismiss = { confirmRemove = false }
        )
    }
}
