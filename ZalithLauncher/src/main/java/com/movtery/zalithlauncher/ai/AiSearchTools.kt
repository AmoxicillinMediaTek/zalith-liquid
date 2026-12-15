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
import com.google.gson.JsonObject
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSearchFilter
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSortField
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.CurseForgeSearchResult
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.models.CurseForgeData
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.models.CurseForgeModLoader
import com.movtery.zalithlauncher.game.download.addon.platform.modrinth.ModrinthSearchResult
import com.movtery.zalithlauncher.game.download.addon.platform.modrinth.models.ModrinthModLoaderCategory
import com.movtery.zalithlauncher.game.download.addon.platform.mirroredCurseForgeSource
import com.movtery.zalithlauncher.game.download.addon.platform.mirroredModrinthSource
import com.movtery.zalithlauncher.game.download.addon.platform.mirroredPlatformSearcher
import com.movtery.zalithlauncher.game.version.installed.Version
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * search_mod / search_shader / search_pack 的本地实现。
 *
 * 直接复用下载页使用的 Modrinth / CurseForge 搜索客户端、镜像源、User-Agent
 * 和 CurseForge API Key 注入逻辑。
 */
object AiSearchTools {
    private const val MAX_QUERY_LENGTH = 100
    private const val MAX_RESULT_CHARS = 8000
    private const val SEARCH_TIMEOUT_MS = 15_000L

    enum class Kind(val wire: String) {
        MOD("mod"),
        SHADER("shader"),
        PACK("resourcepack")
    }

    suspend fun search(kind: Kind, args: JsonObject): String {
        val provider = (args.stringOrNull("provider") ?: "all")
            .trim().lowercase(Locale.ROOT)
        if (provider !in setOf("modrinth", "curseforge", "all")) {
            throw AiToolException("invalid_provider: $provider")
        }

        val query = (args.stringOrNull("query") ?: "").trim()
        if (query.length > MAX_QUERY_LENGTH) {
            throw AiToolException("query_too_long: max $MAX_QUERY_LENGTH characters")
        }

        val rawInstance = args.stringOrNull("instance")?.trim()?.takeIf { it.isNotEmpty() }
        if (rawInstance != null && rawInstance.length > MAX_QUERY_LENGTH) {
            throw AiToolException("instance_too_long: max $MAX_QUERY_LENGTH characters")
        }
        val explicitMc = args.stringOrNull("minecraft_version")
            ?.trim()?.takeIf { it.isNotEmpty() }
        if (explicitMc != null && explicitMc.length > MAX_QUERY_LENGTH) {
            throw AiToolException("minecraft_version_too_long")
        }
        val explicitLoader = args.stringOrNull("loader")
            ?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        if (explicitLoader != null && explicitLoader !in setOf("fabric", "forge", "neoforge", "quilt")) {
            throw AiToolException("invalid_loader: $explicitLoader")
        }

        val rawSort = args.stringOrNull("sort")?.trim()?.lowercase(Locale.ROOT)
        if (rawSort != null && rawSort.isNotEmpty() &&
            rawSort !in setOf("relevance", "downloads", "updated", "newest")
        ) {
            throw AiToolException("invalid_sort: $rawSort")
        }
        val sort = parseSort(rawSort)
        val limit = (args.intOrNull("limit") ?: 10).coerceIn(1, 20)
        val page = (args.intOrNull("page") ?: 1).coerceAtLeast(1)

        val classes = when (kind) {
            Kind.MOD -> PlatformClasses.MOD
            Kind.SHADER -> PlatformClasses.SHADERS
            Kind.PACK -> {
                when ((args.stringOrNull("pack_type") ?: "resourcepack").lowercase(Locale.ROOT)) {
                    "modpack" -> PlatformClasses.MOD_PACK
                    "resourcepack" -> PlatformClasses.RESOURCE_PACK
                    else -> throw AiToolException("invalid_pack_type")
                }
            }
        }
        val typeWire = when (classes) {
            PlatformClasses.MOD -> "mod"
            PlatformClasses.SHADERS -> "shader"
            PlatformClasses.RESOURCE_PACK -> "resourcepack"
            PlatformClasses.MOD_PACK -> "modpack"
            else -> kind.wire
        }

        val instance: Version? = rawInstance?.let { AiToolExecutor.resolveVersion(it) }
        val mcVersion = explicitMc
            ?: instance?.getVersionInfo()?.minecraftVersion
            ?: ""
        val loader = when (classes) {
            PlatformClasses.MOD, PlatformClasses.MOD_PACK ->
                explicitLoader ?: instance?.getVersionInfo()?.primaryLoader?.loader?.let(::loaderWire)

            else -> null
        }

        val modrinthLimit: Int
        val curseForgeLimit: Int
        if (provider == "all") {
            modrinthLimit = if (limit >= 2) (limit / 2).coerceAtLeast(1) else limit
            curseForgeLimit = (limit - modrinthLimit).coerceAtLeast(0)
        } else {
            modrinthLimit = if (provider == "modrinth") limit else 0
            curseForgeLimit = if (provider == "curseforge") limit else 0
        }

        var modrinth: ProviderSearch? = null
        var curseForge: ProviderSearch? = null

        coroutineScope {
            val modrinthDeferred = if (modrinthLimit > 0) {
                async {
                    runSearch("modrinth") {
                        searchModrinth(
                            classes = classes,
                            query = query,
                            mcVersion = mcVersion,
                            loader = loader,
                            sort = sort,
                            limit = modrinthLimit,
                            page = page
                        )
                    }
                }
            } else null
            val curseForgeDeferred = if (curseForgeLimit > 0) {
                async {
                    runSearch("curseforge") {
                        searchCurseForge(
                            classes = classes,
                            query = query,
                            mcVersion = mcVersion,
                            loader = loader,
                            sort = sort,
                            limit = curseForgeLimit,
                            page = page
                        )
                    }
                }
            } else null
            modrinth = modrinthDeferred?.await()
            curseForge = curseForgeDeferred?.await()
        }

        val errors = JsonArray()
        modrinth?.error?.let { errors.add(it) }
        curseForge?.error?.let { errors.add(it) }

        val results = JsonArray()
        val merged = if (provider == "all") {
            interleave(modrinth?.items.orEmpty(), curseForge?.items.orEmpty())
        } else {
            (modrinth ?: curseForge)?.items.orEmpty()
        }
        merged.forEach { results.add(it) }

        val totalHits = (modrinth?.total ?: 0) + (curseForge?.total ?: 0)
        val json = JsonObject().apply {
            addProperty("provider", provider)
            addProperty("type", typeWire)
            addProperty("query", query)
            addProperty("page", page)
            addProperty("total_hits", totalHits)
            add("applied_filters", JsonObject().apply {
                addProperty("minecraft_version", mcVersion)
                addProperty("loader", loader ?: "")
            })
            add("results", results)
            if (errors.size() > 0) add("errors", errors)
        }

        var text = json.toString()
        while (text.length > MAX_RESULT_CHARS && results.size() > 1) {
            results.remove(results.size() - 1)
            text = json.toString()
        }
        return text
    }

    private suspend fun runSearch(
        provider: String,
        block: suspend () -> ProviderSearch
    ): ProviderSearch {
        return try {
            withTimeoutOrNull(SEARCH_TIMEOUT_MS) { block() }
                ?: ProviderSearch(
                    provider = provider,
                    items = emptyList(),
                    total = 0,
                    error = errorEntry(provider, "timeout", "Search timed out.")
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderSearch(
                provider = provider,
                items = emptyList(),
                total = 0,
                error = errorEntry(
                    provider,
                    "search_failed",
                    e.message ?: "Search failed."
                )
            )
        }
    }

    private fun errorEntry(provider: String, code: String, message: String): JsonObject =
        JsonObject().apply {
            addProperty("provider", provider)
            addProperty("error", code)
            addProperty("message", message.take(160))
        }

    private suspend fun searchModrinth(
        classes: PlatformClasses,
        query: String,
        mcVersion: String,
        loader: String?,
        sort: PlatformSortField,
        limit: Int,
        page: Int
    ): ProviderSearch {
        val filter = PlatformSearchFilter(
            searchName = query,
            gameVersion = mcVersion,
            sortField = sort,
            categories = emptyList(),
            modloader = modrinthLoader(loader),
            index = (page - 1) * limit,
            limit = limit
        )
        val result = mirroredPlatformSearcher(
            searchers = mirroredModrinthSource(),
            printLog = false
        ) { searcher ->
            searcher.searchAddons(
                query = query,
                searchFilter = filter,
                platformClasses = classes
            )
        } as? ModrinthSearchResult
            ?: throw IllegalStateException("Unexpected Modrinth result type")

        val items = result.hits.map { project ->
            JsonObject().apply {
                addProperty("provider", "modrinth")
                addProperty("id", project.projectId)
                addProperty("slug", project.slug.orEmpty())
                addProperty("name", project.title.orEmpty())
                addProperty("author", project.author)
                addProperty("summary", project.description.orEmpty().take(160))
                addProperty("downloads", project.downloads)
                add("minecraft_versions", JsonArray().apply {
                    project.versions.distinct().take(5).forEach { add(it) }
                })
                add("loaders", JsonArray().apply {
                    project.platformModLoaders().orEmpty()
                        .map { it.getDisplayName() }
                        .distinct().take(5).forEach { add(it) }
                })
                add("categories", JsonArray().apply {
                    project.displayCategories.orEmpty().distinct().take(4).forEach { add(it) }
                })
                addProperty("updated", project.dateModified.take(10))
                addProperty("url", modrinthUrl(project, classes))
                addProperty("icon_url", project.iconUrl.orEmpty())
            }
        }
        return ProviderSearch("modrinth", items, result.totalHits)
    }

    private suspend fun searchCurseForge(
        classes: PlatformClasses,
        query: String,
        mcVersion: String,
        loader: String?,
        sort: PlatformSortField,
        limit: Int,
        page: Int
    ): ProviderSearch {
        if (BuildKeys.CURSEFORGE_API.isBlank()) {
            return ProviderSearch(
                provider = "curseforge",
                items = emptyList(),
                total = 0,
                error = errorEntry(
                    "curseforge",
                    "curseforge_unavailable",
                    "No CurseForge API key in this build"
                )
            )
        }

        val filter = PlatformSearchFilter(
            searchName = query,
            gameVersion = mcVersion,
            sortField = sort,
            categories = emptyList(),
            modloader = curseForgeLoader(loader),
            index = (page - 1) * limit,
            limit = limit
        )
        val result = mirroredPlatformSearcher(
            searchers = mirroredCurseForgeSource(),
            printLog = false
        ) { searcher ->
            searcher.searchAddons(
                query = query,
                searchFilter = filter,
                platformClasses = classes
            )
        }
        val pageData = result.getAddonPage(classes)
        val total = (result as? CurseForgeSearchResult)?.totalHits
            ?: (pageData.totalPage * limit)
        val items = pageData.data.mapNotNull { (data, _) ->
            data as? CurseForgeData
        }.map { project ->
            val curseForgePath = when (classes) {
                PlatformClasses.MOD -> "mc-mods"
                PlatformClasses.MOD_PACK -> "modpacks"
                PlatformClasses.RESOURCE_PACK -> "texture-packs"
                PlatformClasses.SHADERS -> "shaders"
                else -> "mc-mods"
            }
            JsonObject().apply {
                addProperty("provider", "curseforge")
                addProperty("id", project.id.toString())
                addProperty("slug", project.slug)
                addProperty("name", project.name)
                addProperty("author", project.authors.firstOrNull()?.name.orEmpty())
                addProperty("summary", project.summary.take(160))
                addProperty("downloads", project.downloadCount)
                add("minecraft_versions", JsonArray().apply {
                    project.latestFilesIndexes.map { it.gameVersion }
                        .distinct().take(5).forEach { add(it) }
                })
                add("loaders", JsonArray().apply {
                    project.latestFilesIndexes.mapNotNull { it.modLoader?.getDisplayName() }
                        .distinct().take(5).forEach { add(it) }
                })
                add("categories", JsonArray().apply {
                    project.categories.map { it.name }.distinct().take(4).forEach { add(it) }
                })
                addProperty("updated", project.dateModified.take(10))
                addProperty(
                    "url",
                    project.links.websiteUrl?.takeIf { it.isNotBlank() }
                        ?: "https://www.curseforge.com/minecraft/$curseForgePath/${project.slug}"
                )
                addProperty("icon_url", project.logo?.thumbnailUrl.orEmpty())
            }
        }
        return ProviderSearch("curseforge", items, total)
    }

    private fun interleave(a: List<JsonObject>, b: List<JsonObject>): List<JsonObject> {
        val merged = mutableListOf<JsonObject>()
        val max = maxOf(a.size, b.size)
        for (index in 0 until max) {
            a.getOrNull(index)?.let { merged.add(it) }
            b.getOrNull(index)?.let { merged.add(it) }
        }
        return merged
    }

    private fun parseSort(raw: String?): PlatformSortField = when (raw?.lowercase(Locale.ROOT)) {
        "downloads" -> PlatformSortField.DOWNLOADS
        "updated" -> PlatformSortField.UPDATED
        "newest" -> PlatformSortField.NEWEST
        else -> PlatformSortField.RELEVANCE
    }

    private fun loaderWire(loader: ModLoader): String? = when (loader) {
        ModLoader.FABRIC -> "fabric"
        ModLoader.FORGE -> "forge"
        ModLoader.NEOFORGE -> "neoforge"
        ModLoader.QUILT -> "quilt"
        else -> null
    }

    private fun modrinthLoader(loader: String?): ModrinthModLoaderCategory? = when (loader) {
        "fabric" -> ModrinthModLoaderCategory.FABRIC
        "forge" -> ModrinthModLoaderCategory.FORGE
        "neoforge" -> ModrinthModLoaderCategory.NEOFORGE
        "quilt" -> ModrinthModLoaderCategory.QUILT
        else -> null
    }

    private fun curseForgeLoader(loader: String?): CurseForgeModLoader? = when (loader) {
        "forge" -> CurseForgeModLoader.FORGE
        "fabric" -> CurseForgeModLoader.FABRIC
        "neoforge" -> CurseForgeModLoader.NEOFORGE
        "quilt" -> CurseForgeModLoader.QUILT
        else -> null
    }

    private fun modrinthUrl(
        project: ModrinthSearchResult.ModrinthProject,
        classes: PlatformClasses
    ): String {
        val slug = project.slug.orEmpty()
        val type = project.projectType.takeIf {
            it in setOf("mod", "shader", "resourcepack", "modpack")
        } ?: when (classes) {
            PlatformClasses.SHADERS -> "shader"
            PlatformClasses.RESOURCE_PACK -> "resourcepack"
            PlatformClasses.MOD_PACK -> "modpack"
            else -> "mod"
        }
        return "https://modrinth.com/$type/$slug"
    }

    private data class ProviderSearch(
        val provider: String,
        val items: List<JsonObject>,
        val total: Int,
        val error: JsonObject? = null
    )
}