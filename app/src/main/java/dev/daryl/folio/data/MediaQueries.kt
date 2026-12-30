package dev.daryl.folio.data

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Categories shown on the home screen and as filter chips on the "Recent" screen. */
enum class MediaFilter(val label: String) {
    MEDIA("Photos & Videos"),
    IMAGES("Images"),
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    APKS("APKs"),
    FAVORITES("Favourites"),
}

data class MediaFolder(
    val folder: File,
    val name: String,
    val latestFile: FileItem,
    val count: Int,
    val lastModified: Long,
)

/** Fast, index-backed queries (recent files, files by category, media folders) using MediaStore. */
object MediaQueries {

    private val uri = MediaStore.Files.getContentUri("external")

    /**
     * Finds every folder containing photos or videos across internal storage and SD cards,
     * ordered by most recently modified folder first, with its latest file as the cover.
     * When [includeAudioFolders] is false, music-album folders (which contain audio tracks
     * alongside cover art images) are filtered out.
     */
    fun queryMediaFolders(
        context: Context,
        showHidden: Boolean = false,
        includeAudioFolders: Boolean = false,
        hiddenFolders: Set<String> = emptySet(),
    ): List<MediaFolder> {
        val mediaTypeCol = MediaStore.Files.FileColumns.MEDIA_TYPE
        val selection = "$mediaTypeCol = ? OR $mediaTypeCol = ?"
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        )

        @Suppress("DEPRECATION")
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
        }

        class Accum(val folder: File, var latest: FileItem, var count: Int, var lastModified: Long)
        val buckets = LinkedHashMap<String, Accum>()
        val seenFiles = HashSet<String>()
        // Cache canonical parent resolution once per directory instead of per media file
        val canonDirCache = HashMap<String, Pair<File, String>>()

        fun resolveParent(rawParent: File): Pair<File, String> {
            val rawPath = rawParent.absolutePath
            canonDirCache[rawPath]?.let { return it }
            val canon = try { rawParent.canonicalFile } catch (_: Throwable) { rawParent }
            val pair = canon to canon.absolutePath.lowercase(Locale.ROOT)
            canonDirCache[rawPath] = pair
            return pair
        }

        val normalizedHidden = hiddenFolders.mapTo(HashSet(hiddenFolders.size)) { path ->
            resolveParent(File(path)).second
        }

        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                val rawParent = file.parentFile ?: continue
                val (canonicalParent, key) = resolveParent(rawParent)
                val canonicalFile = File(canonicalParent, file.name)
                val fileKey = "$key/${file.name.lowercase(Locale.ROOT)}"
                if (!seenFiles.add(fileKey)) continue
                val existing = buckets[key]
                if (existing != null) {
                    existing.count++
                    val lm = canonicalFile.lastModified()
                    if (lm > existing.lastModified) {
                        existing.latest = FileItem.from(canonicalFile, countChildren = false)
                        existing.lastModified = lm
                    }
                } else {
                    val item = FileItem.from(canonicalFile, countChildren = false)
                    buckets[key] = Accum(canonicalParent, item, 1, item.lastModified)
                }
            }
        }

        // Count audio files per folder so we can skip music-album cover folders when requested.
        val audioCounts = if (!includeAudioFolders && buckets.isNotEmpty()) {
            val map = HashMap<String, Int>()
            val seenAudio = HashSet<String>()
            val audioArgs = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "$mediaTypeCol = ?")
                putStringArray(
                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                    arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString()),
                )
            }
            @Suppress("DEPRECATION")
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), audioArgs, null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    val file = File(path)
                    val rawParent = file.parentFile ?: continue
                    val (_, parentKey) = resolveParent(rawParent)
                    if (!buckets.containsKey(parentKey)) continue
                    if (!file.isFile) continue
                    if (!seenAudio.add("$parentKey/${file.name.lowercase(Locale.ROOT)}")) continue
                    map[parentKey] = (map[parentKey] ?: 0) + 1
                }
            }
            map
        } else {
            emptyMap()
        }

        return buckets.entries
            .filter { (key, acc) ->
                if (key in normalizedHidden) return@filter false
                if (includeAudioFolders) return@filter true
                val audioCount = audioCounts[key] ?: 0
                // Exclude folders that look like music albums (audio tracks + album art)
                !(audioCount > 0 && (audioCount >= acc.count || acc.count <= 2))
            }
            .map { (_, acc) ->
                MediaFolder(
                    folder = acc.folder,
                    name = acc.folder.name.ifEmpty { acc.folder.absolutePath },
                    latestFile = acc.latest,
                    count = acc.count,
                    lastModified = acc.lastModified,
                )
            }
    }

    fun query(
        context: Context,
        filter: MediaFilter,
        recentDays: Int?,
        limit: Int = 500,
        showHidden: Boolean = false,
    ): List<FileItem> {
        val selection = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (recentDays != null) {
            val since = System.currentTimeMillis() / 1000 - TimeUnit.DAYS.toSeconds(recentDays.toLong())
            selection += "${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"
            args += since.toString()
        }

        fun byMime(prefix: String) {
            selection += "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?"
            args += "$prefix/%"
        }

        fun byExtensions(exts: List<String>) {
            selection += exts.joinToString(" OR ", "(", ")") { "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" }
            args += exts.map { "%.$it" }
        }

        when (filter) {
            MediaFilter.ALL -> Unit
            MediaFilter.MEDIA -> {
                selection += "(${MediaStore.MediaColumns.MIME_TYPE} LIKE ? OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE ?)"
                args += "image/%"
                args += "video/%"
            }
            MediaFilter.IMAGES -> byMime("image")
            MediaFilter.VIDEOS -> byMime("video")
            MediaFilter.AUDIO -> byMime("audio")
            MediaFilter.DOCUMENTS -> byExtensions(FileTypes.documentExtensions)
            MediaFilter.ARCHIVES -> byExtensions(FileTypes.archiveExtensions)
            MediaFilter.APKS -> byExtensions(listOf("apk", "apks", "xapk"))
            MediaFilter.FAVORITES -> return emptyList()
        }

        @Suppress("DEPRECATION")
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val queryArgs = Bundle().apply {
            if (selection.isNotEmpty()) {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection.joinToString(" AND "))
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            }
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
            // Over-fetch: directories and stale rows are filtered out below.
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit * 2)
        }

        val result = ArrayList<FileItem>()
        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext() && result.size < limit) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                result += FileItem.from(file, countChildren = false)
            }
        }
        return result
    }

    /** Fast global filename search across Internal Storage and SD cards via MediaStore. */
    fun searchGlobal(
        context: Context,
        query: String,
        limit: Int = 250,
        showHidden: Boolean = false,
    ): List<FileItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        @Suppress("DEPRECATION")
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$q%"))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit * 2)
        }
        val result = ArrayList<FileItem>()
        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext() && result.size < limit) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.exists()) continue
                result += FileItem.from(file, countChildren = false)
            }
        }
        return result
    }
}
