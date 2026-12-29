package dev.daryl.folio.data

import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

enum class FileCategory { FOLDER, IMAGE, VIDEO, AUDIO, DOCUMENT, PDF, ARCHIVE, APK, CODE, TEXT, OTHER }

object FileTypes {

    private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "avif", "dng", "raw")
    private val video = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "flv", "wmv", "ts")
    private val audio = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma", "amr", "mid", "midi")
    private val document = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "epub", "csv")
    private val text = setOf("txt", "md", "log", "ini", "cfg", "conf", "srt", "nfo")
    private val code = setOf("kt", "java", "py", "js", "ts", "html", "htm", "css", "json", "xml", "yml", "yaml", "sh", "c", "cpp", "h", "rs", "go", "php", "sql")

    /** Extensions (possibly multi-part) we know how to extract. Longest first matters. */
    val archiveExtensions = listOf(
        "tar.gz", "tar.bz2", "tar.xz", "tgz", "tbz2", "tbz", "txz",
        "zip", "jar", "7z", "rar", "tar", "gz", "bz2", "xz"
    )
    val documentExtensions = (document + "pdf" + text).toList()

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun archiveExtension(name: String): String? {
        val lower = name.lowercase(Locale.ROOT)
        return archiveExtensions.firstOrNull { lower.endsWith(".$it") }
    }

    fun isArchive(file: File): Boolean = file.isFile && archiveExtension(file.name) != null

    fun category(file: File, isDir: Boolean = file.isDirectory): FileCategory {
        if (isDir) return FileCategory.FOLDER
        if (archiveExtension(file.name) != null) return FileCategory.ARCHIVE
        return when (val ext = extension(file.name)) {
            in image -> FileCategory.IMAGE
            in video -> FileCategory.VIDEO
            in audio -> FileCategory.AUDIO
            "pdf" -> FileCategory.PDF
            in document -> FileCategory.DOCUMENT
            "apk", "apks", "xapk" -> FileCategory.APK
            in code -> FileCategory.CODE
            in text -> FileCategory.TEXT
            else -> if (ext.isEmpty()) FileCategory.OTHER else FileCategory.OTHER
        }
    }

    fun mimeType(file: File): String {
        val ext = extension(file.name)
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        return when (category(file, false)) {
            FileCategory.IMAGE -> "image/*"
            FileCategory.VIDEO -> "video/*"
            FileCategory.AUDIO -> "audio/*"
            FileCategory.TEXT, FileCategory.CODE -> "text/plain"
            FileCategory.APK -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
    }

    fun hasThumbnail(category: FileCategory) =
        category == FileCategory.IMAGE || category == FileCategory.VIDEO
}
