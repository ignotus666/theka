package dev.daryl.folio.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest

data class StorageReport(
    val largeFiles: List<FileItem>,
    val largestFolders: List<Pair<File, Long>>,
    val duplicateGroups: List<List<FileItem>>,
) {
    val reclaimableDuplicateBytes: Long
        get() = duplicateGroups.sumOf { group ->
            val first = group.firstOrNull()?.size ?: 0L
            first * (group.size - 1).coerceAtLeast(0)
        }
}

object StorageAnalyzer {

    private const val LARGE_FILE_THRESHOLD = 50L * 1024L * 1024L // 50 MB
    private const val MIN_DUPLICATE_SIZE = 100L * 1024L // 100 KB

    suspend fun analyze(roots: List<File>): StorageReport {
        val ctx = currentCoroutineContext()
        val largeFiles = mutableListOf<FileItem>()
        val folderSizes = HashMap<String, Long>()
        val bySize = HashMap<Long, MutableList<File>>()

        for (root in roots) {
            root.walkTopDown()
                .onEnter { dir ->
                    // Skip Android/data & hidden dot-folders for speed and safety
                    !dir.name.startsWith(".") &&
                        !(dir.name == "Android" && dir.parentFile == root)
                }
                .forEach { file ->
                    ctx.ensureActive()
                    if (file.isFile) {
                        val len = file.length()
                        if (len >= LARGE_FILE_THRESHOLD) {
                            largeFiles += FileItem.from(file, countChildren = false)
                        }
                        if (len >= MIN_DUPLICATE_SIZE) {
                            bySize.getOrPut(len) { mutableListOf() }.add(file)
                        }
                        // Attribute size to top-level folder under root
                        var cur: File? = file.parentFile
                        while (cur != null && cur.parentFile != null && cur.parentFile != root) {
                            cur = cur.parentFile
                        }
                        if (cur != null && cur != root) {
                            folderSizes[cur.absolutePath] = (folderSizes[cur.absolutePath] ?: 0L) + len
                        }
                    }
                }
        }

        // Confirm duplicates with fast partial hash (first 64 KB + last 64 KB + size)
        val duplicateGroups = mutableListOf<List<FileItem>>()
        val hashBuf = ByteArray(64 * 1024)
        val md = MessageDigest.getInstance("SHA-256")
        for ((len, candidates) in bySize) {
            if (candidates.size < 2) continue
            ctx.ensureActive()
            val byHash = HashMap<String, MutableList<FileItem>>()
            for (f in candidates) {
                val h = quickHash(f, len, md, hashBuf) ?: continue
                byHash.getOrPut(h) { mutableListOf() }.add(FileItem.from(f, countChildren = false))
            }
            byHash.values.filter { it.size >= 2 }.forEach { group ->
                duplicateGroups += group.sortedBy { it.lastModified }
            }
        }

        return StorageReport(
            largeFiles = largeFiles.sortedByDescending { it.size }.take(100),
            largestFolders = folderSizes.entries
                .sortedByDescending { it.value }
                .take(12)
                .map { File(it.key) to it.value },
            duplicateGroups = duplicateGroups.sortedByDescending { (it.firstOrNull()?.size ?: 0L) * (it.size - 1) }.take(50),
        )
    }

    private fun quickHash(file: File, len: Long, md: MessageDigest, buf: ByteArray): String? = runCatching {
        md.reset()
        java.io.RandomAccessFile(file, "r").use { raf ->
            val n1 = raf.read(buf)
            if (n1 > 0) md.update(buf, 0, n1)
            if (len > buf.size) {
                raf.seek((len - buf.size).coerceAtLeast(0L))
                val n2 = raf.read(buf)
                if (n2 > 0) md.update(buf, 0, n2)
            }
        }
        val digest = md.digest()
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(HEX[(b.toInt() ushr 4) and 0xF])
            sb.append(HEX[b.toInt() and 0xF])
        }
        sb.toString()
    }.getOrNull()

    private const val HEX = "0123456789abcdef"
}
