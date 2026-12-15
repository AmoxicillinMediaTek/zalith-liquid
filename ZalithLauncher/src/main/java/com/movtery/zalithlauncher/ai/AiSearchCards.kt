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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import java.util.Locale

data class SearchResultItem(
    val provider: String = "",
    val id: String = "",
    val slug: String = "",
    val name: String = "",
    val author: String = "",
    val summary: String = "",
    val downloads: Long = 0L,
    val minecraftVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val updated: String = "",
    val url: String = "",
    val iconUrl: String = ""
)

data class SearchPayload(
    val type: String = "",
    val query: String = "",
    val results: List<SearchResultItem> = emptyList(),
    val errors: List<String> = emptyList()
)

/**
 * 解析 search_mod / search_shader / search_pack 的工具结果。
 * 返回 null 表示这不是一个搜索结果对象。
 */
fun parseSearchPayload(raw: String): SearchPayload? {
    val root = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return null
    if (!root.isJsonObject) return null
    val obj = root.asJsonObject
    val resultsElement = obj.get("results") ?: return null
    if (!resultsElement.isJsonArray) return null
    val results = resultsElement.asJsonArray.mapNotNull { element ->
        if (!element.isJsonObject) return null
        val item = element.asJsonObject
        SearchResultItem(
            provider = item.stringOrNull("provider").orEmpty(),
            id = item.stringOrNull("id").orEmpty(),
            slug = item.stringOrNull("slug").orEmpty(),
            name = item.stringOrNull("name").orEmpty(),
            author = item.stringOrNull("author").orEmpty(),
            summary = item.stringOrNull("summary").orEmpty(),
            downloads = item.get("downloads")?.let {
                if (it.isJsonPrimitive) runCatching { it.asLong }.getOrDefault(0L) else 0L
            } ?: 0L,
            minecraftVersions = item.stringArray("minecraft_versions"),
            loaders = item.stringArray("loaders"),
            categories = item.stringArray("categories"),
            updated = item.stringOrNull("updated").orEmpty(),
            url = item.stringOrNull("url").orEmpty(),
            iconUrl = item.stringOrNull("icon_url").orEmpty()
        )
    }
    val errors = obj.get("errors")?.let { element ->
        if (!element.isJsonArray) emptyList<String>()
        else element.asJsonArray.mapNotNull { error ->
            if (!error.isJsonObject) return@mapNotNull null
            val errorObj = error.asJsonObject
            val provider = errorObj.stringOrNull("provider").orEmpty()
            val message = errorObj.stringOrNull("message")
                ?: errorObj.stringOrNull("error")
                ?: ""
            "$provider: $message".trim()
        }
    }.orEmpty()
    return SearchPayload(
        type = obj.stringOrNull("type").orEmpty(),
        query = obj.stringOrNull("query").orEmpty(),
        results = results,
        errors = errors
    )
}

@Composable
fun SearchResultsCard(
    payload: SearchPayload,
    onOpenProject: (Platform, String, PlatformClasses, String?) -> Unit,
    onOpenLink: (String) -> Unit
) {
    var showAll by remember(payload) { mutableStateOf(false) }
    val shown = if (showAll) payload.results else payload.results.take(5)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        payload.errors.forEach { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (shown.isEmpty()) {
            Text(
                text = stringResource(R.string.ai_search_no_results),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            shown.forEach { result ->
                SearchResultRow(
                    result = result,
                    type = payload.type,
                    onOpenProject = onOpenProject,
                    onOpenLink = onOpenLink
                )
            }
            if (payload.results.size > 5) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(
                        stringResource(
                            if (showAll) R.string.ai_show_less else R.string.ai_show_more
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResultItem,
    type: String,
    onOpenProject: (Platform, String, PlatformClasses, String?) -> Unit,
    onOpenLink: (String) -> Unit
) {
    val platform = when (result.provider.lowercase(Locale.ROOT)) {
        "modrinth" -> Platform.MODRINTH
        "curseforge" -> Platform.CURSEFORGE
        else -> null
    }
    val classes = when (type.lowercase(Locale.ROOT)) {
        "mod" -> PlatformClasses.MOD
        "shader" -> PlatformClasses.SHADERS
        "resourcepack" -> PlatformClasses.RESOURCE_PACK
        "modpack" -> PlatformClasses.MOD_PACK
        else -> null
    }

    fun open() {
        if (platform != null && classes != null && result.id.isNotBlank()) {
            onOpenProject(platform, result.id, classes, result.iconUrl.takeIf { it.isNotBlank() })
        } else if (result.url.isNotBlank()) {
            onOpenLink(result.url)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open() },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.padding(all = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AsyncImage(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp)),
                model = result.iconUrl.takeIf { it.isNotBlank() } ?: R.drawable.ic_unknown_pack,
                contentDescription = null,
                contentScale = ContentScale.Crop
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result.name.ifBlank { result.slug },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    ProviderBadge(result.provider)
                }

                if (result.author.isNotBlank()) {
                    Text(
                        text = result.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (result.summary.isNotBlank()) {
                    Text(
                        text = result.summary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val meta = buildList {
                    add(compactDownloads(result.downloads))
                    if (result.minecraftVersions.isNotEmpty()) {
                        add(result.minecraftVersions.joinToString(", "))
                    }
                }.joinToString("  ·  ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (result.loaders.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        result.loaders.take(4).forEach { loader ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = loader,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { open() }) {
                        Text(stringResource(R.string.ai_search_open))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderBadge(provider: String) {
    val isModrinth = provider.equals("modrinth", ignoreCase = true)
    val label = if (isModrinth) stringResource(R.string.ai_brand_modrinth)
    else stringResource(R.string.ai_brand_curseforge)
    val color = if (isModrinth) Color(0xFF00AF5C) else Color(0xFFF16436)
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

private fun JsonObject.stringArray(key: String): List<String> {
    val element = get(key) ?: return emptyList()
    if (!element.isJsonArray) return emptyList()
    return element.asJsonArray.mapNotNull { item ->
        if (!item.isJsonPrimitive) return@mapNotNull null
        runCatching { item.asString }.getOrNull()
    }
}

private fun compactDownloads(value: Long): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1f", value / 1_000_000.0)
        .removeSuffix(".0") + "M"

    value >= 1_000 -> String.format(Locale.US, "%.1f", value / 1_000.0)
        .removeSuffix(".0") + "K"

    else -> value.toString()
}