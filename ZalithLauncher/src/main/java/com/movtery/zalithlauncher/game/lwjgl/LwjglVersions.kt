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

package com.movtery.zalithlauncher.game.lwjgl

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.movtery.zalithlauncher.components.Components
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.device.Architecture
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.CompressorStreamFactory
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.zip.ZipInputStream

private const val TAG = "LwjglVersions"
private const val IMPORT_DIR = "lwjgl3_versions"
private const val BUFFER_SIZE = 64 * 1024

/**
 * 一个可用的 LWJGL 构建。
 *
 * @param id 稳定标识：内置构建为组件目录名（如 "3.3.3"），导入构建为 "imported:<目录名>"
 * @param displayName 展示名
 * @param source 来源标签（Bundled / Imported）
 * @param jarDir 提供 classpath jar 的目录
 * @param nativesDir 提供 arm64 native 的目录；缺失时为 null
 * @param isBundled 是否为随应用打包的构建
 */
data class LwjglVersion(
    val id: String,
    val displayName: String,
    val source: String,
    val jarDir: File,
    val nativesDir: File?,
    val isBundled: Boolean
) {
    val jarCount: Int
        get() = jarDir.listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.size ?: 0
}

/**
 * 解析后的启动使用项。
 */
data class ResolvedLwjgl(
    val jarDir: File,
    val nativesDir: File?,
    val isBundled: Boolean,
    val displayName: String
)

/**
 * LWJGL 构建发现、导入与解析。
 *
 * 内置构建直接来自 [Components] 中的 lwjgl/… 条目（首次运行时解包到
 * [PathManager.DIR_COMPONENTS]/lwjgl/<版本>）；导入构建位于
 * [PathManager.DIR_COMPONENTS]/lwjgl3_versions/<目录>。
 * 本类不缓存结果，调用方按需读取（构建目录很小）。
 */
object LwjglVersions {
    /** 自动匹配当前游戏所需版本（默认值） */
    const val ID_AUTOMATIC = "automatic"

    private const val IMPORTED_PREFIX = "imported:"

    fun importsRoot(): File = File(PathManager.DIR_COMPONENTS, IMPORT_DIR)

    private fun abi(): String =
        Architecture.archAsStringAndroid(Architecture.getDeviceArchitecture())

    fun bundledVersions(): List<LwjglVersion> =
        Components.entries
            .filter { it.component.startsWith("lwjgl/") }
            .map { component ->
                val versionDir = component.component.substringAfter("lwjgl/")
                val dir = File(PathManager.DIR_COMPONENTS, component.component)
                LwjglVersion(
                    id = versionDir,
                    displayName = component.displayName,
                    source = "Bundled",
                    jarDir = dir,
                    nativesDir = File(dir, "natives/${abi()}"),
                    isBundled = true
                )
            }

    fun importedVersions(): List<LwjglVersion> {
        val root = importsRoot()
        if (!root.isDirectory) return emptyList()
        return root.listFiles { f -> f.isDirectory }?.mapNotNull { dir ->
            val jarDir = findJarDir(dir) ?: return@mapNotNull null
            val nativesDir = findNativesDir(dir)
            LwjglVersion(
                id = "$IMPORTED_PREFIX${dir.name}",
                displayName = readDisplayName(jarDir, dir.name),
                source = "Imported",
                jarDir = jarDir,
                nativesDir = nativesDir,
                isBundled = false
            )
        }?.sortedBy { it.displayName.lowercase() } ?: emptyList()
    }

    fun allVersions(): List<LwjglVersion> = bundledVersions() + importedVersions()

    fun findById(id: String): LwjglVersion? = allVersions().firstOrNull { it.id == id }

    /**
     * 解析实际使用的构建；无效或缺失时回退到内置默认。
     */
    fun resolve(selectedId: String?, detectedVersionDir: String): ResolvedLwjgl {
        val bundled = bundledVersions()
        val fallback = bundled.firstOrNull { it.id == detectedVersionDir } ?: bundled.firstOrNull()

        if (selectedId.isNullOrBlank() || selectedId == ID_AUTOMATIC) {
            return fallback?.toResolved()
                ?: ResolvedLwjgl(
                    jarDir = File(PathManager.DIR_COMPONENTS, "lwjgl/$detectedVersionDir"),
                    nativesDir = File(
                        PathManager.DIR_COMPONENTS,
                        "lwjgl/$detectedVersionDir/natives/${abi()}"
                    ),
                    isBundled = true,
                    displayName = detectedVersionDir
                )
        }

        val selected = findById(selectedId)
        if (selected != null && selected.jarDir.isDirectory && selected.jarCount > 0 && selected.nativesDir != null) {
            return selected.toResolved()
        }

        Logger.warning(TAG, "LWJGL build '$selectedId' missing or invalid, falling back to bundled default")
        return fallback?.toResolved()
            ?: ResolvedLwjgl(
                jarDir = File(PathManager.DIR_COMPONENTS, "lwjgl/$detectedVersionDir"),
                nativesDir = File(
                    PathManager.DIR_COMPONENTS,
                    "lwjgl/$detectedVersionDir/natives/${abi()}"
                ),
                isBundled = true,
                displayName = detectedVersionDir
            )
    }

    private fun LwjglVersion.toResolved(): ResolvedLwjgl =
        ResolvedLwjgl(
            jarDir = jarDir,
            nativesDir = nativesDir,
            isBundled = isBundled,
            displayName = displayName
        )

    /**
     * 删除一个已导入的构建。
     */
    fun delete(id: String): Boolean {
        if (!id.startsWith(IMPORTED_PREFIX)) return false
        val name = id.removePrefix(IMPORTED_PREFIX)
        if (name.isEmpty() || name.contains('/') || name.contains('\\')) return false
        val dir = File(importsRoot(), name)
        if (!dir.isDirectory) return false
        return runCatching { dir.deleteRecursively() }.getOrDefault(false)
    }

    /**
     * 从 SAF 选择的压缩包导入构建。支持 .zip / .tar.xz / .tar。
     *
     * @return 成功时返回新构建；失败时抛 [IllegalArgumentException]（附带可展示原因）
     */
    suspend fun importArchive(context: Context, uri: Uri, displayNameHint: String): LwjglVersion =
        withContext(Dispatchers.IO) {
            val hint = displayNameHint.ifBlank { "lwjgl-build" }
            val lower = hint.lowercase()
            val isZip = lower.endsWith(".zip")
            val isTar = lower.endsWith(".tar.xz") || lower.endsWith(".txz") ||
                    lower.endsWith(".tar.gz") || lower.endsWith(".tgz")
            require(isZip || isTar) { "Unsupported archive type: $hint" }

            val baseName = sanitizeName(hint.substringBeforeLast('.'))
            val root = importsRoot()
            root.mkdirs()

            val targetDir = uniqueDir(root, baseName)
            val tempArchive = File.createTempFile("lwjgl_import", if (isZip) ".zip" else ".tar.xz", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempArchive.outputStream().use { output -> copy(input, output) }
                } ?: throw IllegalArgumentException("Cannot open selected file")

                targetDir.mkdirs()
                extractArchive(tempArchive, targetDir)

                val jarDir = findJarDir(targetDir)
                    ?: throw IllegalArgumentException("No LWJGL jars found in the archive")
                val nativesDir = findNativesDir(targetDir)
                validate(jarDir, nativesDir)?.let { reason ->
                    throw IllegalArgumentException(reason)
                }

                val name = readDisplayName(jarDir, targetDir.name)
                Logger.info(TAG, "Imported LWJGL build '${targetDir.name}' ($name)")
                LwjglVersion(
                    id = "$IMPORTED_PREFIX${targetDir.name}",
                    displayName = name,
                    source = "Imported",
                    jarDir = jarDir,
                    nativesDir = nativesDir,
                    isBundled = false
                )
            } catch (e: Throwable) {
                runCatching { targetDir.deleteRecursively() }
                throw e
            } finally {
                tempArchive.delete()
            }
        }

    private fun validate(jarDir: File, nativesDir: File?): String? {
        val jars = jarDir.listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.toList().orEmpty()
        if (jars.isEmpty()) return "No jars found in the selected build"
        val hasCore = jars.any { it.name == "lwjgl.jar" || it.name.contains("merged-modules") }
        if (!hasCore) return "Missing lwjgl.jar (or merged modules jar)"
        if (jars.size < 3) return "Incomplete build: too few LWJGL jars"
        if (nativesDir == null) return "Missing arm64-v8a natives (.so)"
        return null
    }

    private fun findJarDir(root: File): File? {
        if (File(root, "lwjgl.jar").isFile) return root
        if (root.listFiles()?.any { it.isFile && it.name.endsWith(".jar") } == true) return root
        val sub = root.listFiles { f -> f.isDirectory }
            ?.firstOrNull { File(it, "lwjgl.jar").isFile }
        return sub
    }

    private fun findNativesDir(root: File): File? {
        val abiDir = abi()
        val preferred = File(root, "natives/$abiDir")
        if (preferred.isDirectory && hasSo(preferred)) return preferred

        val named = root.walkTopDown().firstOrNull { dir ->
            dir.isDirectory && dir.name == abiDir && hasSo(dir)
        }
        if (named != null) return named

        return root.walkTopDown().firstOrNull { dir -> dir.isDirectory && hasSo(dir) }
    }

    private fun hasSo(dir: File): Boolean =
        dir.listFiles()?.any { it.isFile && it.name.endsWith(".so") } == true

    private fun readDisplayName(jarDir: File, fallback: String): String {
        return runCatching {
            val jar = File(jarDir, "lwjgl.jar").takeIf { it.isFile }
                ?: jarDir.listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.firstOrNull()
                ?: return@runCatching fallback
            java.util.jar.JarFile(jar).use { jf ->
                val version = jf.manifest?.mainAttributes?.getValue("Implementation-Version")
                if (version.isNullOrBlank()) fallback else "LWJGL $version"
            }
        }.getOrDefault(fallback)
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_', '.', '-')
        return cleaned.ifBlank { "lwjgl-build" }
    }

    private fun uniqueDir(root: File, baseName: String): File {
        var candidate = File(root, baseName)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(root, "$baseName-$counter")
            counter++
        }
        return candidate
    }

    // ---- archive extraction (zip / tar.xz / tar), zip-slip guarded ----

    private fun extractArchive(archive: File, dest: File) {
        val lower = archive.name.lowercase()
        BufferedInputStream(archive.inputStream()).use { buffered ->
            if (lower.endsWith(".zip")) {
                ZipInputStream(buffered).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val target = safeTarget(dest, entry.name)
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            target.outputStream().use { out -> copy(zip, out) }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } else {
                val decompressed = openCompressedInput(buffered)
                TarArchiveInputStream(decompressed).use { tar ->
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        val relative = safeRelative(entry.name) ?: continue
                        val target = File(dest, relative)
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            target.outputStream().use { out -> copy(tar, out) }
                        }
                    }
                }
            }
        }
    }

    private fun openCompressedInput(buffered: InputStream): InputStream =
        try {
            CompressorStreamFactory().createCompressorInputStream(buffered)
        } catch (e: Exception) {
            runCatching { buffered.close() }
            throw e
        }

    private fun safeTarget(dest: File, entryName: String): File {
        val relative = safeRelative(entryName)
            ?: throw SecurityException("Unsafe archive entry: $entryName")
        return File(dest, relative)
    }

    private fun safeRelative(entryName: String): String? {
        val normalized = entryName.replace('\\', '/')
        if (normalized.isBlank() || normalized.startsWith("/")) return null
        val path = runCatching { Paths.get(normalized) }.getOrNull() ?: return null
        if (path.isAbsolute) return null
        val n = path.normalize()
        if (n.startsWith("..")) return null
        if (n.nameCount == 0) return null
        val result = n.toString().replace('\\', '/')
        return result.ifBlank { null }
    }

    private fun copy(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    /**
     * 读取 SAF 文件名（用于推断压缩包类型/展示名）。
     */
    fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "lwjgl-build"
    }
}
