package dev.daryl.folio.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

data class TrashEntry(
    val id: String,
    val name: String,
    val originalPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val deletedAt: Long,
    val category: FileCategory,
    val trashFile: File,
)

/**
 * 30-day Recycle Bin stored in Cabinet's private storage (invisible to other apps & MediaStore).
 */
class TrashManager(private val context: Context) {

    private val trashDir: File get() = File(context.filesDir, "trash").apply { if (!exists()) mkdirs() }
    private val indexFile: File get() = File(trashDir, "index.json")

    fun listEntries(): List<TrashEntry> {
        purgeExpired()
        return readIndex().sortedByDescending { it.deletedAt }
    }

    private fun readIndex(): MutableList<TrashEntry> {
        if (!indexFile.isFile) return mutableListOf()
        val arr = runCatching { JSONArray(indexFile.readText()) }.getOrNull() ?: return mutableListOf()
        val list = mutableListOf<TrashEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val tf = File(trashDir, id)
            if (id.isEmpty() || !tf.exists()) continue
            list += TrashEntry(
                id = id,
                name = o.optString("name"),
                originalPath = o.optString("originalPath"),
                isDirectory = o.optBoolean("isDirectory"),
                size = o.optLong("size"),
                deletedAt = o.optLong("deletedAt"),
                category = runCatching { FileCategory.valueOf(o.optString("category")) }
                    .getOrDefault(FileCategory.OTHER),
                trashFile = tf,
            )
        }
        return list
    }

    private fun saveIndex(entries: List<TrashEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("originalPath", e.originalPath)
                    put("isDirectory", e.isDirectory)
                    put("size", e.size)
                    put("deletedAt", e.deletedAt)
                    put("category", e.category.name)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }

    fun purgeExpired() {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS)
        val entries = readIndex()
        val expired = entries.filter { it.deletedAt < cutoff }
        if (expired.isEmpty()) return
        expired.forEach { File(trashDir, it.id).deleteRecursively() }
        saveIndex(entries.filter { it.deletedAt >= cutoff })
    }

    suspend fun moveToTrash(files: List<File>, progress: ProgressListener): Int {
        val entries = readIndex()
        var moved = 0
        files.forEachIndexed { idx, file ->
            currentCoroutineContext().ensureActive()
            progress(file.name, idx.toFloat() / files.size)
            val id = UUID.randomUUID().toString()
            val dest = File(trashDir, id)
            val isDir = file.isDirectory
            val size = FileOperations.sizeOf(file)
            val cat = FileTypes.category(file, isDir)

            if (!file.renameTo(dest)) {
                copyRecursive(file, dest)
                if (!file.deleteRecursively()) {
                    dest.deleteRecursively()
                    throw IOException("Couldn't move \"${file.name}\" to Trash")
                }
            }
            entries += TrashEntry(
                id = id,
                name = file.name,
                originalPath = file.absolutePath,
                isDirectory = isDir,
                size = size,
                deletedAt = System.currentTimeMillis(),
                category = cat,
                trashFile = dest,
            )
            saveIndex(entries)
            moved++
        }
        progress("", 1f)
        return moved
    }

    suspend fun restore(toRestore: List<TrashEntry>, progress: ProgressListener): List<File> {
        val entries = readIndex()
        val restored = mutableListOf<File>()
        toRestore.forEachIndexed { idx, entry ->
            currentCoroutineContext().ensureActive()
            progress(entry.name, idx.toFloat() / toRestore.size)
            val stored = File(trashDir, entry.id)
            if (!stored.exists()) return@forEachIndexed
            val parent = File(entry.originalPath).parentFile?.apply { if (!exists()) mkdirs() }
                ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val target = FileOperations.uniqueTarget(parent, entry.name)
            if (!stored.renameTo(target)) {
                copyRecursive(stored, target)
                stored.deleteRecursively()
            }
            entries.removeAll { it.id == entry.id }
            saveIndex(entries)
            restored += target
        }
        progress("", 1f)
        return restored
    }

    fun deletePermanently(toDelete: List<TrashEntry>) {
        val ids = toDelete.map { it.id }.toSet()
        toDelete.forEach { File(trashDir, it.id).deleteRecursively() }
        saveIndex(readIndex().filterNot { it.id in ids })
    }

    fun emptyTrash() {
        trashDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun copyRecursive(src: File, dst: File) {
        if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) throw IOException("Couldn't create ${dst.name}")
            src.listFiles()?.forEach { copyRecursive(it, File(dst, it.name)) }
        } else {
            src.inputStream().use { input ->
                dst.outputStream().use { output -> input.copyTo(output, bufferSize = 128 * 1024) }
            }
            dst.setLastModified(src.lastModified())
        }
    }

    companion object {
        private const val RETENTION_DAYS = 30L
    }
}
