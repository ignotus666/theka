package dev.daryl.folio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

/**
 * System Share Sheet target ("Wi-Fi Transfer" with Wi-Fi icon).
 * Accepts ACTION_SEND and ACTION_SEND_MULTIPLE from Theka or any other app,
 * resolves local files zero-copy (or copies external content:// URIs to cache),
 * and launches MainActivity directly into the Wi-Fi Transfer screen.
 */
class WifiShareActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = extractUris(intent)
        if (uris.isEmpty()) {
            finish()
            return
        }
        val paths = ArrayList<String>()
        for (uri in uris) {
            resolveToFile(uri)?.let { f ->
                if (f.exists()) paths.add(f.absolutePath)
            }
        }
        if (paths.isNotEmpty()) {
            val main = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putStringArrayListExtra(MainActivity.EXTRA_WIFI_SHARE_PATHS, paths)
            }
            startActivity(main)
        }
        finish()
    }

    private fun extractUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(u)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty()
            }
            else -> emptyList()
        }
    }

    private fun resolveToFile(uri: Uri): File? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it) }
        }
        // Zero-copy resolution for Theka's own FileProvider URIs
        if (uri.authority == "$packageName.fileprovider") {
            val rawPath = uri.path ?: return null
            return when {
                rawPath.startsWith("/root/") -> File("/" + rawPath.removePrefix("/root/"))
                rawPath.startsWith("/external/") -> File(Environment.getExternalStorageDirectory(), rawPath.removePrefix("/external/"))
                rawPath.startsWith("/cache/") -> File(cacheDir, rawPath.removePrefix("/cache/"))
                else -> null
            }
        }
        // Fallback: copy external app content:// URI into cache so WifiTransferServer can serve it
        return runCatching {
            val dir = File(cacheDir, "wifi_share_incoming").apply { mkdirs() }
            val name = queryDisplayName(uri) ?: "shared_${System.currentTimeMillis()}"
            val safeName = name.replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val out = File(dir, safeName)
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(out).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        fos.write(buf, 0, n)
                    }
                }
            }
            out.takeIf { it.isFile }
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
