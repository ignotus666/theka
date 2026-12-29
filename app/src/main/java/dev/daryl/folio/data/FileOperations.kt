package dev.daryl.folio.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

/** Progress: name of the item being processed, and a 0..1 fraction (or null when unknown). */
typealias ProgressListener = (current: String, fraction: Float?) -> Unit

object FileOperations {

    fun list(dir: File, showHidden: Boolean): List<FileItem> {
        val files = dir.listFiles() ?: throw IOException("Can't read ${dir.name}")
        return files.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { FileItem.from(it) }
            .toList()
    }

    fun createFolder(parent: File, name: String): File {
        validateName(name)
        val dir = File(parent, name)
        if (dir.exists()) throw IOException("\"$name\" already exists")
        if (!dir.mkdirs()) throw IOException("Couldn't create \"$name\"")
        return dir
    }

    fun rename(file: File, newName: String): File {
        validateName(newName)
        val target = File(file.parentFile, newName)
        if (target.exists() && !target.equals(file)) throw IOException("\"$newName\" already exists")
        if (!file.renameTo(target)) throw IOException("Couldn't rename \"${file.name}\"")
        return target
    }

    /** Renames a list of files sequentially: "<prefix>_001.<ext>", "<prefix>_002.<ext>", ... */
    fun batchRename(files: List<File>, prefix: String, startNumber: Int = 1): List<File> {
        val clean = prefix.trim()
        validateName(clean)
        val width = maxOf(2, (startNumber + files.size - 1).toString().length)
        val renamed = mutableListOf<File>()
        files.forEachIndexed { i, file ->
            val num = (startNumber + i).toString().padStart(width, '0')
            val ext = if (file.isDirectory) "" else file.extension.let { if (it.isNotEmpty()) ".$it" else "" }
            val parent = file.parentFile ?: throw IOException("No parent directory")
            val target = uniqueTarget(parent, "${clean}_$num$ext")
            if (!file.renameTo(target)) throw IOException("Couldn't rename \"${file.name}\"")
            renamed += target
        }
        return renamed
    }

    suspend fun delete(files: List<File>, progress: ProgressListener) {
        files.forEachIndexed { index, file ->
            currentCoroutineContext().ensureActive()
            progress(file.name, index.toFloat() / files.size)
            if (!file.deleteRecursively()) throw IOException("Couldn't delete \"${file.name}\"")
        }
        progress("", 1f)
    }

    /** Copies (or moves) [sources] into [destDir]. Returns the created top-level files. */
    suspend fun transfer(
        sources: List<File>,
        destDir: File,
        move: Boolean,
        progress: ProgressListener,
    ): List<File> {
        val destCanonical = destDir.canonicalPath
        sources.forEach { src ->
            val srcCanonical = src.canonicalPath
            if (src.isDirectory && (destCanonical == srcCanonical || destCanonical.startsWith(srcCanonical + File.separator))) {
                throw IOException("Can't ${if (move) "move" else "copy"} \"${src.name}\" into itself")
            }
        }

        val created = mutableListOf<File>()
        val remaining = mutableListOf<File>()

        // Fast path for moves on the same volume: a simple rename.
        if (move) {
            for (src in sources) {
                if (src.parentFile?.canonicalPath == destCanonical) continue // already there
                val target = uniqueTarget(destDir, src.name)
                if (src.renameTo(target)) created += target else remaining += src
            }
        } else {
            remaining += sources
        }
        if (remaining.isEmpty()) return created

        val totalBytes = remaining.sumOf { sizeOf(it) }.coerceAtLeast(1L)
        var doneBytes = 0L
        val buffer = ByteArray(256 * 1024)

        suspend fun copyRecursive(src: File, dst: File) {
            currentCoroutineContext().ensureActive()
            if (src.isDirectory) {
                if (!dst.exists() && !dst.mkdirs()) throw IOException("Couldn't create \"${dst.name}\"")
                src.listFiles()?.forEach { copyRecursive(it, File(dst, it.name)) }
            } else {
                progress(src.name, doneBytes.toFloat() / totalBytes)
                src.inputStream().use { input ->
                    dst.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            doneBytes += read
                            progress(src.name, doneBytes.toFloat() / totalBytes)
                        }
                    }
                }
                dst.setLastModified(src.lastModified())
            }
        }

        for (src in remaining) {
            val target = uniqueTarget(destDir, src.name)
            try {
                copyRecursive(src, target)
            } catch (e: Throwable) {
                target.deleteRecursively() // don't leave half-copied files around
                throw e
            }
            if (move && !src.deleteRecursively()) {
                throw IOException("Copied \"${src.name}\" but couldn't remove the original")
            }
            created += target
        }
        progress("", 1f)
        return created
    }

    fun sizeOf(file: File): Long =
        if (file.isDirectory) file.walkTopDown().filter { it.isFile }.sumOf { it.length() } else file.length()

    data class FolderStats(val bytes: Long, val files: Int, val folders: Int)

    fun statsOf(file: File): FolderStats {
        var bytes = 0L
        var files = 0
        var folders = 0
        file.walkTopDown().forEach {
            if (it == file) return@forEach
            if (it.isDirectory) folders++ else {
                files++
                bytes += it.length()
            }
        }
        return FolderStats(bytes, files, folders)
    }

    /** "photo.jpg" -> "photo (1).jpg" if needed. */
    fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val archiveExt = FileTypes.archiveExtension(name)
        val (base, ext) = when {
            archiveExt != null -> name.dropLast(archiveExt.length + 1) to ".$archiveExt"
            name.lastIndexOf('.') > 0 -> name.substringBeforeLast('.') to "." + name.substringAfterLast('.')
            else -> name to ""
        }
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($i)$ext")
            i++
        }
        return candidate
    }

    private fun validateName(name: String) {
        if (name.isBlank()) throw IOException("Name can't be empty")
        if (name.contains('/') || name == "." || name == "..") throw IOException("Invalid name")
    }
}
