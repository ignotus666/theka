package dev.daryl.folio

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.daryl.folio.ui.FileIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * Handles external "Open with Folio" intents for .apk files (e.g. from Warpinator),
 * resolves the incoming URI to a local file so our FileProvider can grant read access
 * to the system package installer, and launches installation without interrupting the main UI.
 */
class ApkInstallActivity : ComponentActivity() {

    private var pendingApk: File? = null

    private val unknownSourcesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingApk
        if (file != null && packageManager.canRequestPackageInstalls()) {
            FileIntents.installApk(this, file)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data ?: intent?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (uri == null) {
            finish()
            return
        }

        lifecycleScope.launch {
            val (file, error) = withContext(Dispatchers.IO) { resolveToLocalFile(uri) }
            if (file == null) {
                AlertDialog.Builder(this@ApkInstallActivity)
                    .setTitle("Couldn't read APK")
                    .setMessage("Error: ${error ?: "unknown"}\n\nURI:\n$uri")
                    .setPositiveButton("OK") { _, _ -> finish() }
                    .setOnCancelListener { finish() }
                    .show()
                return@launch
            }
            if (!packageManager.canRequestPackageInstalls()) {
                pendingApk = file
                Toast.makeText(
                    this@ApkInstallActivity,
                    "Allow Theka to install unknown apps",
                    Toast.LENGTH_LONG,
                ).show()
                unknownSourcesLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    )
                )
            } else {
                FileIntents.installApk(this@ApkInstallActivity, file)
                finish()
            }
        }
    }

    private fun resolveToLocalFile(uri: Uri): Pair<File?, String?> {
        // 1. Direct file:// URI
        if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) }
            if (f != null && f.isFile && f.canRead()) return f to null
        }

        val dir = File(cacheDir, "install_apks").apply {
            if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val target = File(dir, "incoming.apk")
        var lastError: String? = null

        // 2. Copy via ContentResolver.openInputStream
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output, bufferSize = 128 * 1024) }
            }?.let {
                if (target.length() > 0) return target to null
            }
        } catch (e: Throwable) {
            lastError = "${e.javaClass.simpleName}: ${e.message}"
        }

        // 3. Copy via ParcelFileDescriptor (some providers support openFileDescriptor better)
        try {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    target.outputStream().use { output -> input.copyTo(output, bufferSize = 128 * 1024) }
                }
                if (target.length() > 0) return target to null
            }
        } catch (e: Throwable) {
            if (lastError == null) lastError = "${e.javaClass.simpleName}: ${e.message}"
        }

        // 4. Fallback: resolve SAF document URI directly using All Files Access
        resolveDocumentUri(uri)?.let { f ->
            if (f.isFile && f.canRead()) return f to null
        }

        // 5. Fallback: query _data column
        runCatching {
            contentResolver.query(uri, arrayOf("_data"), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val path = c.getString(0)
                    val f = path?.let { File(it) }
                    if (f != null && f.isFile && f.canRead()) return f to null
                }
            }
        }

        return null to (lastError ?: "unreadable URI")
    }

    private fun resolveDocumentUri(uri: Uri): File? {
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            ?: uri.lastPathSegment
            ?: return null
        if (docId.startsWith("raw:")) {
            return File(docId.removePrefix("raw:"))
        }
        val parts = docId.split(":", limit = 2)
        if (parts.size != 2) return null
        val (volume, relPath) = parts
        val root = if (volume.equals("primary", ignoreCase = true)) {
            Environment.getExternalStorageDirectory()
        } else {
            File("/storage/$volume")
        }
        return File(root, relPath)
    }
}
