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

/**
 * 提供给模型的工具定义。
 */
object AiToolRegistry {
    const val TOOL_LIST_INSTANCES = "list_instances"
    const val TOOL_LIST_CONTENT = "list_content"
    const val TOOL_GET_LOGS = "get_logs"
    const val TOOL_LIST_LOADER_VERSIONS = "list_loader_versions"
    const val TOOL_CHECK_CONTENT_UPDATES = "check_content_updates"
    const val TOOL_SEARCH_MOD = "search_mod"
    const val TOOL_SEARCH_SHADER = "search_shader"
    const val TOOL_SEARCH_PACK = "search_pack"
    const val TOOL_UPDATE_LOADER = "update_loader"
    const val TOOL_UPDATE_CONTENT = "update_content"

    /** 会修改磁盘内容的工具，必须经过用户确认。 */
    val writeTools = setOf(TOOL_UPDATE_LOADER, TOOL_UPDATE_CONTENT)

    private val knownTools = setOf(
        TOOL_LIST_INSTANCES,
        TOOL_LIST_CONTENT,
        TOOL_GET_LOGS,
        TOOL_LIST_LOADER_VERSIONS,
        TOOL_CHECK_CONTENT_UPDATES,
        TOOL_SEARCH_MOD,
        TOOL_SEARCH_SHADER,
        TOOL_SEARCH_PACK,
        TOOL_UPDATE_LOADER,
        TOOL_UPDATE_CONTENT
    )

    fun isKnown(name: String): Boolean = name in knownTools

    fun names(): List<String> = knownTools.toList()

    fun isWrite(name: String): Boolean = name in writeTools

    fun argsSummary(arguments: String): String {
        val compact = arguments.replace(Regex("\\s+"), " ")
        return if (compact.length <= 120) compact else compact.take(117) + "..."
    }

    private val definitions: JsonArray by lazy {
        JsonArray().apply {
            add(tool(
                TOOL_LIST_INSTANCES,
                "List the Minecraft instances installed in this launcher. Returns id, display name, Minecraft version and loader versions."
            ))
            add(tool(
                TOOL_LIST_CONTENT,
                "List local content of an instance, such as mods, resource packs, shaders, saves, screenshots or servers.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                    add("type", enumProperty(listOf("mods", "resourcepacks", "shaders", "saves", "screenshots", "servers")))
                    add("query", stringProperty("Optional case-insensitive filter."))
                    add("limit", integerProperty("Maximum returned entries, default 100, max 500."))
                },
                required = listOf("instance", "type")
            ))
            add(tool(
                TOOL_GET_LOGS,
                "Read recent log lines of an instance. kind=latest reads the game log, kind=crash reads the newest crash report, kind=jvm reads the launcher JVM log.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                    add("kind", enumProperty(listOf("latest", "crash", "jvm")))
                    add("max_lines", integerProperty("Maximum lines to return, default 200, max 1000."))
                },
                required = listOf("instance")
            ))
            add(tool(
                TOOL_LIST_LOADER_VERSIONS,
                "List the loader versions available for the instance's Minecraft version. Use update_loader afterwards.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                },
                required = listOf("instance")
            ))
            add(tool(
                TOOL_CHECK_CONTENT_UPDATES,
                "Check available updates for mods, resource packs or shaders using Modrinth fingerprints. Downloads are not started.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                    add("type", enumProperty(listOf("mods", "resourcepacks", "shaders")))
                },
                required = listOf("instance", "type")
            ))
            add(tool(
                TOOL_SEARCH_MOD,
                "Search Minecraft mods on Modrinth and/or CurseForge. Results include project ids and can be opened in the launcher to install. Pass instance when the user named a specific instance so results match its Minecraft version and loader.",
                properties = searchProperties(includeLoader = true),
                required = listOf("query")
            ))
            add(tool(
                TOOL_SEARCH_SHADER,
                "Search Minecraft shader packs on Modrinth and/or CurseForge. Results can be opened in the launcher to install. Shaders ignore loader filters.",
                properties = searchProperties(includeLoader = false),
                required = listOf("query")
            ))
            add(tool(
                TOOL_SEARCH_PACK,
                "Search Minecraft resource packs or modpacks on Modrinth and/or CurseForge. Results can be opened in the launcher to install. loader applies to modpacks only.",
                properties = searchProperties(includeLoader = true, includePackType = true),
                required = listOf("query")
            ))
            add(tool(
                TOOL_UPDATE_LOADER,
                "Update one loader of an instance to another version. This modifies files and requires user approval.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                    add("version", stringProperty("Target loader version, from list_loader_versions."))
                },
                required = listOf("instance", "version")
            ))
            add(tool(
                TOOL_UPDATE_CONTENT,
                "Update a mod, resource pack or shader to the latest or a specified version. Use item=all to update everything. This modifies files and requires user approval.",
                properties = JsonObject().apply {
                    add("instance", stringProperty("Instance id or exact display name."))
                    add("type", enumProperty(listOf("mods", "resourcepacks", "shaders")))
                    add("item", stringProperty("File name, project name, or 'all'."))
                    add("version", stringProperty("Optional target version number. Omit for latest."))
                },
                required = listOf("instance", "type", "item")
            ))
        }
    }

    fun all(): JsonArray = definitions.deepCopy()

    private fun tool(
        name: String,
        description: String,
        properties: JsonObject = JsonObject(),
        required: List<String> = emptyList()
    ): JsonObject = JsonObject().apply {
        addProperty("type", "function")
        add("function", JsonObject().apply {
            addProperty("name", name)
            addProperty("description", description)
            add("parameters", JsonObject().apply {
                addProperty("type", "object")
                add("properties", properties)
                add("required", JsonArray().apply { required.forEach { add(it) } })
                addProperty("additionalProperties", false)
            })
        })
    }

    private fun searchProperties(
        includeLoader: Boolean,
        includePackType: Boolean = false
    ): JsonObject = JsonObject().apply {
        add("provider", enumProperty(listOf("modrinth", "curseforge", "all")))
        add("query", stringProperty("Search text. Empty string browses popular items. Max 100 characters."))
        add("instance", stringProperty("Optional instance id or exact display name; adds its Minecraft version and loader."))
        add("minecraft_version", stringProperty("Optional Minecraft version override, e.g. 1.20.1."))
        if (includeLoader) {
            add("loader", enumProperty(listOf("fabric", "forge", "neoforge", "quilt")))
        }
        add("sort", enumProperty(listOf("relevance", "downloads", "updated", "newest")))
        add("limit", integerProperty("Results per page, default 10, max 20."))
        add("page", integerProperty("Page number, default 1."))
        if (includePackType) {
            add("pack_type", enumProperty(listOf("resourcepack", "modpack")))
        }
    }

    private fun stringProperty(description: String): JsonObject = JsonObject().apply {
        addProperty("type", "string")
        addProperty("description", description)
    }

    private fun integerProperty(description: String): JsonObject = JsonObject().apply {
        addProperty("type", "integer")
        addProperty("description", description)
    }

    private fun enumProperty(values: List<String>): JsonObject = JsonObject().apply {
        addProperty("type", "string")
        addProperty("description", "One of: ${values.joinToString()}")
        add("enum", JsonArray().apply { values.forEach { add(it) } })
    }
}
