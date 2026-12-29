package dev.daryl.folio.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File

data class StorageVolumeInfo(
    val name: String,
    val root: File,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val isUsb: Boolean,
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedBytes get() = totalBytes - freeBytes
    val usedFraction get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

object StorageVolumes {

    fun list(context: Context): List<StorageVolumeInfo> {
        val sm = context.getSystemService(StorageManager::class.java)
        val result = linkedMapOf<String, StorageVolumeInfo>()

        // Candidate roots: on API 30+ the volume tells us its directory; on older releases we
        // derive the roots from the per-app external dirs (".../Android/data/<pkg>/files").
        val roots: List<File> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sm.storageVolumes.mapNotNull { it.directory }
        } else {
            context.getExternalFilesDirs(null).filterNotNull().mapNotNull { dir ->
                val path = dir.absolutePath
                val idx = path.indexOf("/Android/data/")
                if (idx > 0) File(path.substring(0, idx)) else null
            }
        }

        for (root in roots) {
            val volume = sm.getStorageVolume(root) ?: continue
            val state = volume.state
            if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
            val stat = runCatching { StatFs(root.absolutePath) }.getOrNull() ?: continue
            val description = volume.getDescription(context) ?: root.name
            val isUsb = volume.isRemovable && description.contains("usb", ignoreCase = true)
            result[root.absolutePath] = StorageVolumeInfo(
                name = if (volume.isPrimary) "Internal storage" else description,
                root = root,
                isPrimary = volume.isPrimary,
                isRemovable = volume.isRemovable,
                isUsb = isUsb,
                totalBytes = stat.totalBytes,
                freeBytes = stat.availableBytes,
            )
        }

        if (result.isEmpty()) {
            val root = Environment.getExternalStorageDirectory()
            val stat = StatFs(root.absolutePath)
            result[root.absolutePath] = StorageVolumeInfo(
                "Internal storage", root, true, false, false, stat.totalBytes, stat.availableBytes
            )
        }
        return result.values.sortedBy { !it.isPrimary }
    }

    /** Which volume a file lives on (longest matching root). */
    fun volumeFor(file: File, volumes: List<StorageVolumeInfo>): StorageVolumeInfo? {
        val path = file.absolutePath
        return volumes
            .filter { path == it.root.absolutePath || path.startsWith(it.root.absolutePath + "/") }
            .maxByOrNull { it.root.absolutePath.length }
    }
}
