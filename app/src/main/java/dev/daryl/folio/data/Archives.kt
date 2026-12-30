package dev.daryl.folio.data

import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

class PasswordRequiredException : IOException("This archive is password protected")
class WrongPasswordException : IOException("Wrong password")

data class ArchiveEntryInfo(
    val path: String,
    val size: Long,
    val isDirectory: Boolean,
) {
    val name: String get() = path.trimEnd('/').substringAfterLast('/')
}

object Archives {

    private val singleFileFormats = setOf("gz", "bz2", "xz")

    /** Name of the archive without its (possibly double) extension: "photos.tar.gz" -> "photos". */
    fun baseName(file: File): String {
        val ext = FileTypes.archiveExtension(file.name) ?: return file.nameWithoutExtension
        return file.name.dropLast(ext.length + 1).ifEmpty { file.name }
    }

    /** gz / bz2 / xz compress a single file rather than holding a folder tree. */
    fun isSingleFile(file: File) = FileTypes.archiveExtension(file.name) in singleFileFormats

    suspend fun extract(archive: File, destDir: File, password: String?, progress: ProgressListener) {
        if (!destDir.exists() && !destDir.mkdirs()) throw IOException("Couldn't create \"${destDir.name}\"")
        when (FileTypes.archiveExtension(archive.name)) {
            "zip", "jar" -> extractZip(archive, destDir, password, progress)
            "7z" -> extract7z(archive, destDir, password, progress)
            "rar" -> extractRar(archive, destDir, password, progress)
            "tar" -> extractTar(archive, destDir, progress) { it }
            "tar.gz", "tgz" -> extractTar(archive, destDir, progress) { GzipCompressorInputStream(it, true) }
            "tar.bz2", "tbz2", "tbz" -> extractTar(archive, destDir, progress) { BZip2CompressorInputStream(it, true) }
            "tar.xz", "txz" -> extractTar(archive, destDir, progress) { XZCompressorInputStream(it, true) }
            "gz" -> decompressSingle(archive, destDir, progress) { GzipCompressorInputStream(it, true) }
            "bz2" -> decompressSingle(archive, destDir, progress) { BZip2CompressorInputStream(it, true) }
            "xz" -> decompressSingle(archive, destDir, progress) { XZCompressorInputStream(it, true) }
            else -> throw IOException("Unsupported archive format")
        }
        progress("", 1f)
    }

    // ---- ZIP (zip4j: supports ZipCrypto + AES passwords) ----------------------------------

    private suspend fun extractZip(file: File, dest: File, password: String?, progress: ProgressListener) {
        val ctx = currentCoroutineContext()
        val destCanon = dest.canonicalPath
        ZipFile(file).use { zip ->
            if (!zip.isValidZipFile) throw IOException("Not a valid zip file")
            if (zip.isEncrypted) {
                if (password.isNullOrEmpty()) throw PasswordRequiredException()
                zip.setPassword(password.toCharArray())
            }
            val headers = zip.fileHeaders
            headers.forEachIndexed { i, header ->
                ctx.ensureActive()
                if ((i and 15) == 0) checkDiskSpace(dest)
                progress(header.fileName.substringAfterLast('/'), i.toFloat() / headers.size)
                safeResolve(dest, destCanon, header.fileName) // zip-slip guard
                try {
                    zip.extractFile(header, dest.absolutePath)
                } catch (e: ZipException) {
                    if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException()
                    throw e
                }
            }
        }
    }

    // ---- 7z ----------------------------------------------------------------------------------

    private suspend fun extract7z(file: File, dest: File, password: String?, progress: ProgressListener) {
        val ctx = currentCoroutineContext()
        val destCanon = dest.canonicalPath
        val builder = SevenZFile.builder().setFile(file)
        if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
        val archive = try {
            builder.get()
        } catch (e: org.apache.commons.compress.PasswordRequiredException) {
            throw PasswordRequiredException()
        }
        archive.use { sz ->
            val total = sz.entries.count().coerceAtLeast(1)
            var index = 0
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val entry = try {
                    sz.nextEntry
                } catch (e: org.apache.commons.compress.PasswordRequiredException) {
                    throw PasswordRequiredException()
                } ?: break
                ctx.ensureActive()
                if ((index and 15) == 0) checkDiskSpace(dest)
                progress(entry.name.substringAfterLast('/'), index++.toFloat() / total)
                val out = safeResolve(dest, destCanon, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile?.mkdirs()
                try {
                    out.outputStream().use { os ->
                        if (entry.hasStream()) {
                            while (true) {
                                val n = sz.read(buffer)
                                if (n < 0) break
                                os.write(buffer, 0, n)
                            }
                        }
                    }
                } catch (e: org.apache.commons.compress.PasswordRequiredException) {
                    throw PasswordRequiredException()
                } catch (e: IOException) {
                    if (!password.isNullOrEmpty()) throw WrongPasswordException()
                    throw e
                }
                if (entry.hasLastModifiedDate) out.setLastModified(entry.lastModifiedDate.time)
            }
        }
    }

    // ---- RAR (v1.5 – v4; RAR5 isn't supported by any pure-Java library) ------------------------

    private suspend fun extractRar(file: File, dest: File, password: String?, progress: ProgressListener) {
        val ctx = currentCoroutineContext()
        val destCanon = dest.canonicalPath
        val archive = try {
            Archive(file, password)
        } catch (e: UnsupportedRarV5Exception) {
            throw IOException("RAR5 archives aren't supported yet (only RAR4 and older)")
        }
        archive.use { rar ->
            if (rar.isEncrypted && password.isNullOrEmpty()) throw PasswordRequiredException()
            val headers = rar.fileHeaders
            headers.forEachIndexed { i, header ->
                ctx.ensureActive()
                if ((i and 15) == 0) checkDiskSpace(dest)
                val name = header.fileName.replace('\\', '/')
                progress(name.substringAfterLast('/'), i.toFloat() / headers.size)
                val out = safeResolve(dest, destCanon, name)
                if (header.isDirectory) {
                    out.mkdirs()
                } else {
                    if (header.isEncrypted && password.isNullOrEmpty()) throw PasswordRequiredException()
                    out.parentFile?.mkdirs()
                    try {
                        out.outputStream().use { rar.extractFile(header, it) }
                    } catch (e: Exception) {
                        if (header.isEncrypted) throw WrongPasswordException()
                        throw IOException(e.message ?: "Couldn't extract $name", e)
                    }
                }
            }
        }
    }

    // ---- tar / tar.gz / tar.bz2 / tar.xz ------------------------------------------------------

    private suspend fun extractTar(
        file: File,
        dest: File,
        progress: ProgressListener,
        wrap: (InputStream) -> InputStream,
    ) {
        val ctx = currentCoroutineContext()
        val destCanon = dest.canonicalPath
        val total = file.length().coerceAtLeast(1L)
        val counting = CountingInputStream(BufferedInputStream(file.inputStream(), 256 * 1024))
        TarArchiveInputStream(wrap(counting)).use { tar ->
            val buffer = ByteArray(128 * 1024)
            var entryIndex = 0
            while (true) {
                val entry = tar.nextEntry ?: break
                ctx.ensureActive()
                if ((entryIndex++ and 15) == 0) checkDiskSpace(dest)
                progress(entry.name.substringAfterLast('/'), counting.count.toFloat() / total)
                val out = safeResolve(dest, destCanon, entry.name)
                when {
                    entry.isDirectory -> out.mkdirs()
                    entry.isSymbolicLink || entry.isLink -> Unit // skip links: not supported on shared storage
                    else -> {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { os ->
                            while (true) {
                                val n = tar.read(buffer)
                                if (n < 0) break
                                os.write(buffer, 0, n)
                            }
                        }
                        out.setLastModified(entry.modTime.time)
                    }
                }
            }
        }
    }

    // ---- single-file .gz / .bz2 / .xz ----------------------------------------------------------

    private suspend fun decompressSingle(
        file: File,
        dest: File,
        progress: ProgressListener,
        wrap: (InputStream) -> InputStream,
    ) {
        val ctx = currentCoroutineContext()
        val total = file.length().coerceAtLeast(1L)
        val counting = CountingInputStream(BufferedInputStream(file.inputStream(), 256 * 1024))
        val out = FileOperations.uniqueTarget(dest, baseName(file))
        wrap(counting).use { input ->
            out.outputStream().use { os ->
                val buffer = ByteArray(128 * 1024)
                var sinceCheck = 0L
                while (true) {
                    ctx.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    os.write(buffer, 0, n)
                    sinceCheck += n
                    if (sinceCheck >= 4L * 1024L * 1024L) {
                        checkDiskSpace(dest)
                        sinceCheck = 0L
                    }
                    progress(out.name, counting.count.toFloat() / total)
                }
            }
        }
    }

    // ---- Peek / List entries & Extract single entry --------------------------------------------

    fun listEntries(archive: File, password: String? = null): List<ArchiveEntryInfo> {
        return when (FileTypes.archiveExtension(archive.name)) {
            "zip", "jar" -> ZipFile(archive).use { zip ->
                if (!zip.isValidZipFile) throw IOException("Not a valid zip file")
                zip.fileHeaders.map { h ->
                    ArchiveEntryInfo(h.fileName, h.uncompressedSize, h.isDirectory)
                }
            }
            "7z" -> {
                val builder = SevenZFile.builder().setFile(archive)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                val sz = try {
                    builder.get()
                } catch (e: org.apache.commons.compress.PasswordRequiredException) {
                    throw PasswordRequiredException()
                }
                sz.use { s ->
                    s.entries.map { e -> ArchiveEntryInfo(e.name, e.size, e.isDirectory) }.toList()
                }
            }
            "rar" -> {
                val rar = try {
                    Archive(archive, password)
                } catch (e: UnsupportedRarV5Exception) {
                    throw IOException("RAR5 archives aren't supported yet")
                }
                rar.use { r ->
                    r.fileHeaders.map { h ->
                        ArchiveEntryInfo(h.fileName.replace('\\', '/'), h.fullUnpackSize, h.isDirectory)
                    }
                }
            }
            "tar" -> listTar(archive) { it }
            "tar.gz", "tgz" -> listTar(archive) { GzipCompressorInputStream(it, true) }
            "tar.bz2", "tbz2", "tbz" -> listTar(archive) { BZip2CompressorInputStream(it, true) }
            "tar.xz", "txz" -> listTar(archive) { XZCompressorInputStream(it, true) }
            "gz", "bz2", "xz" -> listOf(ArchiveEntryInfo(baseName(archive), archive.length(), false))
            else -> throw IOException("Unsupported archive format")
        }
    }

    private fun listTar(file: File, wrap: (InputStream) -> InputStream): List<ArchiveEntryInfo> {
        val result = mutableListOf<ArchiveEntryInfo>()
        TarArchiveInputStream(wrap(BufferedInputStream(file.inputStream(), 128 * 1024))).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                result += ArchiveEntryInfo(e.name, e.size, e.isDirectory)
            }
        }
        return result
    }

    /** Extracts a single file entry from [archive] into [destDir] (flat, using its filename). */
    suspend fun extractEntry(archive: File, entryPath: String, destDir: File, password: String? = null): File {
        checkDiskSpace(destDir)
        val outName = entryPath.trimEnd('/').substringAfterLast('/')
        val outFile = FileOperations.uniqueTarget(destDir, outName)
        when (FileTypes.archiveExtension(archive.name)) {
            "zip", "jar" -> ZipFile(archive).use { zip ->
                if (zip.isEncrypted) {
                    if (password.isNullOrEmpty()) throw PasswordRequiredException()
                    zip.setPassword(password.toCharArray())
                }
                val header = zip.getFileHeader(entryPath) ?: throw IOException("Entry not found")
                try {
                    zip.getInputStream(header).use { input ->
                        outFile.outputStream().use { os -> input.copyTo(os, 128 * 1024) }
                    }
                } catch (e: ZipException) {
                    outFile.delete()
                    if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException()
                    throw e
                }
            }
            "7z" -> {
                val builder = SevenZFile.builder().setFile(archive)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sz ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val e = sz.nextEntry ?: throw IOException("Entry not found")
                        if (e.name == entryPath) {
                            outFile.outputStream().use { os ->
                                while (true) {
                                    val n = sz.read(buf)
                                    if (n < 0) break
                                    os.write(buf, 0, n)
                                }
                            }
                            break
                        }
                    }
                }
            }
            "rar" -> Archive(archive, password).use { rar ->
                val h = rar.fileHeaders.firstOrNull { it.fileName.replace('\\', '/') == entryPath }
                    ?: throw IOException("Entry not found")
                outFile.outputStream().use { os -> rar.extractFile(h, os) }
            }
            "tar", "tar.gz", "tgz", "tar.bz2", "tbz2", "tbz", "tar.xz", "txz" -> {
                val wrap: (InputStream) -> InputStream = when (FileTypes.archiveExtension(archive.name)) {
                    "tar.gz", "tgz" -> { it -> GzipCompressorInputStream(it, true) }
                    "tar.bz2", "tbz2", "tbz" -> { it -> BZip2CompressorInputStream(it, true) }
                    "tar.xz", "txz" -> { it -> XZCompressorInputStream(it, true) }
                    else -> { it -> it }
                }
                TarArchiveInputStream(wrap(BufferedInputStream(archive.inputStream(), 128 * 1024))).use { tar ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val e = tar.nextEntry ?: throw IOException("Entry not found")
                        if (e.name == entryPath) {
                            outFile.outputStream().use { os ->
                                while (true) {
                                    val n = tar.read(buf)
                                    if (n < 0) break
                                    os.write(buf, 0, n)
                                }
                            }
                            break
                        }
                    }
                }
            }
            else -> throw IOException("Use Extract here for single-file archives")
        }
        return outFile
    }

    // ---- Create .zip ---------------------------------------------------------------------------

    suspend fun compressToZip(sources: List<File>, target: File, progress: ProgressListener) {
        try {
            ZipFile(target).use { zip ->
                val params = ZipParameters()
                sources.forEachIndexed { i, src ->
                    currentCoroutineContext().ensureActive()
                    progress(src.name, i.toFloat() / sources.size)
                    if (src.isDirectory) zip.addFolder(src, params) else zip.addFile(src, params)
                }
            }
            progress("", 1f)
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
    }

    private const val MIN_FREE_BYTES = 100L * 1024L * 1024L // 100 MB safety floor against zip bombs

    private fun checkDiskSpace(dest: File) {
        val free = dest.usableSpace
        if (free in 1 until MIN_FREE_BYTES) {
            throw IOException("Stopped extraction: low storage space (<100 MB remaining)")
        }
    }

    private fun safeResolve(dest: File, destPath: String, entryName: String): File {
        val out = File(dest, entryName)
        val outPath = out.canonicalPath
        if (outPath != destPath && !outPath.startsWith(destPath + File.separator)) {
            throw IOException("Blocked unsafe path in archive: $entryName")
        }
        return out
    }

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
            private set

        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
        override fun skip(n: Long): Long = super.skip(n).also { count += it }
    }
}
