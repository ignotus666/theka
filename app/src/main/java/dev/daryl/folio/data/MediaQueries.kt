package dev.daryl.folio.data

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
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

enum class FolderMediaCategory(val label: String) {
    PHOTOS_VIDEOS("Photos & Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Docs"),
    ARCHIVES("Archives"),
    APKS("APKs"),
}

data class CategoryFolder(
    val folder: File,
    val name: String,
    val coverFile: FileItem?,
    val totalCount: Int,
    val categoryCounts: Map<FolderMediaCategory, Int>,
    val lastModified: Long,
) {
    val primaryCategory: FolderMediaCategory
        get() = categoryCounts.maxByOrNull { it.value }?.key ?: FolderMediaCategory.PHOTOS_VIDEOS
}

data class AudioAlbumFolder(
    val folder: File,
    val name: String,
    val parentHint: String?,
    val coverImage: File?,
    val embeddedArtTrack: File?,
    val trackCount: Int,
    val totalBytes: Long,
    val lastModified: Long,
)

data class AudioLibrary(
    val albums: List<AudioAlbumFolder>,
    val looseTracks: List<FileItem>,
) {
    val isEmpty: Boolean get() = albums.isEmpty() && looseTracks.isEmpty()
}

/** Fast, index-backed queries (recent files, files by category, media folders) using MediaStore. */
object MediaQueries {

    private val uri = MediaStore.Files.getContentUri("external")

    fun canonicalDir(dir: File): File =
        try { dir.canonicalFile } catch (_: Throwable) { dir }

    fun dirKey(dir: File): String {
        val path = canonicalDir(dir).absolutePath
        return (if (path.length > 1) path.trimEnd('/') else path).lowercase(Locale.ROOT)
    }

    fun dirKey(path: String): String = dirKey(File(path))

    /** True when [key] is the same folder as [ruleKey] or nested inside it. */
    fun matchesRule(key: String, ruleKey: String): Boolean {
        if (ruleKey.isEmpty()) return false
        if (key == ruleKey) return true
        if (ruleKey == "/") return key.startsWith("/")
        return key.startsWith("$ruleKey/")
    }

    /**
     * Evaluates exclude/include rules using most-specific (longest-path) precedence.
     * Returns `true` if explicitly included, `false` if excluded, or `null` if no rule applies.
     */
    fun evaluateRule(key: String, excludedKeys: Set<String>, includedKeys: Set<String>): Boolean? {
        var bestExc = -1
        for (rule in excludedKeys) {
            if (matchesRule(key, rule) && rule.length > bestExc) bestExc = rule.length
        }
        var bestInc = -1
        for (rule in includedKeys) {
            if (matchesRule(key, rule) && rule.length > bestInc) bestInc = rule.length
        }
        return when {
            bestInc < 0 && bestExc < 0 -> null
            bestInc >= bestExc -> true
            else -> false
        }
    }

    fun isExcludedByRules(key: String, excludedKeys: Set<String>, includedKeys: Set<String>): Boolean =
        evaluateRule(key, excludedKeys, includedKeys) == false

    private fun matchesFilter(file: File, filter: MediaFilter): Boolean = when (filter) {
        MediaFilter.ALL -> true
        MediaFilter.MEDIA -> {
            val cat = FileTypes.category(file, isDir = false)
            cat == FileCategory.IMAGE || cat == FileCategory.VIDEO
        }
        MediaFilter.IMAGES -> FileTypes.category(file, isDir = false) == FileCategory.IMAGE
        MediaFilter.VIDEOS -> FileTypes.category(file, isDir = false) == FileCategory.VIDEO
        MediaFilter.AUDIO -> FileTypes.category(file, isDir = false) == FileCategory.AUDIO
        MediaFilter.DOCUMENTS -> {
            val cat = FileTypes.category(file, isDir = false)
            cat == FileCategory.DOCUMENT || cat == FileCategory.PDF || cat == FileCategory.TEXT
        }
        MediaFilter.ARCHIVES -> FileTypes.category(file, isDir = false) == FileCategory.ARCHIVE
        MediaFilter.APKS -> FileTypes.category(file, isDir = false) == FileCategory.APK
        MediaFilter.FAVORITES -> false
    }

    private fun scanIncludedDirs(
        includedFolders: Set<String>,
        excludedKeys: Set<String>,
        includedKeys: Set<String>,
        showHidden: Boolean,
        resolveParent: (File) -> Pair<File, String>,
        onFile: (parent: File, parentKey: String, file: File) -> Unit,
    ) {
        if (includedFolders.isEmpty()) return
        val visitedDirs = HashSet<String>()
        val maxDepth = 4
        val maxDirsPerRoot = 200

        for (rawPath in includedFolders) {
            val root = File(rawPath)
            if (!root.isDirectory) continue
            var scannedDirs = 0
            val queue = ArrayDeque<Pair<File, Int>>()
            queue.add(root to 0)
            while (queue.isNotEmpty() && scannedDirs < maxDirsPerRoot) {
                val (dir, depth) = queue.removeFirst()
                val (canonDir, key) = resolveParent(dir)
                if (!visitedDirs.add(key)) continue
                if (isExcludedByRules(key, excludedKeys, includedKeys)) continue
                scannedDirs++
                val children = canonDir.listFiles() ?: continue
                for (child in children) {
                    val name = child.name
                    if (child.isDirectory) {
                        if (depth >= maxDepth) continue
                        if (!showHidden && name.startsWith(".")) continue
                        val childLower = name.lowercase(Locale.ROOT)
                        if (key.endsWith("/android") && (childLower == "data" || childLower == "obb")) continue
                        queue.add(child to depth + 1)
                    } else if (child.isFile) {
                        if (!showHidden && name.startsWith(".")) continue
                        onFile(canonDir, key, child)
                    }
                }
            }
        }
    }

    private fun classifyCategory(
        file: File,
        mediaType: Int = -1,
        mimeType: String? = null,
    ): FolderMediaCategory? {
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO || mimeType?.startsWith("audio/") == true) {
            return FolderMediaCategory.AUDIO
        }
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ||
            mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ||
            mimeType?.startsWith("image/") == true ||
            mimeType?.startsWith("video/") == true
        ) {
            return FolderMediaCategory.PHOTOS_VIDEOS
        }
        return when (FileTypes.category(file, isDir = false)) {
            FileCategory.IMAGE, FileCategory.VIDEO -> FolderMediaCategory.PHOTOS_VIDEOS
            FileCategory.AUDIO -> FolderMediaCategory.AUDIO
            FileCategory.DOCUMENT, FileCategory.PDF, FileCategory.TEXT -> FolderMediaCategory.DOCUMENTS
            FileCategory.ARCHIVE -> FolderMediaCategory.ARCHIVES
            FileCategory.APK -> FolderMediaCategory.APKS
            else -> null
        }
    }

    /**
     * Finds every folder containing files in ANY category (Photos & Videos, Audio, Documents,
     * Archives, APKs) across internal storage, SD cards, and explicitly included directories.
     * Used by Settings -> Manage folders so users can toggle off audio/recording/document folders
     * directly from the checklist.
     */
    fun queryAllCategoryFolders(
        context: Context,
        showHidden: Boolean = false,
        includedFolders: Set<String> = emptySet(),
    ): List<CategoryFolder> {
        val mt = MediaStore.Files.FileColumns.MEDIA_TYPE
        val selectionParts = mutableListOf(
            "$mt = ?",
            "$mt = ?",
            "$mt = ?",
            "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?",
            "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?",
            "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?",
        )
        val selectionArgs = mutableListOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
            "image/%",
            "video/%",
            "audio/%",
        )
        val extraExts = FileTypes.documentExtensions + FileTypes.archiveExtensions + listOf("apk", "apks", "xapk")
        for (ext in extraExts) {
            selectionParts += "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            selectionArgs += "%.$ext"
        }

        @Suppress("DEPRECATION")
        val projection = arrayOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.MIME_TYPE,
        )
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selectionParts.joinToString(" OR "))
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs.toTypedArray())
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
        }

        class Accum(
            val folder: File,
            var coverFile: FileItem? = null,
            var coverLastModified: Long = -1L,
            var totalCount: Int = 0,
            val categoryCounts: HashMap<FolderMediaCategory, Int> = HashMap(4),
            var lastModified: Long = 0L,
        )

        val buckets = LinkedHashMap<String, Accum>()
        val seenFiles = HashSet<String>()
        val canonDirCache = HashMap<String, Pair<File, String>>()

        fun resolveParent(rawParent: File): Pair<File, String> {
            val rawPath = rawParent.absolutePath
            canonDirCache[rawPath]?.let { return it }
            val canon = canonicalDir(rawParent)
            val path = canon.absolutePath
            val key = (if (path.length > 1) path.trimEnd('/') else path).lowercase(Locale.ROOT)
            val pair = canon to key
            canonDirCache[rawPath] = pair
            return pair
        }

        val normalizedIncluded = includedFolders.mapTo(HashSet(includedFolders.size)) { path ->
            resolveParent(File(path)).second
        }

        fun recordFile(
            canonicalParent: File,
            key: String,
            canonicalFile: File,
            category: FolderMediaCategory,
        ) {
            val fileKey = "$key/${canonicalFile.name.lowercase(Locale.ROOT)}"
            if (!seenFiles.add(fileKey)) return
            val lm = canonicalFile.lastModified()
            val acc = buckets.getOrPut(key) { Accum(canonicalParent) }
            acc.totalCount++
            acc.categoryCounts[category] = (acc.categoryCounts[category] ?: 0) + 1
            if (lm > acc.lastModified) acc.lastModified = lm
            if (category == FolderMediaCategory.PHOTOS_VIDEOS && lm > acc.coverLastModified) {
                acc.coverFile = FileItem.from(canonicalFile, countChildren = false)
                acc.coverLastModified = lm
            }
        }

        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                val mediaType = c.getInt(1)
                val mimeType = c.getString(2)
                val cat = classifyCategory(file, mediaType, mimeType) ?: continue
                val rawParent = file.parentFile ?: continue
                val (canonicalParent, key) = resolveParent(rawParent)
                recordFile(canonicalParent, key, File(canonicalParent, file.name), cat)
            }
        }

        scanIncludedDirs(
            includedFolders = includedFolders,
            excludedKeys = emptySet(),
            includedKeys = normalizedIncluded,
            showHidden = showHidden,
            resolveParent = ::resolveParent,
        ) { canonDir, dirKey, file ->
            val cat = classifyCategory(file) ?: return@scanIncludedDirs
            recordFile(canonDir, dirKey, file, cat)
        }

        return buckets.values
            .map { acc ->
                CategoryFolder(
                    folder = acc.folder,
                    name = acc.folder.name.ifEmpty { acc.folder.absolutePath },
                    coverFile = acc.coverFile,
                    totalCount = acc.totalCount,
                    categoryCounts = acc.categoryCounts,
                    lastModified = acc.lastModified,
                )
            }
            .sortedByDescending { it.lastModified }
    }

    /**
     * Finds every folder containing photos or videos across internal storage and SD cards,
     * ordered by most recently modified folder first, with its latest file as the cover.
     * When [includeAudioFolders] is false, music-album folders (which contain audio tracks
     * alongside cover art images) are filtered out.
     *
     * Folders in [hiddenFolders] (and their subfolders) are excluded unless overridden by a more
     * specific entry in [includedFolders]. Folders in [includedFolders] are also scanned on disk
     * so `.nomedia`, hidden, or non-indexed folders can be force-included.
     */
    fun queryMediaFolders(
        context: Context,
        showHidden: Boolean = false,
        includeAudioFolders: Boolean = false,
        hiddenFolders: Set<String> = emptySet(),
        includedFolders: Set<String> = emptySet(),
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
            val canon = canonicalDir(rawParent)
            val path = canon.absolutePath
            val key = (if (path.length > 1) path.trimEnd('/') else path).lowercase(Locale.ROOT)
            val pair = canon to key
            canonDirCache[rawPath] = pair
            return pair
        }

        val normalizedHidden = hiddenFolders.mapTo(HashSet(hiddenFolders.size)) { path ->
            resolveParent(File(path)).second
        }
        val normalizedIncluded = includedFolders.mapTo(HashSet(includedFolders.size)) { path ->
            resolveParent(File(path)).second
        }

        fun recordMediaFile(canonicalParent: File, key: String, canonicalFile: File) {
            val fileKey = "$key/${canonicalFile.name.lowercase(Locale.ROOT)}"
            if (!seenFiles.add(fileKey)) return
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

        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                val rawParent = file.parentFile ?: continue
                val (canonicalParent, key) = resolveParent(rawParent)
                recordMediaFile(canonicalParent, key, File(canonicalParent, file.name))
            }
        }

        // Also scan explicitly included folders on disk (handles .nomedia, dot-folders, non-indexed dirs).
        scanIncludedDirs(
            includedFolders = includedFolders,
            excludedKeys = normalizedHidden,
            includedKeys = normalizedIncluded,
            showHidden = showHidden,
            resolveParent = ::resolveParent,
        ) { canonDir, dirKey, file ->
            val cat = FileTypes.category(file, isDir = false)
            if (cat == FileCategory.IMAGE || cat == FileCategory.VIDEO) {
                recordMediaFile(canonDir, dirKey, file)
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
                when (evaluateRule(key, normalizedHidden, normalizedIncluded)) {
                    true -> true
                    false -> false
                    null -> {
                        if (includeAudioFolders) true
                        else {
                            val audioCount = audioCounts[key] ?: 0
                            // Exclude folders that look like music albums (audio tracks + album art)
                            !(audioCount > 0 && (audioCount >= acc.count || acc.count <= 2))
                        }
                    }
                }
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
            .sortedByDescending { it.lastModified }
    }

    fun query(
        context: Context,
        filter: MediaFilter,
        recentDays: Int?,
        limit: Int = 500,
        showHidden: Boolean = false,
        excludedFolders: Set<String> = emptySet(),
        includedFolders: Set<String> = emptySet(),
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

        val hasRules = excludedFolders.isNotEmpty() || includedFolders.isNotEmpty()
        val canonDirCache = if (hasRules) HashMap<String, Pair<File, String>>() else null

        fun resolveParent(rawParent: File): Pair<File, String> {
            val rawPath = rawParent.absolutePath
            canonDirCache?.get(rawPath)?.let { return it }
            val canon = canonicalDir(rawParent)
            val path = canon.absolutePath
            val key = (if (path.length > 1) path.trimEnd('/') else path).lowercase(Locale.ROOT)
            val pair = canon to key
            canonDirCache?.put(rawPath, pair)
            return pair
        }

        val normalizedExcluded = if (excludedFolders.isNotEmpty()) {
            excludedFolders.mapTo(HashSet(excludedFolders.size)) { resolveParent(File(it)).second }
        } else emptySet()
        val normalizedIncluded = if (includedFolders.isNotEmpty()) {
            includedFolders.mapTo(HashSet(includedFolders.size)) { resolveParent(File(it)).second }
        } else emptySet()

        @Suppress("DEPRECATION")
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val queryArgs = Bundle().apply {
            if (selection.isNotEmpty()) {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection.joinToString(" AND "))
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            }
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
            // Only apply SQLite LIMIT when no folders are excluded, otherwise excluded folders could fill the window.
            if (normalizedExcluded.isEmpty()) {
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit * 2)
            }
        }

        val result = ArrayList<FileItem>()
        val seenFiles = if (normalizedIncluded.isNotEmpty()) HashSet<String>() else null
        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext() && result.size < limit) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                if (hasRules) {
                    val rawParent = file.parentFile ?: continue
                    val (canonParent, parentKey) = resolveParent(rawParent)
                    if (normalizedExcluded.isNotEmpty() && isExcludedByRules(parentKey, normalizedExcluded, normalizedIncluded)) {
                        continue
                    }
                    if (seenFiles != null && !seenFiles.add("$parentKey/${file.name.lowercase(Locale.ROOT)}")) {
                        continue
                    }
                    result += FileItem.from(File(canonParent, file.name), countChildren = false)
                } else {
                    result += FileItem.from(file, countChildren = false)
                }
            }
        }

        if (normalizedIncluded.isNotEmpty() && seenFiles != null) {
            val sinceMs = recentDays?.let { System.currentTimeMillis() - TimeUnit.DAYS.toMillis(it.toLong()) }
            val extra = ArrayList<FileItem>()
            scanIncludedDirs(
                includedFolders = includedFolders,
                excludedKeys = normalizedExcluded,
                includedKeys = normalizedIncluded,
                showHidden = showHidden,
                resolveParent = ::resolveParent,
            ) { _, dirKey, file ->
                if (sinceMs != null && file.lastModified() < sinceMs) return@scanIncludedDirs
                if (!matchesFilter(file, filter)) return@scanIncludedDirs
                if (!seenFiles.add("$dirKey/${file.name.lowercase(Locale.ROOT)}")) return@scanIncludedDirs
                extra += FileItem.from(file, countChildren = false)
            }
            if (extra.isNotEmpty()) {
                result.addAll(extra)
                result.sortByDescending { it.lastModified }
                if (result.size > limit) return result.subList(0, limit).toList()
            }
        }

        return result
    }

    private val COVER_NAME_HINTS = listOf("cover", "folder", "album", "front", "artwork", "art", "jacket", "thumb")
    private val GENERIC_NON_ALBUM_DIRS = setOf(
        "0", "emulated", "storage", "sdcard",
        "download", "downloads", "documents", "dcim", "pictures", "movies",
        "notifications", "ringtones", "alarms", "recordings", "podcasts",
    )
    private val HIDDEN_PARENT_HINTS = setOf("0", "emulated", "storage", "sdcard", "music", "audio")

    private fun isGenericNonAlbumFolder(dir: File): Boolean {
        val nameLower = dir.name.lowercase(Locale.ROOT)
        if (nameLower.isEmpty() || nameLower in GENERIC_NON_ALBUM_DIRS) return true
        // Storage volume root (e.g. /storage/emulated/0 or /storage/ABCD-1234)
        val parentPath = dir.parentFile?.absolutePath?.lowercase(Locale.ROOT) ?: return true
        return parentPath == "/storage" || parentPath == "/storage/emulated"
    }

    private fun findAlbumCoverImage(dir: File, audioCount: Int): File? {
        val children = dir.listFiles() ?: return null
        val images = ArrayList<File>()
        var otherFiles = 0
        for (f in children) {
            if (!f.isFile || f.name.startsWith(".")) continue
            when (FileTypes.category(f, isDir = false)) {
                FileCategory.IMAGE -> images += f
                FileCategory.AUDIO -> Unit
                else -> otherFiles++
            }
        }
        if (images.isEmpty()) return null

        val parentPath = dir.parentFile?.absolutePath?.lowercase(Locale.ROOT) ?: ""
        val isVolumeRoot = parentPath == "/storage" || parentPath == "/storage/emulated"
        if (!isVolumeRoot) {
            // Prefer explicit cover filenames (cover.jpg, folder.jpg, front.png, album.jpg, etc.)
            for (hint in COVER_NAME_HINTS) {
                images.firstOrNull { f ->
                    val base = f.nameWithoutExtension.lowercase(Locale.ROOT)
                    base == hint || base.startsWith("${hint}_") || base.startsWith("${hint}-") || base.contains(hint)
                }?.let { return it }
            }
        }

        // Otherwise only treat an arbitrary image as an album cover inside a real audio folder
        if (isGenericNonAlbumFolder(dir)) return null
        return if ((audioCount >= 2 || (audioCount == 1 && otherFiles == 0)) && audioCount >= images.size) {
            images.minByOrNull { it.name.lowercase(Locale.ROOT) }
        } else null
    }

    private fun findEmbeddedArtTrack(tracks: List<FileItem>): File? {
        val mmr = MediaMetadataRetriever()
        try {
            val limit = minOf(tracks.size, 2)
            for (i in 0 until limit) {
                val file = tracks[i].file
                val hasArt = runCatching {
                    mmr.setDataSource(file.absolutePath)
                    mmr.embeddedPicture != null
                }.getOrDefault(false)
                if (hasArt) return file
            }
        } finally {
            runCatching { mmr.release() }
        }
        return null
    }

    /**
     * Queries all audio files (honouring exclude/include folder rules) and groups album folders
     * that have cover art (either an external cover image or embedded track art) into single
     * [AudioAlbumFolder] entries, leaving tracks from folders without cover art as [AudioLibrary.looseTracks].
     */
    fun queryAudioLibrary(
        context: Context,
        showHidden: Boolean = false,
        excludedFolders: Set<String> = emptySet(),
        includedFolders: Set<String> = emptySet(),
        looseLimit: Int = 500,
    ): AudioLibrary {
        val mt = MediaStore.Files.FileColumns.MEDIA_TYPE
        val selection = "$mt = ? OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE ?"
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
            "audio/%",
        )

        @Suppress("DEPRECATION")
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
        }

        val canonDirCache = HashMap<String, Pair<File, String>>()
        fun resolveParent(rawParent: File): Pair<File, String> {
            val rawPath = rawParent.absolutePath
            canonDirCache[rawPath]?.let { return it }
            val canon = canonicalDir(rawParent)
            val path = canon.absolutePath
            val key = (if (path.length > 1) path.trimEnd('/') else path).lowercase(Locale.ROOT)
            val pair = canon to key
            canonDirCache[rawPath] = pair
            return pair
        }

        val normalizedExcluded = excludedFolders.mapTo(HashSet(excludedFolders.size)) { resolveParent(File(it)).second }
        val normalizedIncluded = includedFolders.mapTo(HashSet(includedFolders.size)) { resolveParent(File(it)).second }

        class FolderBucket(
            val folder: File,
            val tracks: ArrayList<FileItem> = ArrayList(),
            var totalBytes: Long = 0L,
            var lastModified: Long = 0L,
        )

        val buckets = LinkedHashMap<String, FolderBucket>()
        val seenFiles = HashSet<String>()

        fun recordTrack(canonParent: File, parentKey: String, file: File) {
            val fileKey = "$parentKey/${file.name.lowercase(Locale.ROOT)}"
            if (!seenFiles.add(fileKey)) return
            val item = FileItem.from(file, countChildren = false)
            val bucket = buckets.getOrPut(parentKey) { FolderBucket(canonParent) }
            bucket.tracks += item
            bucket.totalBytes += item.size
            if (item.lastModified > bucket.lastModified) bucket.lastModified = item.lastModified
        }

        context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0) ?: continue
                if (!showHidden && path.contains("/.")) continue
                val file = File(path)
                if (!file.isFile) continue
                val rawParent = file.parentFile ?: continue
                val (canonParent, parentKey) = resolveParent(rawParent)
                if (normalizedExcluded.isNotEmpty() && isExcludedByRules(parentKey, normalizedExcluded, normalizedIncluded)) {
                    continue
                }
                recordTrack(canonParent, parentKey, File(canonParent, file.name))
            }
        }

        if (includedFolders.isNotEmpty()) {
            scanIncludedDirs(
                includedFolders = includedFolders,
                excludedKeys = normalizedExcluded,
                includedKeys = normalizedIncluded,
                showHidden = showHidden,
                resolveParent = ::resolveParent,
            ) { canonDir, dirKey, file ->
                if (FileTypes.category(file, isDir = false) == FileCategory.AUDIO) {
                    recordTrack(canonDir, dirKey, file)
                }
            }
        }

        val albums = ArrayList<AudioAlbumFolder>()
        val looseTracks = ArrayList<FileItem>()

        for (bucket in buckets.values) {
            val dir = bucket.folder
            val coverImg = findAlbumCoverImage(dir, bucket.tracks.size)
            val embeddedTrack = if (coverImg == null && bucket.tracks.size >= 2 && !isGenericNonAlbumFolder(dir)) {
                findEmbeddedArtTrack(bucket.tracks)
            } else null

            if (coverImg != null || embeddedTrack != null) {
                val rawParentName = dir.parentFile?.name?.takeIf {
                    it.isNotBlank() && it.lowercase(Locale.ROOT) !in HIDDEN_PARENT_HINTS
                }
                albums += AudioAlbumFolder(
                    folder = dir,
                    name = dir.name.ifEmpty { dir.absolutePath },
                    parentHint = rawParentName,
                    coverImage = coverImg,
                    embeddedArtTrack = embeddedTrack,
                    trackCount = bucket.tracks.size,
                    totalBytes = bucket.totalBytes,
                    lastModified = bucket.lastModified,
                )
            } else {
                looseTracks.addAll(bucket.tracks)
            }
        }

        albums.sortWith(
            compareByDescending<AudioAlbumFolder> { it.lastModified }
                .thenBy(NaturalOrder) { it.name },
        )
        looseTracks.sortByDescending { it.lastModified }
        val cappedLoose = if (looseTracks.size > looseLimit) looseTracks.subList(0, looseLimit).toList() else looseTracks
        return AudioLibrary(albums = albums, looseTracks = cappedLoose)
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
