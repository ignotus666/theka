package dev.daryl.folio.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import java.io.File
import java.security.MessageDigest

/**
 * Wrapper passed to Coil so our fast local thumbnail fetcher + persistent disk cache handles it.
 */
data class LocalThumb(
    val file: File,
    val isVideo: Boolean,
    val lastModified: Long = file.lastModified(),
    val size: Long = file.length(),
    val isAudioArt: Boolean = false,
) {
    val cacheKey: String get() = "${file.absolutePath}|$lastModified|$size|${if (isAudioArt) "a" else if (isVideo) "v" else "i"}"
}

/**
 * QuickPic-style persistent thumbnail cache:
 * 1. Checks a lightweight disk cache of pre-scaled 360px JPEGs (~10 KB each) -> <2ms load.
 * 2. On miss, uses Android's ThumbnailUtils (which pulls embedded EXIF thumbnails or hardware
 *    ImageDecoder / video keyframe thumbnails) and writes the result to the disk cache.
 */
class LocalThumbnailFetcher(
    private val context: Context,
    private val data: LocalThumb,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val cacheDir = thumbCacheDir(context)
        val cachedFile = File(cacheDir, "${sha1(data.cacheKey)}.jpg")

        // 1. Fast path: already cached on disk as a tiny pre-scaled JPEG
        if (cachedFile.isFile && cachedFile.length() > 0) {
            val bmp = BitmapFactory.decodeFile(cachedFile.absolutePath)
            if (bmp != null) {
                val now = System.currentTimeMillis()
                if (now - cachedFile.lastModified() > LRU_TOUCH_INTERVAL_MS) {
                    cachedFile.setLastModified(now)
                }
                return DrawableResult(
                    drawable = BitmapDrawable(context.resources, bmp),
                    isSampled = true,
                    dataSource = DataSource.DISK,
                )
            }
        }

        // 2. Generate thumbnail via Android's fast native / EXIF / hardware decoder
        val bitmap = generateThumbnail(data.file, data.isVideo, data.isAudioArt) ?: return null

        // 3. Persist to disk cache atomically so future opens are instant
        runCatching {
            val tmp = File(cacheDir, "${cachedFile.name}.tmp")
            tmp.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (!tmp.renameTo(cachedFile)) tmp.delete()
        }

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private fun generateThumbnail(file: File, isVideo: Boolean, isAudioArt: Boolean): Bitmap? = runCatching {
        if (isAudioArt) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(file.absolutePath)
                val art = mmr.embeddedPicture ?: return null
                decodeSampledBytes(art, THUMB_PX)
            } finally {
                runCatching { mmr.release() }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val target = Size(THUMB_PX, THUMB_PX)
            if (isVideo) ThumbnailUtils.createVideoThumbnail(file, target, null)
            else ThumbnailUtils.createImageThumbnail(file, target, null)
        } else {
            if (isVideo) {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Video.Thumbnails.MINI_KIND)
            } else {
                decodeSampledBitmap(file, THUMB_PX)
            }
        }
    }.getOrNull()

    private fun decodeSampledBytes(bytes: ByteArray, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        while (maxDim / sample > reqSize * 2) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun decodeSampledBitmap(file: File, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        while (maxDim / sample > reqSize * 2) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    class Factory(private val context: Context) : Fetcher.Factory<LocalThumb> {
        override fun create(data: LocalThumb, options: Options, imageLoader: ImageLoader): Fetcher =
            LocalThumbnailFetcher(context, data)
    }

    companion object {
        private const val THUMB_PX = 360
        private const val MAX_CACHE_BYTES = 100L * 1024L * 1024L // 100 MB
        private const val LRU_TOUCH_INTERVAL_MS = 60L * 60L * 1000L // 1 hour

        fun thumbCacheDir(context: Context): File =
            File(context.cacheDir, "thumb_cache").apply { if (!exists()) mkdirs() }

        /** Trims the oldest thumbnails if the cache exceeds 100 MB. */
        fun trimCache(context: Context) {
            val dir = thumbCacheDir(context)
            val files = dir.listFiles() ?: return
            var total = 0L
            val entries = ArrayList<Triple<File, Long, Long>>(files.size)
            for (f in files) {
                val len = f.length()
                total += len
                entries.add(Triple(f, f.lastModified(), len))
            }
            if (total <= MAX_CACHE_BYTES) return
            entries.sortBy { it.second }
            val target = MAX_CACHE_BYTES * 8 / 10
            for ((f, _, len) in entries) {
                if (f.delete()) {
                    total -= len
                    if (total <= target) break
                }
            }
        }

        private fun sha1(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                sb.append(HEX[(b.toInt() shr 4) and 0xF])
                sb.append(HEX[b.toInt() and 0xF])
            }
            return sb.toString()
        }

        private const val HEX = "0123456789abcdef"
    }
}
