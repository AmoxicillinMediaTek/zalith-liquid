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

package com.movtery.zalithlauncher.game.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

private const val TAG = "MusicLibrary"
private const val INDEX_FILE = "library.json"
private const val MUSIC_DIR = "music"

/**
 * 一首已导入的歌曲（文件位于应用私有目录 filesDir/music/）。
 */
data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String?,
    val durationMs: Long,
    val fileName: String,
    val size: Long
)

/**
 * 导入结果统计。
 */
data class MusicImportResult(
    val imported: Int,
    val skipped: Int,
    val failed: Int
)

/**
 * 歌曲库：文件拷贝、元数据读取与 JSON 索引持久化。
 *
 * 索引与歌曲文件都位于应用私有目录，跨进程共享（游戏进程独享播放器，但库从磁盘读取）。
 * 不新增任何依赖，使用 Android 自带的 org.json / MediaMetadataRetriever。
 */
object MusicLibrary {
    private val ALLOWED_EXTENSIONS = setOf("mp3", "ogg")

    fun musicDir(context: Context): File =
        File(context.filesDir, MUSIC_DIR).apply { mkdirs() }

    fun trackFile(context: Context, track: MusicTrack): File =
        File(musicDir(context), track.fileName)

    fun load(context: Context): List<MusicTrack> {
        val file = File(musicDir(context), INDEX_FILE)
        if (!file.isFile) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val track = obj.toTrack() ?: continue
                    // 过滤磁盘上已不存在的条目
                    if (trackFile(context, track).isFile) add(track)
                }
            }
        }.onFailure {
            Logger.warning(TAG, "Failed to read music library index", it)
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, tracks: List<MusicTrack>) {
        runCatching {
            val array = JSONArray()
            tracks.forEach { array.put(it.toJson()) }
            File(musicDir(context), INDEX_FILE).writeText(array.toString())
        }.onFailure {
            Logger.warning(TAG, "Failed to write music library index", it)
        }
    }

    /**
     * 重新校验曲库：丢掉文件已不存在的条目，并把目录中尚未登记的音源文件补进来。
     * 仅在用户主动刷新时调用。
     */
    fun refresh(context: Context): List<MusicTrack> {
        val tracks = load(context).toMutableList()
        val known = tracks.map { it.fileName }.toMutableSet()

        val files = musicDir(context)
            .listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in ALLOWED_EXTENSIONS }
            .orEmpty()

        for (file in files) {
            if (!known.add(file.name)) continue
            val metadata = readMetadata(file, file.name)
            tracks.add(
                MusicTrack(
                    id = UUID.randomUUID().toString(),
                    title = metadata.title,
                    artist = metadata.artist,
                    durationMs = metadata.durationMs,
                    fileName = file.name,
                    size = file.length()
                )
            )
        }

        save(context, tracks)
        return tracks
    }

    /**
     * 读取歌曲内嵌的专辑封面（原图字节）。
     */
    fun readEmbeddedPicture(context: Context, track: MusicTrack): ByteArray? {
        val file = trackFile(context, track)
        if (!file.isFile) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to read embedded picture from '${track.fileName}'", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * 导入选中的文件。跳过重复项（同名同大小），忽略不支持的格式。
     */
    suspend fun importTracks(context: Context, uris: List<Uri>): MusicImportResult = withContext(Dispatchers.IO) {
        val tracks = load(context).toMutableList()
        var imported = 0
        var skipped = 0
        var failed = 0

        for (uri in uris) {
            val name = queryDisplayName(context, uri)
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in ALLOWED_EXTENSIONS) {
                failed++
                continue
            }

            val temp = File(context.cacheDir, "music_import_${UUID.randomUUID()}.part")
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output -> copy(input, output) }
                } ?: error("Cannot open selected file")
                val size = temp.length()
                if (tracks.any { it.fileName == name && it.size == size }) {
                    return@runCatching false // duplicate
                }
                val metadata = readMetadata(temp, name)
                val uniqueName = uniqueFileName(tracks, name)
                val target = File(musicDir(context), uniqueName)
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                }
                tracks.add(
                    MusicTrack(
                        id = UUID.randomUUID().toString(),
                        title = metadata.title,
                        artist = metadata.artist,
                        durationMs = metadata.durationMs,
                        fileName = uniqueName,
                        size = size
                    )
                )
                true
            }

            temp.delete()

            result.onSuccess { added ->
                if (added) imported++ else skipped++
            }.onFailure {
                failed++
                Logger.warning(TAG, "Failed to import music file '$name'", it)
            }
        }

        if (imported > 0) save(context, tracks)
        MusicImportResult(imported = imported, skipped = skipped, failed = failed)
    }

    fun delete(context: Context, track: MusicTrack) {
        runCatching { trackFile(context, track).delete() }
        val tracks = load(context).filterNot { it.id == track.id }
        save(context, tracks)
    }

    private data class Metadata(val title: String, val artist: String?, val durationMs: Long)

    private fun readMetadata(file: File, fallbackName: String): Metadata {
        val fallbackTitle = fallbackName.substringBeforeLast('.')
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            Metadata(title, artist, duration)
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to read metadata from '$fallbackName'", e)
            Metadata(fallbackTitle, null, 0L)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun uniqueFileName(tracks: List<MusicTrack>, name: String): String {
        if (tracks.none { it.fileName == name }) return name
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var counter = 1
        var candidate: String
        do {
            candidate = if (ext.isEmpty()) "$base-$counter" else "$base-$counter.$ext"
            counter++
        } while (tracks.any { it.fileName == candidate })
        return candidate
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "track.mp3"
    }

    private fun copy(input: InputStream, output: java.io.OutputStream) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private fun MusicTrack.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist ?: JSONObject.NULL)
        put("durationMs", durationMs)
        put("fileName", fileName)
        put("size", size)
    }

    private fun JSONObject.toTrack(): MusicTrack? = runCatching {
        MusicTrack(
            id = getString("id"),
            title = getString("title"),
            artist = if (isNull("artist")) null else optString("artist").ifBlank { null },
            durationMs = optLong("durationMs", 0L),
            fileName = getString("fileName"),
            size = optLong("size", 0L)
        )
    }.getOrNull()
}
