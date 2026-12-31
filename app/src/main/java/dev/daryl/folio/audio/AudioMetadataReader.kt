package dev.daryl.folio.audio

import android.media.MediaMetadataRetriever
import android.os.Build
import dev.daryl.folio.data.FileTypes
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

data class AudioTechnicalInfo(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long = 0L,
    val bitrateBps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitsPerSample: Int = 0,
    val channels: Int = 0,
    val formatLabel: String = "",
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
) {
    fun formatBadge(): String {
        val parts = ArrayList<String>(4)
        if (formatLabel.isNotBlank()) parts += formatLabel
        if (bitsPerSample > 0) parts += "${bitsPerSample}-bit"
        if (sampleRateHz > 0) {
            val khz = sampleRateHz / 1000.0
            val khzStr = if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz"
            else "%.1f kHz".format(Locale.US, khz)
            parts += khzStr
        }
        if (bitrateBps > 0) {
            parts += "${bitrateBps / 1000} kbps"
        }
        return parts.joinToString(" • ")
    }
}

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

data class TrackLyrics(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainText: String? = null,
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainText.isNullOrBlank()
}

/**
 * Pure-Kotlin audio tag, ReplayGain, technical-format, and lyrics (.lrc + embedded) reader.
 * Reads only small header sections so even multi-hundred-MB FLAC/WAV files parse in milliseconds.
 */
object AudioMetadataReader {

    private val RG_VALUE_REGEX = Regex("""([+-]?\d+(?:\.\d+)?)""")
    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun readInfo(file: File): AudioTechnicalInfo {
        val ext = FileTypes.extension(file.name).uppercase(Locale.ROOT)
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs = 0L
        var bitrateBps = 0
        var sampleRateHz = 0
        var bitsPerSample = 0
        var channels = 0

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
            durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrateBps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                sampleRateHz = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                bitsPerSample = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
            }
        } catch (_: Throwable) {
            // Fallback gracefully
        } finally {
            runCatching { mmr.release() }
        }

        var rgTrack: Float? = null
        var rgAlbum: Float? = null

        runCatching {
            when (ext) {
                "FLAC" -> {
                    val flac = readFlacMetadata(file)
                    if (flac.sampleRate > 0) sampleRateHz = flac.sampleRate
                    if (flac.bitsPerSample > 0) bitsPerSample = flac.bitsPerSample
                    if (flac.channels > 0) channels = flac.channels
                    rgTrack = flac.rgTrack
                    rgAlbum = flac.rgAlbum
                }
                "WAV" -> {
                    val wav = readWavHeader(file)
                    if (wav.sampleRate > 0) sampleRateHz = wav.sampleRate
                    if (wav.bitsPerSample > 0) bitsPerSample = wav.bitsPerSample
                    if (wav.channels > 0) channels = wav.channels
                }
                "MP3" -> {
                    val id3 = readId3v2Tags(file, wantLyrics = false)
                    rgTrack = id3.rgTrack
                    rgAlbum = id3.rgAlbum
                }
                "OGG", "OGA", "OPUS" -> {
                    val ogg = readOggVorbisComments(file, wantLyrics = false)
                    rgTrack = ogg.rgTrack
                    rgAlbum = ogg.rgAlbum
                }
            }
        }

        val formatLabel = when (ext) {
            "M4A", "MP4", "AAC" -> if (ext == "AAC") "AAC" else "M4A"
            "OGA" -> "OGG"
            else -> ext
        }

        return AudioTechnicalInfo(
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            bitrateBps = bitrateBps,
            sampleRateHz = sampleRateHz,
            bitsPerSample = bitsPerSample,
            channels = channels,
            formatLabel = formatLabel,
            replayGainTrackDb = rgTrack,
            replayGainAlbumDb = rgAlbum,
        )
    }

    fun readLyrics(file: File): TrackLyrics {
        // 1. Check adjacent .lrc file first (most common synced lyrics format)
        val parent = file.parentFile
        val base = file.nameWithoutExtension
        if (parent != null && base.isNotEmpty()) {
            val lrc = File(parent, "$base.lrc")
            if (lrc.isFile && lrc.length() in 1L..512_000L) {
                val raw = runCatching { lrc.readText(Charsets.UTF_8) }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    val parsed = parseLyricsText(raw)
                    if (!parsed.isEmpty) return parsed
                }
            }
        }

        // 2. Embedded lyrics in MP3 (ID3v2 USLT), FLAC/OGG Vorbis comments, or M4A/MP4 ©lyr
        val ext = FileTypes.extension(file.name).uppercase(Locale.ROOT)
        val embedded = runCatching {
            when (ext) {
                "MP3" -> readId3v2Tags(file, wantLyrics = true).lyrics
                "FLAC" -> readFlacMetadata(file, wantLyrics = true).lyrics
                "OGG", "OGA", "OPUS" -> readOggVorbisComments(file, wantLyrics = true).lyrics
                "M4A", "MP4" -> readMp4Lyrics(file)
                else -> null
            }
        }.getOrNull()

        return if (!embedded.isNullOrBlank()) parseLyricsText(embedded) else TrackLyrics()
    }

    fun parseLyricsText(raw: String): TrackLyrics {
        val synced = ArrayList<LyricLine>()
        val plain = StringBuilder()
        for (line in raw.lineSequence()) {
            val matches = LRC_TAG_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val text = line.replace(LRC_TAG_REGEX, "").trim()
                if (text.isNotEmpty()) {
                    for (m in matches) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val ms = when (fracRaw.length) {
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            3 -> fracRaw.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        synced += LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text)
                    }
                }
            } else {
                val trimmed = line.trim()
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    plain.append(line).append('\n')
                }
            }
        }
        return if (synced.size >= 2) {
            TrackLyrics(syncedLines = synced.sortedBy { it.timeMs })
        } else {
            val cleaned = plain.toString().trim().ifEmpty { raw.trim() }
            TrackLyrics(plainText = cleaned.takeIf { it.isNotEmpty() })
        }
    }

    private fun parseGainDb(value: String): Float? =
        RG_VALUE_REGEX.find(value)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(-18f, 18f)

    private data class FlacMeta(
        val sampleRate: Int = 0,
        val bitsPerSample: Int = 0,
        val channels: Int = 0,
        val rgTrack: Float? = null,
        val rgAlbum: Float? = null,
        val lyrics: String? = null,
    )

    private fun readFlacMetadata(file: File, wantLyrics: Boolean = false): FlacMeta {
        var sampleRate = 0
        var bits = 0
        var channels = 0
        var rgTrack: Float? = null
        var rgAlbum: Float? = null
        var lyrics: String? = null

        RandomAccessFile(file, "r").use { raf ->
            val magic = ByteArray(4)
            if (raf.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "fLaC") return FlacMeta()

            var lastBlock = false
            while (!lastBlock && raf.filePointer < minOf(raf.length(), 4L * 1024 * 1024)) {
                val header = ByteArray(4)
                if (raf.read(header) != 4) break
                lastBlock = (header[0].toInt() and 0x80) != 0
                val blockType = header[0].toInt() and 0x7F
                val blockLen = ((header[1].toInt() and 0xFF) shl 16) or
                    ((header[2].toInt() and 0xFF) shl 8) or
                    (header[3].toInt() and 0xFF)
                val nextPos = raf.filePointer + blockLen

                if (blockType == 0 && blockLen >= 18) { // STREAMINFO
                    val info = ByteArray(18)
                    raf.readFully(info)
                    // Bytes 10..13 contain 20-bit sampleRate, 3-bit (channels-1), 5-bit (bps-1)
                    val b10 = info[10].toInt() and 0xFF
                    val b11 = info[11].toInt() and 0xFF
                    val b12 = info[12].toInt() and 0xFF
                    val b13 = info[13].toInt() and 0xFF
                    sampleRate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                    channels = ((b12 ushr 1) and 0x07) + 1
                    bits = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
                } else if (blockType == 4 && blockLen in 8..512_000) { // VORBIS_COMMENT
                    val payload = ByteArray(blockLen)
                    raf.readFully(payload)
                    val parsed = parseVorbisCommentBlock(payload, wantLyrics)
                    rgTrack = parsed.rgTrack ?: rgTrack
                    rgAlbum = parsed.rgAlbum ?: rgAlbum
                    lyrics = parsed.lyrics ?: lyrics
                }
                raf.seek(nextPos)
            }
        }
        return FlacMeta(sampleRate, bits, channels, rgTrack, rgAlbum, lyrics)
    }

    private data class WavMeta(val sampleRate: Int = 0, val bitsPerSample: Int = 0, val channels: Int = 0)

    private fun readWavHeader(file: File): WavMeta {
        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(12)
            if (raf.read(hdr) != 12) return WavMeta()
            if (String(hdr, 0, 4, Charsets.US_ASCII) != "RIFF" || String(hdr, 8, 4, Charsets.US_ASCII) != "WAVE") {
                return WavMeta()
            }
            val chunkHdr = ByteArray(8)
            while (raf.filePointer < minOf(raf.length(), 64 * 1024L)) {
                if (raf.read(chunkHdr) != 8) break
                val id = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                if (id == "fmt " && size >= 16) {
                    val fmt = ByteArray(16)
                    raf.readFully(fmt)
                    val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                    bb.short // audioFormat
                    val ch = bb.short.toInt() and 0xFFFF
                    val sr = bb.int
                    bb.int // byteRate
                    bb.short // blockAlign
                    val bps = bb.short.toInt() and 0xFFFF
                    return WavMeta(sr, bps, ch)
                }
                raf.seek(raf.filePointer + size + (size and 1L))
            }
        }
        return WavMeta()
    }

    private data class TagExtras(val rgTrack: Float? = null, val rgAlbum: Float? = null, val lyrics: String? = null)

    private fun parseVorbisCommentBlock(bytes: ByteArray, wantLyrics: Boolean): TagExtras {
        var rgTrack: Float? = null
        var rgAlbum: Float? = null
        var lyrics: String? = null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bb.remaining() < 4) return TagExtras()
        val vendorLen = bb.int
        if (vendorLen < 0 || vendorLen > bb.remaining()) return TagExtras()
        bb.position(bb.position() + vendorLen)
        if (bb.remaining() < 4) return TagExtras()
        val count = bb.int.coerceIn(0, 500)
        for (i in 0 until count) {
            if (bb.remaining() < 4) break
            val len = bb.int
            if (len < 0 || len > bb.remaining()) break
            val str = ByteArray(len)
            bb.get(str)
            val entry = String(str, Charsets.UTF_8)
            val eq = entry.indexOf('=')
            if (eq <= 0) continue
            val key = entry.substring(0, eq).uppercase(Locale.ROOT)
            val value = entry.substring(eq + 1)
            when (key) {
                "REPLAYGAIN_TRACK_GAIN" -> rgTrack = parseGainDb(value)
                "REPLAYGAIN_ALBUM_GAIN" -> rgAlbum = parseGainDb(value)
                "LYRICS", "UNSYNCEDLYRICS" -> if (wantLyrics && lyrics == null) lyrics = value
            }
        }
        return TagExtras(rgTrack, rgAlbum, lyrics)
    }

    private fun readOggVorbisComments(file: File, wantLyrics: Boolean): TagExtras {
        // Scan first 64 KB for Vorbis comment packet (\x03vorbis) or OpusTags header
        val maxRead = minOf(file.length(), 64 * 1024L).toInt()
        if (maxRead < 32) return TagExtras()
        val data = ByteArray(maxRead)
        RandomAccessFile(file, "r").use { it.readFully(data) }
        val vorbisSig = byteArrayOf(0x03, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte())
        val opusSig = "OpusTags".toByteArray(Charsets.US_ASCII)

        fun findSig(sig: ByteArray): Int {
            outer@ for (i in 0..(data.size - sig.size)) {
                for (j in sig.indices) if (data[i + j] != sig[j]) continue@outer
                return i + sig.size
            }
            return -1
        }
        val offset = findSig(vorbisSig).takeIf { it >= 0 } ?: findSig(opusSig)
        if (offset < 0 || offset >= data.size) return TagExtras()
        return parseVorbisCommentBlock(data.copyOfRange(offset, data.size), wantLyrics)
    }

    private fun readId3v2Tags(file: File, wantLyrics: Boolean): TagExtras {
        var rgTrack: Float? = null
        var rgAlbum: Float? = null
        var lyrics: String? = null

        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(10)
            if (raf.read(hdr) != 10) return TagExtras()
            if (hdr[0] != 'I'.code.toByte() || hdr[1] != 'D'.code.toByte() || hdr[2] != '3'.code.toByte()) {
                return TagExtras()
            }
            val major = hdr[3].toInt() and 0xFF
            if (major < 3 || major > 4) return TagExtras()
            val tagSize = ((hdr[6].toInt() and 0x7F) shl 21) or
                ((hdr[7].toInt() and 0x7F) shl 14) or
                ((hdr[8].toInt() and 0x7F) shl 7) or
                (hdr[9].toInt() and 0x7F)
            val endPos = minOf(10L + tagSize, raf.length(), 1024L * 1024L)

            val frameHdr = ByteArray(10)
            while (raf.filePointer + 10 <= endPos) {
                if (raf.read(frameHdr) != 10) break
                if (frameHdr[0].toInt() == 0) break
                val id = String(frameHdr, 0, 4, Charsets.US_ASCII)
                val frameSize = if (major == 4) {
                    ((frameHdr[4].toInt() and 0x7F) shl 21) or
                        ((frameHdr[5].toInt() and 0x7F) shl 14) or
                        ((frameHdr[6].toInt() and 0x7F) shl 7) or
                        (frameHdr[7].toInt() and 0x7F)
                } else {
                    ByteBuffer.wrap(frameHdr, 4, 4).order(ByteOrder.BIG_ENDIAN).int
                }
                if (frameSize <= 0 || raf.filePointer + frameSize > endPos) break

                if (id == "TXXX" && frameSize <= 4096) {
                    val payload = ByteArray(frameSize)
                    raf.readFully(payload)
                    val (desc, value) = decodeId3TwoStrings(payload, skipPrefix = 0)
                    when (desc.uppercase(Locale.ROOT)) {
                        "REPLAYGAIN_TRACK_GAIN" -> rgTrack = parseGainDb(value)
                        "REPLAYGAIN_ALBUM_GAIN" -> rgAlbum = parseGainDb(value)
                    }
                } else if (wantLyrics && id == "USLT" && frameSize in 5..262_144 && lyrics == null) {
                    val payload = ByteArray(frameSize)
                    raf.readFully(payload)
                    // Byte 0: encoding, Bytes 1..3: language, then description + null + lyrics text
                    val (_, text) = decodeId3TwoStrings(payload, skipPrefix = 3)
                    if (text.isNotBlank()) lyrics = text
                } else {
                    raf.seek(raf.filePointer + frameSize)
                }
            }
        }
        return TagExtras(rgTrack, rgAlbum, lyrics)
    }

    private fun decodeId3TwoStrings(payload: ByteArray, skipPrefix: Int): Pair<String, String> {
        if (payload.size <= 1 + skipPrefix) return "" to ""
        val encoding = payload[0].toInt() and 0xFF
        val start = 1 + skipPrefix
        val isUtf16 = encoding == 1 || encoding == 2
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val sepIndex = if (isUtf16) {
            var idx = start
            var found = -1
            while (idx + 1 < payload.size) {
                if (payload[idx].toInt() == 0 && payload[idx + 1].toInt() == 0) {
                    found = idx
                    break
                }
                idx += 2
            }
            found
        } else {
            var found = -1
            for (idx in start until payload.size) {
                if (payload[idx].toInt() == 0) {
                    found = idx
                    break
                }
            }
            found
        }
        if (sepIndex < 0) {
            return "" to String(payload, start, payload.size - start, charset).trimEnd('\u0000')
        }
        val first = String(payload, start, sepIndex - start, charset).trimEnd('\u0000')
        val valStart = sepIndex + if (isUtf16) 2 else 1
        val second = if (valStart < payload.size) {
            String(payload, valStart, payload.size - valStart, charset).trimEnd('\u0000')
        } else ""
        return first to second
    }

    private fun readMp4Lyrics(file: File): String? {
        // Lightweight scan for ©lyr atom (0xA9, 'l', 'y', 'r') -> inner 'data' box
        val maxRead = minOf(file.length(), 512 * 1024L).toInt()
        if (maxRead < 32) return null
        val data = ByteArray(maxRead)
        RandomAccessFile(file, "r").use { it.readFully(data) }
        val sig = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        for (i in 4..(data.size - 20)) {
            if (data[i] == sig[0] && data[i + 1] == sig[1] && data[i + 2] == sig[2] && data[i + 3] == sig[3]) {
                val atomLen = ByteBuffer.wrap(data, i - 4, 4).order(ByteOrder.BIG_ENDIAN).int
                val dataPos = i + 4
                if (atomLen > 24 && dataPos + 16 < data.size &&
                    String(data, dataPos + 4, 4, Charsets.US_ASCII) == "data"
                ) {
                    val dataBoxLen = ByteBuffer.wrap(data, dataPos, 4).order(ByteOrder.BIG_ENDIAN).int
                    val textStart = dataPos + 16
                    val textLen = (dataBoxLen - 16).coerceAtMost(data.size - textStart)
                    if (textLen > 0) return String(data, textStart, textLen, Charsets.UTF_8).trim()
                }
            }
        }
        return null
    }
}
