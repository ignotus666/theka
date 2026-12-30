package dev.daryl.folio.ui

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.PhotoEditorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FileIntents {

    private fun uriFor(context: Context, file: File): Uri {
        val privateDir = context.filesDir.canonicalPath
        val targetPath = file.canonicalPath
        if (targetPath == privateDir || targetPath.startsWith(privateDir + File.separator)) {
            throw SecurityException("Refusing to share private app storage")
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun installApk(context: Context, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                context,
                "Allow Theka to install unknown apps, then tap Install again",
                Toast.LENGTH_LONG,
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return
        }
        val uri = uriFor(context, file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

        // Target the system package installer directly so Android never loops back into Folio.
        val handlers = context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != context.packageName }
        val systemInstaller = handlers.firstOrNull {
            (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } ?: handlers.firstOrNull()
        if (systemInstaller != null) {
            intent.setClassName(systemInstaller.activityInfo.packageName, systemInstaller.activityInfo.name)
        }

        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No package installer found", Toast.LENGTH_SHORT).show()
        }
    }

    fun open(context: Context, file: File, chooser: Boolean = false) {
        val uri = uriFor(context, file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, FileTypes.mimeType(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        try {
            context.startActivity(if (chooser) Intent.createChooser(intent, "Open with") else intent)
        } catch (e: ActivityNotFoundException) {
            // Nothing handles this specific type; let the user pick from anything.
            try {
                val generic = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(generic, "Open with"))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun share(context: Context, files: List<File>) {
        val shareable = files.filter { it.isFile }
        if (shareable.isEmpty()) {
            Toast.makeText(context, "Folders can't be shared — compress them first", Toast.LENGTH_SHORT).show()
            return
        }
        val uris = shareable.map { uriFor(context, it) }
        val mimes = shareable.map { FileTypes.mimeType(it) }.distinct()
        val mime = if (mimes.size == 1) mimes[0] else "*/*"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.apply {
            type = mime
            clipData = ClipData.newUri(context.contentResolver, "files", uris[0]).also { clip ->
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    /**
     * Hands [file] directly to Google Lens (or another installed Lens/OCR app) via ACTION_SEND,
     * falling back to a chooser if no Lens activity is detected. Adds zero APK bloat.
     */
    fun openWithLens(context: Context, file: File) {
        val uri = try {
            uriFor(context, file)
        } catch (e: Throwable) {
            Toast.makeText(context, e.message ?: "Can't open this file in Lens", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = FileTypes.mimeType(file).takeIf { it.startsWith("image/") } ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val pm = context.packageManager
        val handlers = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val target = handlers.firstOrNull {
            it.activityInfo.packageName == "com.google.ar.lens"
        } ?: handlers.firstOrNull {
            it.activityInfo.packageName == "com.google.android.googlequicksearchbox" &&
                (it.activityInfo.name.contains("lens", ignoreCase = true) ||
                    it.loadLabel(pm).toString().contains("lens", ignoreCase = true))
        } ?: handlers.firstOrNull {
            it.activityInfo.packageName.contains("lens", ignoreCase = true) ||
                it.loadLabel(pm).toString().contains("lens", ignoreCase = true) ||
                it.loadLabel(pm).toString().contains("ocr", ignoreCase = true)
        }

        try {
            if (target != null) {
                intent.setClassName(target.activityInfo.packageName, target.activityInfo.name)
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "Google Lens / OCR"))
            }
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Google Lens isn't installed", Toast.LENGTH_SHORT).show()
        }
    }

    /** Launches Android's system wallpaper cropper / picker so the user can frame and apply [file]. */
    fun setAsWallpaper(context: Context, file: File) {
        val uri = try {
            uriFor(context, file)
        } catch (e: Throwable) {
            Toast.makeText(context, e.message ?: "Can't use this image as wallpaper", Toast.LENGTH_SHORT).show()
            return
        }
        val mime = FileTypes.mimeType(file).takeIf { it.startsWith("image/") } ?: "image/*"
        try {
            val wm = WallpaperManager.getInstance(context)
            val cropIntent = wm.getCropAndSetWallpaperIntent(uri).apply {
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(cropIntent)
            return
        } catch (_: Throwable) {
            // Fall through to generic ACTION_ATTACH_DATA chooser
        }
        try {
            val attach = Intent(Intent.ACTION_ATTACH_DATA).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                setDataAndType(uri, mime)
                putExtra("mimeType", mime)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(attach, "Set as wallpaper"))
        } catch (_: Throwable) {
            Toast.makeText(context, "No wallpaper picker found on this device", Toast.LENGTH_SHORT).show()
        }
    }

    /** Re-encodes [file] without any EXIF / GPS / camera metadata off the main thread and launches the Share sheet. */
    suspend fun shareWithoutExif(context: Context, file: File) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "clean_share").apply {
                    if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
                }
                val clean = File(dir, file.nameWithoutExtension.ifEmpty { "photo" } + "_clean.jpg")
                val bmp = PhotoEditorEngine.decodeBitmap(file, maxDim = 4096)
                try {
                    clean.outputStream().use { os -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, os) }
                } finally {
                    bmp.recycle()
                }
                clean
            }
        }
        result.onSuccess { clean ->
            share(context, listOf(clean))
        }.onFailure { e ->
            Toast.makeText(context, "Couldn't strip EXIF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Reads human-readable EXIF metadata (resolution, camera, date, exposure, GPS) from an image. */
    fun readExifSummary(file: File): List<Pair<String, String>> = runCatching {
        val exif = ExifInterface(file.absolutePath)
        buildList {
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            if (w > 0 && h > 0) add("Dimensions" to "$w × $h px")

            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
            val camera = when {
                model.startsWith(make, ignoreCase = true) -> model
                make.isNotEmpty() && model.isNotEmpty() -> "$make $model"
                else -> model.ifEmpty { make }
            }
            if (camera.isNotEmpty()) add("Camera" to camera)

            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { add("Taken" to it) }

            val exposureParts = buildList {
                exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { add("f/$it") }
                exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                    if (sec > 0 && sec < 1) add("1/${(1.0 / sec).toInt()}s") else add("${sec}s")
                }
                @Suppress("DEPRECATION")
                exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { add("ISO $it") }
            }
            if (exposureParts.isNotEmpty()) add("Exposure" to exposureParts.joinToString("  •  "))

            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            if (exif.getLatLong(latLong)) {
                add("Location (GPS)" to "%.5f, %.5f".format(latLong[0], latLong[1]))
            }
        }
    }.getOrDefault(emptyList())
}
