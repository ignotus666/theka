package dev.daryl.folio.audio

import android.net.Uri
import android.os.Environment
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.NaturalOrder
import java.io.File
import java.net.URLDecoder
import java.util.Locale

data class SavedPlaylist(
    val file: File,
    val name: String,
    val trackCount: Int,
    val lastModified: Long,
    val coverThumb: LocalThumb?,
)

/**
 * Manages portable `.m3u8` playlists stored in `<InternalStorage>/Music/Playlists`,
 * so playlists saved in Theka remain portable across devices and desktop players.
 */
object PlaylistStore {

    fun playlistsDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Playlists")

    fun listPlaylists(): List<SavedPlaylist> {
        val dir = playlistsDir()
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles()?.filter { f ->
            f.isFile && !f.name.startsWith(".") &&
                (f.name.endsWith(".m3u8", ignoreCase = true) || f.name.endsWith(".m3u", ignoreCase = true))
        }.orEmpty()

        return files.map { pl ->
            val tracks = parsePlaylistFiles(pl)
            val firstTrack = tracks.firstOrNull()
            val cover = firstTrack?.let { resolveThumb(it) }
            SavedPlaylist(
                file = pl,
                name = pl.nameWithoutExtension.ifEmpty { pl.name },
                trackCount = tracks.size,
                lastModified = pl.lastModified(),
                coverThumb = cover,
            )
        }.sortedWith(compareByDescending<SavedPlaylist> { it.lastModified }.thenBy(NaturalOrder) { it.name })
    }

    fun savePlaylist(name: String, tracks: List<File>): File {
        val dir = playlistsDir().apply { mkdirs() }
        val clean = name.trim().replace(Regex("""[/\\:*?"<>|]"""), "_").ifBlank { "Playlist" }
        val fileName = if (clean.endsWith(".m3u8", ignoreCase = true)) clean else "$clean.m3u8"
        val out = File(dir, fileName)
        val body = buildString {
            append("#EXTM3U\n")
            for (t in tracks) {
                if (!t.isFile) continue
                val canon = runCatching { t.canonicalFile }.getOrDefault(t)
                val label = canon.nameWithoutExtension.ifEmpty { canon.name }.replace('\n', ' ').replace('\r', ' ')
                append("#EXTINF:-1,").append(label).append('\n')
                append(canon.absolutePath).append('\n')
            }
        }
        out.writeText(body, Charsets.UTF_8)
        return out
    }

    fun renamePlaylist(file: File, newName: String): File? {
        val clean = newName.trim().replace(Regex("""[/\\:*?"<>|]"""), "_").ifBlank { return null }
        val ext = if (file.name.endsWith(".m3u", ignoreCase = true)) ".m3u" else ".m3u8"
        val targetName = if (clean.endsWith(".m3u8", ignoreCase = true) || clean.endsWith(".m3u", ignoreCase = true)) clean else "$clean$ext"
        val target = File(file.parentFile ?: playlistsDir(), targetName)
        if (target.absolutePath == file.absolutePath) return file
        return if (file.renameTo(target)) target else null
    }

    fun deletePlaylist(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun parsePlaylistFiles(playlistFile: File): List<File> {
        if (!playlistFile.isFile) return emptyList()
        val parent = playlistFile.parentFile
        val lines = runCatching { playlistFile.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        val out = ArrayList<File>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val candidate = when {
                line.startsWith("file://", ignoreCase = true) -> {
                    val path = runCatching { Uri.parse(line).path }.getOrNull()
                        ?: runCatching { URLDecoder.decode(line.removePrefix("file://"), "UTF-8") }.getOrNull()
                    path?.let { File(it) }
                }
                line.startsWith("/") -> File(line)
                parent != null -> File(parent, line)
                else -> File(line)
            }
            if (candidate != null && candidate.isFile && FileTypes.category(candidate, false) == FileCategory.AUDIO) {
                out += candidate
            }
        }
        return out
    }

    private fun resolveThumb(track: File): LocalThumb {
        val parent = track.parentFile
        val extCover = parent?.listFiles()?.firstOrNull { f ->
            f.isFile && !f.name.startsWith(".") && FileTypes.category(f, false) == FileCategory.IMAGE &&
                listOf("cover", "folder", "album", "front", "artwork").any {
                    f.nameWithoutExtension.lowercase(Locale.ROOT).contains(it)
                }
        }
        return if (extCover != null) LocalThumb(extCover, isVideo = false, isAudioArt = false)
        else LocalThumb(track, isVideo = false, isAudioArt = true)
    }
}
