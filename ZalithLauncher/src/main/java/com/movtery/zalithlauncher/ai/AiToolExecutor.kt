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
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.addons.modloader.fabriclike.fabric.FabricVersions
import com.movtery.zalithlauncher.game.addons.modloader.fabriclike.legacyfabric.LegacyFabricVersions
import com.movtery.zalithlauncher.game.addons.modloader.fabriclike.quilt.QuiltVersions
import com.movtery.zalithlauncher.game.addons.modloader.forgelike.forge.ForgeVersions
import com.movtery.zalithlauncher.game.addons.modloader.forgelike.neoforge.NeoForgeVersions
import com.movtery.zalithlauncher.game.addons.modloader.optifine.OptiFineVersions
import com.movtery.zalithlauncher.game.download.addon.platform.getModrinthVersBySha1
import com.movtery.zalithlauncher.game.download.addon.platform.modrinth.MODRINTH_API
import com.movtery.zalithlauncher.game.download.addon.platform.modrinth.models.ModrinthFile
import com.movtery.zalithlauncher.game.download.addon.platform.modrinth.models.ModrinthVersion
import com.movtery.zalithlauncher.game.download.engine.Fetcher
import com.movtery.zalithlauncher.game.download.game.GameDownloadInfo
import com.movtery.zalithlauncher.game.download.game.GameInstaller
import com.movtery.zalithlauncher.game.launch.LogName
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.game.version.mod.AllModReader
import com.movtery.zalithlauncher.game.version.mod.DISABLED_MOD_SUFFIX
import com.movtery.zalithlauncher.game.version.multiplayer.AllServers
import com.movtery.zalithlauncher.utils.file.calculateFileSha1
import com.movtery.zalithlauncher.utils.network.httpGetJson
import com.movtery.zalithlauncher.utils.network.httpPostJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.util.Locale

/**
 * 工具执行失败，消息会作为工具结果回传给模型。
 */
class AiToolException(message: String) : RuntimeException(message)

/**
 * 写操作的用户确认摘要。
 */
data class PreparedTool(
    val name: String,
    val arguments: String,
    val summary: String,
    val details: String? = null
)

/**
 * 阶段一：已在本机执行并整理好的更新项，供确认与执行复用。
 */
private data class ContentUpdate(
    val file: File,
    val fileName: String,
    val projectId: String,
    val currentVersion: String,
    val latestVersion: String,
    val downloadUrl: String,
    val sha1: String,
    val newFileName: String
)

/**
 * AI 工具的本地执行器。
 *
 * 读操作自动执行；写操作先 [prepare] 生成摘要，用户确认后才执行 [execute]。
 */
object AiToolExecutor {
    private const val MAX_LIMIT = 500
    private const val MAX_LOG_LINES = 1000
    private const val MAX_TOOL_RESULT = 20_000
    private const val MAX_UPDATE_CHECK_FILES = 100

    private val secretPatterns = listOf(
        Regex("(--accessToken\\s+)\\S+", RegexOption.IGNORE_CASE),
        Regex("(\"accessToken\"\\s*:\\s*\")[^\"]+(\")", RegexOption.IGNORE_CASE),
        Regex("(accessToken\\s*[=:]\\s*)\\S+", RegexOption.IGNORE_CASE),
        Regex("(session\\s*[=:]\\s*)\\S+", RegexOption.IGNORE_CASE),
        Regex("(Bearer\\s+)\\S+", RegexOption.IGNORE_CASE),
        Regex("(token\\s*[=:]\\s*)\\S+", RegexOption.IGNORE_CASE),
        Regex("(--uuid\\s+)\\S+", RegexOption.IGNORE_CASE)
    )

    /**
     * 生成写操作摘要。读操作直接返回空摘要。
     * 失败时抛出 [AiToolException]，其消息会作为工具错误返回模型。
     */
    suspend fun prepare(call: AiToolCall): PreparedTool {
        if (!AiToolRegistry.isWrite(call.name)) {
            return PreparedTool(call.name, call.arguments, "")
        }
        val args = parseArgs(call.arguments)
        return when (call.name) {
            AiToolRegistry.TOOL_UPDATE_LOADER -> prepareUpdateLoader(args)
            AiToolRegistry.TOOL_UPDATE_CONTENT -> prepareUpdateContent(args)
            else -> PreparedTool(call.name, call.arguments, "")
        }
    }

    suspend fun execute(
        name: String,
        arguments: String,
        onProgress: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val args = parseArgs(arguments)
        val result = runCatching {
            when (name) {
                AiToolRegistry.TOOL_LIST_INSTANCES -> listInstances()
                AiToolRegistry.TOOL_LIST_CONTENT -> listContent(args)
                AiToolRegistry.TOOL_GET_LOGS -> getLogs(args)
                AiToolRegistry.TOOL_LIST_LOADER_VERSIONS -> listLoaderVersions(args)
                AiToolRegistry.TOOL_CHECK_CONTENT_UPDATES -> checkContentUpdates(args)
                AiToolRegistry.TOOL_SEARCH_MOD -> AiSearchTools.search(AiSearchTools.Kind.MOD, args)
                AiToolRegistry.TOOL_SEARCH_SHADER -> AiSearchTools.search(AiSearchTools.Kind.SHADER, args)
                AiToolRegistry.TOOL_SEARCH_PACK -> AiSearchTools.search(AiSearchTools.Kind.PACK, args)
                AiToolRegistry.TOOL_UPDATE_LOADER -> updateLoader(args, onProgress)
                AiToolRegistry.TOOL_UPDATE_CONTENT -> updateContent(args, onProgress)
                else -> errorJson("unknown_tool: $name")
            }
        }
        val text = result.getOrElse { throwable ->
            errorJson(throwable.message ?: throwable.javaClass.simpleName)
        }
        if (text.length <= MAX_TOOL_RESULT) text else text.take(MAX_TOOL_RESULT)
    }

    private fun parseArgs(raw: String): JsonObject {
        val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull()
        return if (parsed != null && parsed.isJsonObject) parsed.asJsonObject else JsonObject()
    }

    private fun errorJson(message: String): String = JsonObject().apply {
        addProperty("error", message)
    }.toString()

    private fun requireString(args: JsonObject, key: String): String {
        val value = args.stringOrNull(key)?.trim()
        if (value.isNullOrEmpty()) throw AiToolException("missing_argument: $key")
        return value
    }

    private fun requireEnum(args: JsonObject, key: String, allowed: Set<String>): String {
        val value = requireString(args, key).lowercase(Locale.ROOT)
        if (value !in allowed) {
            throw AiToolException("invalid_$key: $value (allowed: ${allowed.joinToString()})")
        }
        return value
    }

    private fun JsonObject.intOr(key: String, fallback: Int): Int =
        intOrNull(key)?.coerceAtLeast(0) ?: fallback

    internal suspend fun resolveVersion(raw: String): Version {
        VersionsManager.refresh("[AI]")
        VersionsManager.waitForRefresh()
        val versions = VersionsManager.versions.value
        val input = raw.trim()
        val exact = versions.firstOrNull {
            it.getVersionName().equals(input, ignoreCase = true)
        } ?: versions.firstOrNull { it.getVersionName() == input }
        if (exact != null) return exact

        val candidates = versions
            .map { it.getVersionName() }
            .sortedBy { distance(it.lowercase(), input.lowercase()) }
            .take(5)
        val hint = if (candidates.isEmpty()) "No instances installed."
        else "Closest matches: ${candidates.joinToString()}"
        throw AiToolException("instance_not_found: $input. $hint")
    }

    private fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost
                )
            }
            previous = current
        }
        return previous[b.length]
    }

    private fun instanceJson(version: Version): JsonObject {
        val info = version.getVersionInfo()
        return JsonObject().apply {
            addProperty("id", version.getVersionName())
            addProperty("name", version.getVersionName())
            addProperty("minecraft_version", info?.minecraftVersion ?: "")
            add("loaders", JsonArray().apply {
                info?.loaderInfos?.forEach { loader ->
                    add(JsonObject().apply {
                        addProperty("name", loader.loader.displayName)
                        addProperty("version", loader.version)
                    })
                }
            })
            addProperty("game_dir", version.getGameDir().absolutePath)
        }
    }

    private suspend fun listInstances(): String {
        VersionsManager.refresh("[AI]")
        VersionsManager.waitForRefresh()
        val array = JsonArray()
        VersionsManager.versions.value
            .filter { it.isValid() }
            .forEach { array.add(instanceJson(it)) }
        return JsonObject().apply {
            addProperty("ok", true)
            add("instances", array)
        }.toString()
    }

    private suspend fun listContent(args: JsonObject): String {
        val version = resolveVersion(requireString(args, "instance"))
        val type = requireEnum(
            args, "type",
            setOf("mods", "resourcepacks", "shaders", "saves", "screenshots", "servers")
        )
        val query = args.stringOrNull("query")?.trim()?.lowercase(Locale.ROOT)
        val limit = args.intOr("limit", 100).coerceIn(1, MAX_LIMIT)
        val gameDir = version.getGameDir()
        val array = JsonArray()

        fun matches(name: String): Boolean =
            query.isNullOrEmpty() || name.lowercase(Locale.ROOT).contains(query)

        when (type) {
            "mods" -> {
                val mods = AllModReader(VersionFolders.MOD.getDir(gameDir)).readAllForRemote()
                mods.asSequence()
                    .filter { matches(it.localMod.file.name) || matches(it.localMod.name) }
                    .take(limit)
                    .forEach { mod ->
                        array.add(JsonObject().apply {
                            addProperty("file", mod.localMod.file.name)
                            addProperty("name", mod.localMod.name)
                            addProperty("id", mod.localMod.id)
                            addProperty("version", mod.localMod.version ?: "")
                            addProperty("loader", mod.localMod.loader.displayName)
                            addProperty("enabled", !mod.localMod.file.name.endsWith(DISABLED_MOD_SUFFIX, true))
                            addProperty("size", mod.localMod.fileSize)
                        })
                    }
            }

            "servers" -> {
                val servers = AllServers()
                servers.loadServers(File(gameDir, "servers.dat"))
                servers.serverList.asSequence()
                    .filter { matches(it.name) || matches(it.originIp) }
                    .take(limit)
                    .forEach { server ->
                        array.add(JsonObject().apply {
                            addProperty("name", server.name)
                            addProperty("ip", server.originIp)
                        })
                    }
            }

            else -> {
                val folder = when (type) {
                    "resourcepacks" -> VersionFolders.RESOURCE_PACK.getDir(gameDir)
                    "shaders" -> VersionFolders.SHADERS.getDir(gameDir)
                    "saves" -> VersionFolders.SAVES.getDir(gameDir)
                    else -> VersionFolders.SCREENSHOTS.getDir(gameDir)
                }
                folder.listFiles()?.asSequence()
                    ?.filter { matches(it.name) }
                    ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                    ?.take(limit)
                    ?.forEach { file ->
                        array.add(JsonObject().apply {
                            addProperty("file", file.name)
                            addProperty("is_dir", file.isDirectory)
                            addProperty("size", if (file.isFile) file.length() else 0L)
                            addProperty("modified", file.lastModified())
                        })
                    }
            }
        }

        return JsonObject().apply {
            addProperty("ok", true)
            addProperty("instance", version.getVersionName())
            addProperty("type", type)
            add("items", array)
        }.toString()
    }

    private suspend fun getLogs(args: JsonObject): String {
        val version = resolveVersion(requireString(args, "instance"))
        val kind = requireEnum(args, "kind", setOf("latest", "crash", "jvm"))
        val maxLines = args.intOr("max_lines", 200).coerceIn(1, MAX_LOG_LINES)
        val gameDir = version.getGameDir()
        val file = when (kind) {
            "crash" -> newestCrashReport(gameDir) ?: version.getLatestLog()
            "jvm" -> File(version.getZalithVersionPath(), LogName.JVM.fileName)
            else -> version.getLatestLog().takeIf { it.exists() }
                ?: File(gameDir, "logs/latest.log")
        }
        if (!file.exists()) {
            return errorJson("log_not_found: ${file.absolutePath}")
        }
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        val selected = lines.takeLast(maxLines)
        return JsonObject().apply {
            addProperty("ok", true)
            addProperty("file", file.absolutePath)
            addProperty("total_lines", lines.size)
            addProperty("truncated", lines.size > selected.size)
            add("lines", JsonArray().apply {
                selected.forEach { add(redact(it)) }
            })
        }.toString()
    }

    private fun newestCrashReport(gameDir: File): File? {
        val folder = File(gameDir, "crash-reports")
        return folder.listFiles()
            ?.filter { it.isFile }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun redact(text: String): String {
        var result = text
        secretPatterns.forEach { regex ->
            result = result.replace(regex) { match ->
                val prefix = match.groupValues[1]
                prefix + if (prefix.endsWith("\"")) "<redacted>\"" else "<redacted>"
            }
        }
        return result
    }

    private suspend fun listLoaderVersions(args: JsonObject): String {
        val version = resolveVersion(requireString(args, "instance"))
        val info = version.getVersionInfo()
            ?: throw AiToolException("missing_version_info: ${version.getVersionName()}")
        val loaderInfo = info.primaryLoader
            ?: throw AiToolException("no_loader_installed: ${version.getVersionName()}")
        val loader = loaderInfo.loader
        val mc = info.minecraftVersion
        val options = fetchLoaderVersions(loader, mc)
            ?: throw AiToolException("unsupported_loader: ${loader.displayName}")
        val array = JsonArray()
        options.take(40).forEach { array.add(it) }
        return JsonObject().apply {
            addProperty("ok", true)
            addProperty("instance", version.getVersionName())
            addProperty("loader", loader.displayName)
            addProperty("current_version", loaderInfo.version)
            add("versions", array)
        }.toString()
    }

    private suspend fun fetchLoaderVersions(loader: ModLoader, mc: String): List<String>? = when (loader) {
        ModLoader.FABRIC ->
            FabricVersions.fetchFabricLoaderList(mc)?.map { it.getAddonVersion() }

        ModLoader.LEGACY_FABRIC ->
            LegacyFabricVersions.fetchFabricLoaderList(mc)?.map { it.getAddonVersion() }

        ModLoader.QUILT ->
            QuiltVersions.fetchQuiltLoaderList(mc)?.map { it.getAddonVersion() }

        ModLoader.FORGE ->
            ForgeVersions.fetchForgeList(mc)?.map { it.getAddonVersion() }

        ModLoader.NEOFORGE ->
            NeoForgeVersions.fetchNeoForgeList(gameVersion = mc)?.map { it.getAddonVersion() }

        ModLoader.OPTIFINE ->
            OptiFineVersions.fetchOptiFineList(gameVersion = mc)?.map { it.getAddonVersion() }

        else -> null
    }

    private suspend fun checkContentUpdates(args: JsonObject): String {
        val version = resolveVersion(requireString(args, "instance"))
        val type = requireEnum(args, "type", setOf("mods", "resourcepacks", "shaders"))
        val updates = collectUpdates(version, type)
        return updatesJson(version, type, updates)
    }

    private fun updatesJson(
        version: Version,
        type: String,
        updates: List<ContentUpdate>
    ): String {
        val array = JsonArray()
        updates.forEach { update ->
            array.add(JsonObject().apply {
                addProperty("file", update.fileName)
                addProperty("project_id", update.projectId)
                addProperty("current_version", update.currentVersion)
                addProperty("latest_version", update.latestVersion)
                addProperty("new_file", update.newFileName)
            })
        }
        return JsonObject().apply {
            addProperty("ok", true)
            addProperty("instance", version.getVersionName())
            addProperty("type", type)
            addProperty("update_count", updates.size)
            add("updates", array)
        }.toString()
    }

    private suspend fun collectUpdates(
        version: Version,
        type: String
    ): List<ContentUpdate> {
        val info = version.getVersionInfo()
            ?: throw AiToolException("missing_version_info: ${version.getVersionName()}")
        val gameDir = version.getGameDir()
        val folder = when (type) {
            "mods" -> VersionFolders.MOD.getDir(gameDir)
            "resourcepacks" -> VersionFolders.RESOURCE_PACK.getDir(gameDir)
            else -> VersionFolders.SHADERS.getDir(gameDir)
        }
        val files = folder.listFiles()?.filter { it.isFile }?.take(MAX_UPDATE_CHECK_FILES)
            ?: return emptyList()
        if (files.isEmpty()) return emptyList()

        val hashToFile = LinkedHashMap<String, File>()
        files.forEach { file ->
            val hash = calculateFileSha1(file).lowercase(Locale.ROOT)
            if (hash.isNotBlank()) hashToFile[hash] = file
        }
        if (hashToFile.isEmpty()) return emptyList()

        val currentMap = normalizeHashMap(
            runCatching { getModrinthVersBySha1(hashToFile.keys.toList()) }.getOrDefault(emptyMap())
        )
        val loaderNames = if (type == "mods") modrinthLoaders(info.primaryLoader?.loader) else emptyList()
        val latestMap = fetchLatestUpdates(
            hashes = hashToFile.keys.toList(),
            mcVersion = info.minecraftVersion,
            loaders = loaderNames
        )

        val result = mutableListOf<ContentUpdate>()
        latestMap.forEach { (hash, latest) ->
            val current = currentMap[hash]
            if (current != null && current.versionNumber == latest.versionNumber) return@forEach
            val primary = primaryFile(latest) ?: return@forEach
            if (primary.hashes.sha1.equals(hash, ignoreCase = true)) return@forEach
            val localFile = hashToFile[hash] ?: return@forEach
            val disabled = localFile.name.endsWith(DISABLED_MOD_SUFFIX, true)
            val newName = primary.fileName + if (disabled) DISABLED_MOD_SUFFIX else ""
            result.add(
                ContentUpdate(
                    file = localFile,
                    fileName = localFile.name,
                    projectId = latest.projectId,
                    currentVersion = current?.versionNumber ?: "unknown",
                    latestVersion = latest.versionNumber,
                    downloadUrl = primary.url,
                    sha1 = primary.hashes.sha1,
                    newFileName = newName
                )
            )
        }
        return result.sortedBy { it.fileName.lowercase(Locale.ROOT) }
    }

    private fun normalizeHashMap(
        map: Map<String, ModrinthVersion>
    ): Map<String, ModrinthVersion> =
        map.entries.associate { it.key.lowercase(Locale.ROOT) to it.value }

    private fun primaryFile(version: ModrinthUpdateVersion): ModrinthFile? =
        version.files.firstOrNull { it.primary } ?: version.files.firstOrNull()

    private fun primaryFile(version: ModrinthVersion): ModrinthFile? {
        val files = version.files
        return files.firstOrNull { it.primary } ?: files.firstOrNull()
    }

    private suspend fun fetchLatestUpdates(
        hashes: List<String>,
        mcVersion: String,
        loaders: List<String>
    ): Map<String, ModrinthUpdateVersion> {
        if (hashes.isEmpty()) return emptyMap()
        val request = ModrinthUpdateRequest(
            hashes = hashes,
            algorithm = "sha1",
            loaders = loaders,
            gameVersions = listOf(mcVersion)
        )
        return runCatching {
            httpPostJson<Map<String, ModrinthUpdateVersion>>(
                url = "$MODRINTH_API/version_files/update",
                body = request
            )
        }.getOrDefault(emptyMap()).let { map ->
            map.entries.associate { it.key.lowercase(Locale.ROOT) to it.value }
        }
    }

    private fun modrinthLoaders(loader: ModLoader?): List<String> = when (loader) {
        ModLoader.FORGE -> listOf("forge")
        ModLoader.NEOFORGE -> listOf("neoforge")
        ModLoader.FABRIC -> listOf("fabric")
        ModLoader.QUILT -> listOf("quilt")
        ModLoader.LEGACY_FABRIC -> listOf("legacy-fabric")
        else -> emptyList()
    }

    private suspend fun prepareUpdateLoader(args: JsonObject): PreparedTool {
        val version = resolveVersion(requireString(args, "instance"))
        val target = requireString(args, "version")
        val info = version.getVersionInfo()
            ?: throw AiToolException("missing_version_info: ${version.getVersionName()}")
        val loaderInfo = info.primaryLoader
            ?: throw AiToolException("no_loader_installed: ${version.getVersionName()}")
        val options = fetchLoaderVersions(loaderInfo.loader, info.minecraftVersion)
            ?: throw AiToolException("unsupported_loader: ${loaderInfo.loader.displayName}")
        if (!options.any { it.equals(target, ignoreCase = true) }) {
            throw AiToolException(
                "loader_version_not_available: $target. " +
                        "Use list_loader_versions and choose an available version."
            )
        }
        return PreparedTool(
            name = AiToolRegistry.TOOL_UPDATE_LOADER,
            arguments = args.toString(),
            summary = "Update ${version.getVersionName()} " +
                    "${loaderInfo.loader.displayName} ${loaderInfo.version} -> $target",
            details = "This modifies the instance's loader files."
        )
    }

    private suspend fun prepareUpdateContent(args: JsonObject): PreparedTool {
        val version = resolveVersion(requireString(args, "instance"))
        val type = requireEnum(args, "type", setOf("mods", "resourcepacks", "shaders"))
        val item = requireString(args, "item")
        if (item.equals("all", ignoreCase = true)) {
            val updates = collectUpdates(version, type)
            if (updates.isEmpty()) {
                throw AiToolException("no_updates_found: ${version.getVersionName()} $type")
            }
            return PreparedTool(
                name = AiToolRegistry.TOOL_UPDATE_CONTENT,
                arguments = args.toString(),
                summary = "Update ${updates.size} $type in ${version.getVersionName()}",
                details = updates.joinToString("\n") {
                    "${it.fileName}: ${it.currentVersion} -> ${it.latestVersion}"
                }
            )
        }
        val updates = collectUpdates(version, type)
        val matched = updates.filter {
            it.fileName.equals(item, ignoreCase = true)
        }.ifEmpty {
            updates.filter { it.fileName.contains(item, ignoreCase = true) }
        }
        if (matched.size != 1) {
            throw AiToolException(
                if (matched.isEmpty()) "no_update_found_for: $item"
                else "ambiguous_item: $item (${matched.joinToString { it.fileName }})"
            )
        }
        val update = matched.first()
        return PreparedTool(
            name = AiToolRegistry.TOOL_UPDATE_CONTENT,
            arguments = args.toString(),
            summary = "Update ${update.fileName} ${update.currentVersion} -> ${update.latestVersion}",
            details = "Instance: ${version.getVersionName()}, type: $type"
        )
    }

    private suspend fun updateLoader(args: JsonObject, onProgress: (String) -> Unit): String {
        val version = resolveVersion(requireString(args, "instance"))
        val targetVersion = requireString(args, "version")
        val info = version.getVersionInfo()
            ?: throw AiToolException("missing_version_info: ${version.getVersionName()}")
        val mc = info.minecraftVersion
        val loaders = info.loaderInfos.associateBy { it.loader }
        val targetLoader = info.primaryLoader
            ?: throw AiToolException("no_loader_installed: ${version.getVersionName()}")

        onProgress("Preparing loader update...")
        val targetOption = findLoaderOption(targetLoader.loader, mc, targetVersion)
            ?: throw AiToolException("loader_version_not_available: $targetVersion")

        var optifine: com.movtery.zalithlauncher.game.addons.modloader.optifine.OptiFineVersion? = null
        var forge: com.movtery.zalithlauncher.game.addons.modloader.forgelike.forge.ForgeVersion? = null
        var neoforge: com.movtery.zalithlauncher.game.addons.modloader.forgelike.neoforge.NeoForgeVersion? = null
        var fabric: com.movtery.zalithlauncher.game.addons.modloader.fabriclike.fabric.FabricVersion? = null
        var legacyFabric: com.movtery.zalithlauncher.game.addons.modloader.fabriclike.legacyfabric.LegacyFabricVersion? = null
        var quilt: com.movtery.zalithlauncher.game.addons.modloader.fabriclike.quilt.QuiltVersion? = null

        for ((loader, loaderInfo) in loaders) {
            val selected = if (loader == targetLoader.loader) {
                targetOption
            } else {
                findLoaderOption(loader, mc, loaderInfo.version)
                    ?: throw AiToolException(
                        "installed_loader_version_not_found: " +
                                "${loader.displayName} ${loaderInfo.version}"
                    )
            }
            when (loader) {
                ModLoader.OPTIFINE -> optifine = selected as? com.movtery.zalithlauncher.game.addons.modloader.optifine.OptiFineVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                ModLoader.FORGE -> forge = selected as? com.movtery.zalithlauncher.game.addons.modloader.forgelike.forge.ForgeVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                ModLoader.NEOFORGE -> neoforge = selected as? com.movtery.zalithlauncher.game.addons.modloader.forgelike.neoforge.NeoForgeVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                ModLoader.FABRIC -> fabric = selected as? com.movtery.zalithlauncher.game.addons.modloader.fabriclike.fabric.FabricVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                ModLoader.LEGACY_FABRIC -> legacyFabric = selected as? com.movtery.zalithlauncher.game.addons.modloader.fabriclike.legacyfabric.LegacyFabricVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                ModLoader.QUILT -> quilt = selected as? com.movtery.zalithlauncher.game.addons.modloader.fabriclike.quilt.QuiltVersion
                    ?: throw AiToolException("unsupported_loader: ${loader.displayName}")

                else -> throw AiToolException("unsupported_loader: ${loader.displayName}")
            }
        }

        val downloadInfo = GameDownloadInfo(
            gameVersion = mc,
            customVersionName = version.getVersionName(),
            optifine = optifine,
            forge = forge,
            neoforge = neoforge,
            fabric = fabric,
            legacyFabric = legacyFabric,
            quilt = quilt
        )

        onProgress("Installing ${targetLoader.loader.displayName} $targetVersion...")
        val deferred = CompletableDeferred<Result<Unit>>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val installer = GameInstaller(
            context = GlobalContext,
            info = downloadInfo,
            scope = scope,
            targetGameFolder = File(version.getGameHome())
        )
        installer.modifyVersion(
            onModified = { deferred.complete(Result.success(Unit)) },
            onError = { deferred.complete(Result.failure(it)) }
        )

        val completed = withTimeoutOrNull(180_000L) { deferred.await() }
        return if (completed == null) {
            JsonObject().apply {
                addProperty("ok", true)
                addProperty("status", "running_in_background")
                addProperty("message", "The loader update is still running.")
            }.toString()
        } else {
            completed.fold(
                onSuccess = {
                    VersionsManager.refresh("[AI] update_loader")
                    JsonObject().apply {
                        addProperty("ok", true)
                        addProperty("status", "updated")
                        addProperty("loader", targetLoader.loader.displayName)
                        addProperty("version", targetVersion)
                    }.toString()
                },
                onFailure = { errorJson(it.message ?: "install_failed") }
            )
        }
    }

    private suspend fun findLoaderOption(
        loader: ModLoader,
        mc: String,
        version: String
    ): com.movtery.zalithlauncher.game.addons.modloader.AddonVersion? = when (loader) {
        ModLoader.FABRIC -> FabricVersions.fetchFabricLoaderList(mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        ModLoader.LEGACY_FABRIC -> LegacyFabricVersions.fetchFabricLoaderList(mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        ModLoader.QUILT -> QuiltVersions.fetchQuiltLoaderList(mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        ModLoader.FORGE -> ForgeVersions.fetchForgeList(mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        ModLoader.NEOFORGE -> NeoForgeVersions.fetchNeoForgeList(gameVersion = mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        ModLoader.OPTIFINE -> OptiFineVersions.fetchOptiFineList(gameVersion = mc)
            ?.firstOrNull { it.getAddonVersion().equals(version, ignoreCase = true) }

        else -> null
    }

    private suspend fun updateContent(args: JsonObject, onProgress: (String) -> Unit): String {
        val version = resolveVersion(requireString(args, "instance"))
        val type = requireEnum(args, "type", setOf("mods", "resourcepacks", "shaders"))
        val item = requireString(args, "item")
        val requestedVersion = args.stringOrNull("version")?.trim()
        val results = JsonArray()
        var success = 0
        var failed = 0

        val targets: List<ContentUpdate> = if (item.equals("all", ignoreCase = true)) {
            collectUpdates(version, type)
        } else {
            val updates = collectUpdates(version, type)
            val matched = updates.filter { it.fileName.equals(item, ignoreCase = true) }
                .ifEmpty { updates.filter { it.fileName.contains(item, ignoreCase = true) } }
            if (matched.size != 1) {
                throw AiToolException(
                    if (matched.isEmpty()) "no_update_found_for: $item"
                    else "ambiguous_item: $item"
                )
            }
            listOf(matched.first())
        }

        if (targets.isEmpty()) {
            return JsonObject().apply {
                addProperty("ok", true)
                addProperty("updated", 0)
                addProperty("message", "No updates found.")
            }.toString()
        }

        for (target in targets) {
            onProgress("Updating ${target.fileName}...")
            val entry = runCatching {
                if (requestedVersion.isNullOrEmpty() || requestedVersion.equals("latest", true)) {
                    downloadContentFile(target)
                    "updated"
                } else {
                    downloadSpecificVersion(version, target, requestedVersion)
                }
            }
            entry.onSuccess {
                success++
                results.add(JsonObject().apply {
                    addProperty("file", target.fileName)
                    addProperty("ok", true)
                    addProperty("version", if (requestedVersion.isNullOrEmpty()) target.latestVersion else requestedVersion)
                })
            }.onFailure { throwable ->
                failed++
                results.add(JsonObject().apply {
                    addProperty("file", target.fileName)
                    addProperty("ok", false)
                    addProperty("error", throwable.message ?: "download_failed")
                })
            }
        }

        return JsonObject().apply {
            addProperty("ok", failed == 0)
            addProperty("updated", success)
            addProperty("failed", failed)
            add("results", results)
        }.toString()
    }

    private suspend fun downloadContentFile(update: ContentUpdate) {
        val parent = update.file.parentFile ?: throw AiToolException("invalid_path")
        val temp = File(parent, ".${update.newFileName}.ai-tmp")
        if (temp.exists()) temp.delete()
        Fetcher.downloadFile(
            urls = listOf(update.downloadUrl),
            targetFile = temp,
            sha1 = update.sha1.ifBlank { null }
        )
        val actual = calculateFileSha1(temp)
        if (update.sha1.isNotBlank() && !actual.equals(update.sha1, ignoreCase = true)) {
            temp.delete()
            throw AiToolException("sha1_mismatch: ${update.fileName}")
        }
        val target = File(parent, update.newFileName)
        if (target.exists() && target.absolutePath != update.file.absolutePath) {
            target.delete()
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        if (update.file.absolutePath != target.absolutePath) {
            update.file.delete()
        }
    }

    private suspend fun downloadSpecificVersion(
        version: Version,
        update: ContentUpdate,
        requestedVersion: String
    ): String {
        val info = version.getVersionInfo()
            ?: throw AiToolException("missing_version_info")
        val versions = httpGetJson<List<ModrinthVersion>>(
            url = "$MODRINTH_API/project/${update.projectId}/version"
        )
        val selected = versions.firstOrNull {
            it.versionNumber.equals(requestedVersion, ignoreCase = true) ||
                    it.name.equals(requestedVersion, ignoreCase = true)
        } ?: throw AiToolException("version_not_found: $requestedVersion")
        val file = primaryFile(selected) ?: throw AiToolException("no_download_file")
        val parent = update.file.parentFile ?: throw AiToolException("invalid_path")
        val disabled = update.file.name.endsWith(DISABLED_MOD_SUFFIX, true)
        val newName = file.fileName + if (disabled) DISABLED_MOD_SUFFIX else ""
        val temp = File(parent, ".$newName.ai-tmp")
        if (temp.exists()) temp.delete()
        Fetcher.downloadFile(
            urls = listOf(file.url),
            targetFile = temp,
            sha1 = file.hashes.sha1.ifBlank { null }
        )
        val actual = calculateFileSha1(temp)
        if (file.hashes.sha1.isNotBlank() && !actual.equals(file.hashes.sha1, ignoreCase = true)) {
            temp.delete()
            throw AiToolException("sha1_mismatch: ${file.fileName}")
        }
        val target = File(parent, newName)
        if (target.exists() && target.absolutePath != update.file.absolutePath) {
            target.delete()
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        if (update.file.absolutePath != target.absolutePath) {
            update.file.delete()
        }
        return selected.versionNumber
    }
}

@Serializable
private data class ModrinthUpdateRequest(
    val hashes: List<String>,
    val algorithm: String,
    val loaders: List<String>,
    @SerialName("game_versions") val gameVersions: List<String>
)

@Serializable
private data class ModrinthUpdateVersion(
    @SerialName("version_number") val versionNumber: String = "",
    @SerialName("project_id") val projectId: String = "",
    val files: List<ModrinthFile> = emptyList(),
    @SerialName("game_versions") val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList()
)
