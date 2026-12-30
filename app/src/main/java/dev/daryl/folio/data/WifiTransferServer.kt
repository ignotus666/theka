package dev.daryl.folio.data

import android.content.Context
import android.net.wifi.WifiManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class TransferEvent(
    val message: String,
    val isUpload: Boolean,
    val file: File? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

data class PendingUpload(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val decision: CompletableFuture<Boolean>,
)

data class SharedFileEntry(
    val id: String,
    val file: File,
)

private class ActiveDownload(
    val entryId: String,
    val totalBytes: Long,
    val sentBytes: AtomicLong = AtomicLong(0L),
    val startedAtMs: Long = System.currentTimeMillis(),
    @Volatile var prevSampleBytes: Long = sentBytes.get(),
    @Volatile var prevSampleMs: Long = startedAtMs,
    @Volatile var currentBps: Long = 0L,
)

/**
 * Lightweight, 100% local Wi-Fi file transfer server + `theka.local` mDNS responder.
 * - Serves a clean responsive web UI for downloading shared files (individually or as a live ZIP)
 *   and drag-and-drop uploading files from any PC/phone browser directly to [uploadDir].
 * - Zero external dependencies; never touches Safe Vault or files outside [sharedFiles].
 */
class WifiTransferServer(
    private val context: Context,
    initialFiles: List<File>,
    @Volatile var uploadDir: File,
    @Volatile var pinEnabled: Boolean = false,
    @Volatile var pinCode: String = "%04d".format((1000..9999).random()),
    private val onPendingUpload: (PendingUpload) -> Unit,
    private val onEvent: (TransferEvent) -> Unit,
    private val onFileReceived: (File) -> Unit,
    private val onSharedChanged: (List<File>) -> Unit = {},
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var mdnsResponder: MdnsResponder? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val pool = Executors.newCachedThreadPool()
    private val approvedTokens = ConcurrentHashMap.newKeySet<String>()
    private val pendingUploads = ConcurrentHashMap<String, PendingUpload>()
    private val activeDownloads = ConcurrentHashMap<String, ActiveDownload>()
    private val activeTransferCount = AtomicInteger(0)

    private fun beginBulkTransfer() {
        if (activeTransferCount.getAndIncrement() == 0) {
            // Pause multicast reception during bulk transfer so the Wi-Fi chip keeps hardware
            // packet filtering & full 802.11ac/ax A-MPDU frame aggregation active.
            mdnsResponder?.setPaused(true)
        }
    }

    private fun endBulkTransfer() {
        if (activeTransferCount.decrementAndGet() <= 0) {
            activeTransferCount.set(0)
            if (running.get()) mdnsResponder?.setPaused(false)
        }
    }

    /** Mutable thread-safe list of shared files with stable IDs so removing an item never shifts URLs. */
    private val sharedEntries = CopyOnWriteArrayList<SharedFileEntry>(
        expandFiles(context, initialFiles).mapIndexed { i, f -> SharedFileEntry("f$i", f) }
    )
    private val nextEntryId = AtomicInteger(sharedEntries.size)
    private val listRevision = AtomicLong(1L)

    val sharedFiles: List<File>
        get() = sharedEntries.map { it.file }

    fun sharedList(): List<SharedFileEntry> = sharedEntries.toList()

    fun addSharedFiles(files: List<File>) {
        val existing = sharedEntries.mapTo(HashSet()) { it.file.absolutePath }
        val expanded = expandFiles(context, files).filter { existing.add(it.absolutePath) }
        if (expanded.isEmpty()) return
        expanded.forEach { f ->
            sharedEntries.add(SharedFileEntry("f${nextEntryId.getAndIncrement()}", f))
        }
        listRevision.incrementAndGet()
        onSharedChanged(sharedFiles)
    }

    fun notifyUploadDirChanged() {
        listRevision.incrementAndGet()
    }

    fun removeShared(id: String): Boolean {
        val removed = sharedEntries.removeIf { it.id == id }
        if (removed) {
            listRevision.incrementAndGet()
            onSharedChanged(sharedFiles)
        }
        return removed
    }

    var port: Int = 8080
        private set

    var localIp: String? = null
        private set

    val mdnsHostname: String = "theka.local"

    val ipUrl: String?
        get() = localIp?.let { "http://$it:$port" }

    val friendlyUrl: String
        get() = "http://$mdnsHostname:$port"

    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        val ip = findLocalIpv4()
        localIp = ip

        // Bind to 8080 or the first free port in 8080..8099, requesting max kernel TCP receive buffer
        var bound: ServerSocket? = null
        for (candidate in 8080..8099) {
            try {
                bound = ServerSocket().apply {
                    reuseAddress = true
                    runCatching { receiveBufferSize = 4 * 1024 * 1024 }
                    bind(InetSocketAddress(candidate))
                }
                port = candidate
                break
            } catch (_: IOException) {
            }
        }
        if (bound == null) {
            running.set(false)
            return false
        }
        serverSocket = bound

        // Keep Wi-Fi radio in high-performance mode (prevents 802.11 PSM throttling)
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "theka_wifi_high_perf")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        // Start tiny mDNS responder for theka.local
        if (ip != null) {
            mdnsResponder = MdnsResponder(context, mdnsHostname, ip).also { it.start() }
        }

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = bound.accept()
                    pool.execute { handleClient(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "ThekaWifiAccept").apply {
            isDaemon = true
            start()
        }
        return true
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        sharedEntries.clear()
        listRevision.incrementAndGet()
        activeDownloads.clear()
        pendingUploads.values.forEach { it.decision.complete(false) }
        pendingUploads.clear()
        approvedTokens.clear()
        runCatching {
            val dir = File(context.cacheDir, "wifi_share_incoming")
            if (dir.isDirectory) dir.listFiles()?.forEach { it.delete() }
        }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
        runCatching { mdnsResponder?.stop() }
        mdnsResponder = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        pool.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 30_000
                // Request max kernel TCP send/receive buffers (kernel clamps to wmem_max/rmem_max)
                runCatching {
                    s.sendBufferSize = 4 * 1024 * 1024
                    s.receiveBufferSize = 4 * 1024 * 1024
                }
                val input = BufferedInputStream(s.getInputStream(), 64 * 1024)
                val output = s.getOutputStream()

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawTarget = parts[1]
                val path = rawTarget.substringBefore('?')
                val query = rawTarget.substringAfter('?', "")

                val headers = HashMap<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                // Auth check when PIN is enabled
                if (pinEnabled) {
                    if (path == "/auth" && method == "POST") {
                        val len = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1024) ?: 0
                        val body = ByteArray(len)
                        if (len > 0) readFully(input, body)
                        val submitted = parseQueryParam(String(body, Charsets.UTF_8), "pin")?.trim()
                        if (submitted == pinCode) {
                            val resp = "HTTP/1.1 303 See Other\r\nLocation: /\r\nSet-Cookie: theka_pin=$pinCode; Path=/; HttpOnly; SameSite=Lax\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            output.write(resp.toByteArray(Charsets.UTF_8))
                            output.flush()
                        } else {
                            sendHtml(output, buildPinPage(error = true))
                        }
                        return
                    }
                    val cookiePin = parseCookie(headers["cookie"], "theka_pin")
                    val queryPin = parseQueryParam(query, "pin")
                    if (cookiePin != pinCode && queryPin != pinCode) {
                        if (method == "GET" && (path == "/" || path.isEmpty())) {
                            sendHtml(output, buildPinPage(error = false))
                        } else {
                            sendPlain(output, 401, "Unauthorized")
                        }
                        return
                    }
                }

                when {
                    method == "GET" && (path == "/" || path.isEmpty()) -> {
                        sendHtml(output, buildMainPage())
                    }
                    method == "GET" && path == "/events" -> {
                        // Single persistent Server-Sent Events stream (1 update every 1.2s)
                        s.soTimeout = 0
                        streamProgressEvents(output)
                    }
                    method == "GET" && path == "/progress" -> {
                        sendJson(output, buildProgressJson())
                    }
                    method == "POST" && path == "/remove" -> {
                        val id = parseQueryParam(query, "id")
                        if (id != null && removeShared(id)) {
                            sendPlain(output, 200, "OK")
                        } else {
                            sendPlain(output, 404, "Not found")
                        }
                    }
                    method == "GET" && path.startsWith("/download/") -> {
                        val id = path.removePrefix("/download/").substringBefore('/')
                        val entry = sharedEntries.firstOrNull { it.id == id }
                        val file = entry?.file
                        if (entry == null || file == null || !file.isFile) {
                            sendPlain(output, 404, "File not found")
                        } else {
                            val range = headers["range"]
                            sendFile(output, entry, range)
                            if (range.isNullOrBlank() || range.startsWith("bytes=0-")) {
                                onEvent(TransferEvent("Sent ${file.name}", isUpload = false))
                            }
                        }
                    }
                    method == "GET" && path == "/download-all.zip" -> {
                        val list = sharedFiles
                        val token = parseQueryParam(query, "t")
                        if (list.isEmpty() || token.isNullOrBlank()) {
                            // Never trigger an unexpected ZIP download when refreshing a stale /download-all.zip tab
                            val redirect = "HTTP/1.1 302 Found\r\nLocation: /\r\nCache-Control: no-store\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            output.write(redirect.toByteArray(Charsets.UTF_8))
                            output.flush()
                        } else {
                            sendZip(output, list)
                            onEvent(TransferEvent("Sent ${list.size} files (ZIP)", isUpload = false))
                        }
                    }
                    method == "GET" && path == "/request-upload" -> {
                        val rawName = parseQueryParam(query, "name")?.let {
                            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                        } ?: "file"
                        val safeName = sanitizeFilename(rawName)
                        val resolvedName = nextUniqueUploadTarget(uploadDir, safeName).name
                        val sizeBytes = parseQueryParam(query, "size")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val token = UUID.randomUUID().toString()
                        val future = CompletableFuture<Boolean>()
                        val req = PendingUpload(token, resolvedName, sizeBytes, future)
                        pendingUploads[token] = req
                        onPendingUpload(req)
                        val accepted = runCatching { future.get(60, TimeUnit.SECONDS) }.getOrDefault(false)
                        pendingUploads.remove(token)
                        if (accepted && running.get()) {
                            approvedTokens.add(token)
                            sendPlain(output, 200, token)
                        } else {
                            sendPlain(output, 403, "Declined")
                        }
                    }
                    method == "PUT" && path == "/upload" -> {
                        val token = parseQueryParam(query, "token")
                        if (token == null || !approvedTokens.remove(token)) {
                            sendPlain(output, 403, "Upload not approved")
                            return
                        }
                        val contentLen = headers["content-length"]?.toLongOrNull() ?: -1L
                        val rawName = headers["x-filename"]?.let {
                            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                        } ?: "upload_${System.currentTimeMillis()}"
                        val safeName = sanitizeFilename(rawName)
                        if (contentLen < 0L) {
                            sendPlain(output, 411, "Content-Length required")
                            return
                        }
                        if (!uploadDir.exists()) uploadDir.mkdirs()
                        val target = nextUniqueUploadTarget(uploadDir, safeName)
                        beginBulkTransfer()
                        try {
                            BufferedOutputStream(FileOutputStream(target), 256 * 1024).use { bos ->
                                val buf = ByteArray(64 * 1024)
                                var remaining = contentLen
                                while (remaining > 0) {
                                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                    val n = input.read(buf, 0, toRead)
                                    if (n <= 0) break
                                    bos.write(buf, 0, n)
                                    remaining -= n
                                }
                                bos.flush()
                            }
                            onFileReceived(target)
                            onEvent(TransferEvent("Received ${target.name}", isUpload = true, file = target))
                            sendPlain(output, 200, target.name)
                        } catch (e: Throwable) {
                            target.delete()
                            runCatching { sendPlain(output, 500, "Upload failed: ${e.message}") }
                        } finally {
                            endBulkTransfer()
                        }
                    }
                    else -> sendPlain(output, 404, "Not found")
                }
            }
        } catch (_: Throwable) {
            // Client cancelled or disconnected mid-transfer — never crash the app
        }
    }

    private fun sendHtml(out: OutputStream, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendPlain(out: OutputStream, code: Int, text: String) {
        val reason = when (code) {
            200 -> "OK"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            411 -> "Length Required"
            else -> "Error"
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendJson(out: OutputStream, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun buildProgressJson(): String {
        val now = System.currentTimeMillis()
        return activeDownloads.values.joinToString(",", "[", "]") { d ->
            val sent = d.sentBytes.get()
            val dt = now - d.prevSampleMs
            val bps = if (dt >= 350L) {
                val delta = (sent - d.prevSampleBytes).coerceAtLeast(0L)
                val inst = (delta * 1000L) / dt
                val smoothed = if (d.currentBps > 0L) (d.currentBps * 3L + inst * 7L) / 10L else inst
                d.prevSampleBytes = sent
                d.prevSampleMs = now
                d.currentBps = smoothed
                smoothed
            } else if (d.currentBps > 0L) {
                d.currentBps
            } else {
                val elapsed = (now - d.startedAtMs).coerceAtLeast(100L)
                (sent * 1000L) / elapsed
            }
            """{"id":"${d.entryId}","sent":$sent,"total":${d.totalBytes},"bps":$bps}"""
        }
    }

    private fun buildFilesJson(): String {
        val entries = sharedEntries.toList()
        val arr = entries.joinToString(",", "[", "]") { e ->
            val len = e.file.length()
            """{"id":"${e.id}","name":"${escapeJson(e.file.name)}","size":"${escapeJson(formatBytes(len))}","bytes":$len}"""
        }
        val dest = escapeJson(uploadDir.name.ifEmpty { "Storage" })
        return """{"uiVer":$UI_VERSION,"dest":"$dest","files":$arr}"""
    }

    private fun streamProgressEvents(out: OutputStream) {
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\nConnection: keep-alive\r\nX-Accel-Buffering: no\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.flush()
        var lastRev = -1L
        var hadActive = false
        var ticksSincePing = 0
        while (running.get()) {
            val curRev = listRevision.get()
            if (curRev != lastRev) {
                lastRev = curRev
                val payload = buildFilesJson()
                out.write("event: files\ndata: $payload\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                ticksSincePing = 0
            }
            val empty = activeDownloads.isEmpty()
            if (!empty || hadActive) {
                val json = buildProgressJson()
                out.write("data: $json\n\n".toByteArray(Charsets.UTF_8))
                out.flush()
                hadActive = !empty
                ticksSincePing = 0
            } else {
                ticksSincePing++
                if (ticksSincePing >= 12) {
                    out.write(": ping\n\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                    ticksSincePing = 0
                }
            }
            Thread.sleep(1200)
        }
    }

    private fun sendFile(out: OutputStream, entry: SharedFileEntry, rangeHeader: String?) {
        val file = entry.file
        val mime = FileTypes.mimeType(file)
        val encoded = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        val asciiFallback = file.name.replace(NON_ASCII_REGEX, "_").replace("\"", "_")
        val fileLen = file.length()

        // Support HTTP Range requests (pause/resume & multi-connection downloaders)
        var startOffset = 0L
        var endOffset = (fileLen - 1).coerceAtLeast(0L)
        var partial = false
        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && fileLen > 0) {
            val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash >= 0) {
                val sPart = spec.substring(0, dash).trim().toLongOrNull()
                val ePart = spec.substring(dash + 1).trim().toLongOrNull()
                if (sPart != null && sPart in 0 until fileLen) {
                    startOffset = sPart
                    endOffset = (ePart ?: (fileLen - 1)).coerceIn(startOffset, fileLen - 1)
                    partial = true
                }
            }
        }
        val sendLen = if (fileLen == 0L) 0L else (endOffset - startOffset + 1)

        val header = buildString {
            if (partial) {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Range: bytes $startOffset-$endOffset/$fileLen\r\n")
            } else {
                append("HTTP/1.1 200 OK\r\n")
            }
            append("Content-Type: $mime\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: $sendLen\r\n")
            append("Content-Disposition: attachment; filename=\"$asciiFallback\"; filename*=UTF-8''$encoded\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.flush()

        val dlKey = "${entry.id}_${System.nanoTime()}"
        val active = if (!partial) ActiveDownload(entry.id, fileLen, AtomicLong(startOffset)) else null
        if (active != null) activeDownloads[dlKey] = active
        beginBulkTransfer()
        try {
            if (sendLen > 0L) {
                FileInputStream(file).use { fis ->
                    if (startOffset > 0L) {
                        fis.channel.position(startOffset)
                    }
                    val buf = ByteArray(256 * 1024)
                    var remaining = sendLen
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val n = fis.read(buf, 0, toRead)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        remaining -= n
                        active?.sentBytes?.addAndGet(n.toLong())
                    }
                }
            }
            out.flush()
        } finally {
            endBulkTransfer()
            if (active != null) activeDownloads.remove(dlKey)
        }
    }

    private fun sendZip(out: OutputStream, files: List<File>) {
        val header = "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"Theka_files.zip\"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        val usedNames = HashSet<String>()
        ZipOutputStream(BufferedOutputStream(out, 64 * 1024)).use { zos ->
            zos.setLevel(1) // fast streaming compression
            val buf = ByteArray(64 * 1024)
            for (f in files) {
                if (!f.isFile || !f.canRead()) continue
                var entryName = f.name
                var k = 1
                while (!usedNames.add(entryName)) {
                    val dot = f.name.lastIndexOf('.')
                    entryName = if (dot > 0) "${f.name.substring(0, dot)} ($k)${f.name.substring(dot)}" else "${f.name} ($k)"
                    k++
                }
                zos.putNextEntry(ZipEntry(entryName))
                f.inputStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        zos.write(buf, 0, n)
                    }
                }
                zos.closeEntry()
            }
        }
    }

    private fun buildPinPage(error: Boolean): String = """<!doctype html>
<html lang="en-GB"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Theka Wi-Fi Transfer</title>
<style>
body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#0f1216;color:#f1f5f9;font-family:system-ui,-apple-system,sans-serif;padding:20px;box-sizing:border-box}
.card{width:100%;max-width:340px;background:#181c22;border:1px solid #2a303a;border-radius:18px;padding:28px;text-align:center}
h1{margin:0 0 8px;font-size:20px}p{margin:0 0 20px;color:#94a3b8;font-size:14px}
input{width:100%;box-sizing:border-box;padding:14px;font-size:24px;letter-spacing:8px;text-align:center;border-radius:12px;border:1px solid #334155;background:#0f1216;color:#fff;margin-bottom:14px}
button{width:100%;padding:13px;border:0;border-radius:12px;background:#3b82f6;color:#fff;font-size:15px;font-weight:600;cursor:pointer}
.err{color:#f87171;font-size:13px;margin-bottom:12px}
</style></head><body>
<div class="card">
<h1>Theka</h1>
<p>Enter the 4-digit PIN shown on your phone</p>
${if (error) "<div class='err'>Incorrect PIN — please try again</div>" else ""}
<form method="POST" action="/auth">
<input name="pin" type="tel" inputmode="numeric" maxlength="4" autofocus autocomplete="off" placeholder="••••">
<button type="submit">Unlock</button>
</form></div></body></html>"""

    private fun buildMainPage(): String {
        val entries = sharedEntries.toList()
        val filesHtml = if (entries.isEmpty()) {
            "<p class='muted' id='emptyMsg'>No files selected for download. You can still upload files to your phone below.</p>"
        } else {
            val rows = entries.joinToString("") { e ->
                val name = escapeHtml(e.file.name)
                val jsName = escapeHtml(escapeJson(e.file.name))
                val len = e.file.length()
                val size = formatBytes(len)
                "<div class='row-wrap' id='row-${e.id}'><div class='row'><div class='meta'><div class='name'>$name</div><div class='size'>$size <span class='dl-stat' id='stat-${e.id}'></span></div></div><button type='button' class='btn' id='btn-${e.id}' onclick=\"triggerDownload('${e.id}','$jsName',$len)\">Download</button><button type='button' class='rm' title='Remove' onclick=\"removeItem('${e.id}')\">×</button></div><div class='bar dl-bar' id='bar-${e.id}' style='display:none'><div></div></div></div>"
            }
            val zipBtn = if (entries.size > 1) {
                "<button type='button' class='btn primary zip' id='zipBtn' onclick='triggerZipDownload()'>Download all (${entries.size}) as ZIP</button>"
            } else ""
            "$zipBtn<div class='list' id='fileList'>$rows</div>"
        }

        val destName = escapeHtml(uploadDir.name.ifEmpty { "Storage" })
        return """<!doctype html>
<html lang="en-GB"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Theka Wi-Fi Transfer</title>
<style>
body{margin:0;background:#0f1216;color:#f1f5f9;font-family:system-ui,-apple-system,sans-serif;padding:24px 16px 48px}
.wrap{max-width:680px;margin:0 auto}
header{display:flex;align-items:center;justify-content:space-between;margin-bottom:20px}
h1{margin:0;font-size:22px}.badge{background:#1e293b;color:#38bdf8;font-size:12px;padding:4px 10px;border-radius:99px}
.card{background:#181c22;border:1px solid #262c36;border-radius:16px;padding:18px;margin-bottom:18px}
h2{margin:0 0 12px;font-size:16px;color:#cbd5e1}
.list{display:flex;flex-direction:column;gap:8px}
.row-wrap{background:#111419;border-radius:12px;padding:10px 12px}
.row{display:flex;align-items:center;gap:10px}
.meta{flex:1;min-width:0}.name{font-size:14px;font-weight:500;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.size,.muted{font-size:12px;color:#94a3b8}
.dl-stat{color:#38bdf8;font-weight:500;margin-left:6px}
.btn{display:inline-block;text-decoration:none;border:0;cursor:pointer;padding:8px 14px;border-radius:10px;background:#2563eb;color:#fff;font-size:13px;font-weight:600;white-space:nowrap}
.btn.zip{display:block;width:100%;text-align:center;margin-bottom:12px;padding:11px;background:#0284c7}
.rm{background:transparent;border:1px solid #2d3542;color:#94a3b8;width:30px;height:30px;border-radius:8px;font-size:18px;line-height:1;cursor:pointer;display:inline-flex;align-items:center;justify-content:center;flex-shrink:0}
.rm:hover{border-color:#ef4444;color:#ef4444}
.drop{border:2px dashed #334155;border-radius:14px;padding:28px 16px;text-align:center;cursor:pointer;transition:border-color .15s,background .15s}
.drop.over{border-color:#38bdf8;background:#0c1929}
#status{margin-top:12px;display:flex;flex-direction:column;gap:6px;font-size:13px}
.prog{background:#111419;border-radius:10px;padding:8px 12px}
.bar{height:5px;background:#1e293b;border-radius:99px;margin-top:8px;overflow:hidden}
.bar>div{height:100%;background:#22c55e;width:0;transition:width .15s}
.dl-bar>div{background:#38bdf8}
</style></head><body>
<div class="wrap">
<header><h1>Theka</h1><span class="badge" id="connBadge">Local Wi-Fi</span></header>
<div class="card"><h2>Files from Phone</h2><div id="filesContainer">$filesHtml</div></div>
<div class="card">
<h2 id="uploadHeading">Send to Phone ($destName)</h2>
<div id="drop" class="drop">Drop files here or <strong>click to choose</strong></div>
<input id="picker" type="file" multiple style="display:none">
<div id="status"></div>
</div></div>
<iframe id="dlFrame" style="display:none"></iframe>
<script>
const drop=document.getElementById('drop'),picker=document.getElementById('picker'),status=document.getElementById('status');
drop.onclick=()=>picker.click();
drop.ondragover=e=>{e.preventDefault();drop.classList.add('over')};
drop.ondragleave=()=>drop.classList.remove('over');
drop.ondrop=e=>{e.preventDefault();drop.classList.remove('over');uploadAll(e.dataTransfer.files)};
picker.onchange=()=>uploadAll(picker.files);

function esc(s){return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');}
function fmtSpeed(bps){
  if(!bps||bps<=0)return '';
  if(bps>=1048576)return (bps/1048576).toFixed(1)+' MB/s';
  return (bps/1024).toFixed(0)+' KB/s';
}

const UI_VER=$UI_VERSION;
let lastFilesKey=null;
function triggerZipDownload(){
  document.getElementById('dlFrame').src='/download-all.zip?t='+Date.now();
}
function renderFiles(payload){
  if(payload.uiVer&&payload.uiVer!==UI_VER){location.reload();return;}
  const destEl=document.getElementById('uploadHeading');
  if(destEl&&payload.dest)destEl.textContent='Send to Phone ('+payload.dest+')';
  const files=payload.files||[];
  const key=files.map(f=>f.id+':'+f.name).join('|');
  if(key===lastFilesKey)return;
  lastFilesKey=key;
  const box=document.getElementById('filesContainer');
  if(!box)return;
  if(files.length===0){
    box.innerHTML="<p class='muted' id='emptyMsg'>No files selected for download. You can still upload files to your phone below.</p>";
    return;
  }
  const zip=files.length>1?"<button type='button' class='btn primary zip' id='zipBtn' onclick='triggerZipDownload()'>Download all ("+files.length+") as ZIP</button>":'';
  const rows=files.map(f=>{
    const jn=esc(f.name.replace(/\\/g,'\\\\').replace(/'/g,"\\'"));
    return "<div class='row-wrap' id='row-"+esc(f.id)+"'><div class='row'><div class='meta'><div class='name'>"+esc(f.name)+"</div><div class='size'>"+esc(f.size)+" <span class='dl-stat' id='stat-"+esc(f.id)+"'></span></div></div><button type='button' class='btn' id='btn-"+esc(f.id)+"' onclick=\"triggerDownload('"+esc(f.id)+"','"+jn+"',"+(f.bytes||0)+")\">Download</button><button type='button' class='rm' title='Remove' onclick=\"removeItem('"+esc(f.id)+"')\">×</button></div><div class='bar dl-bar' id='bar-"+esc(f.id)+"' style='display:none'><div></div></div></div>";
  }).join('');
  box.innerHTML=zip+"<div class='list' id='fileList'>"+rows+"</div>";
}

let evtSrc=null,reconnectTimer=null;
const activeControllers={};
const readyBlobs={};
function setBadge(online){
  const b=document.getElementById('connBadge');
  if(!b)return;
  b.textContent=online?'Local Wi-Fi':'Reconnecting…';
  b.style.color=online?'#38bdf8':'#fbbf24';
}
function triggerDownload(id,fileName,totalBytes){
  if(readyBlobs[id]){
    const item=readyBlobs[id];
    delete readyBlobs[id];
    const a=document.createElement('a');
    a.href=item.url;a.download=item.fileName||'download';
    document.body.appendChild(a);a.click();a.remove();
    const btn=document.getElementById('btn-'+id);
    const bar=document.getElementById('bar-'+id);
    const stat=document.getElementById('stat-'+id);
    if(btn){btn.textContent='Download';btn.style.background='#2563eb';}
    if(stat)stat.textContent='• Choose where to save…';
    setTimeout(()=>{
      if(bar)bar.style.display='none';
      if(stat)stat.textContent='';
    },4000);
    setTimeout(()=>URL.revokeObjectURL(item.url),300000);
    return;
  }
  if(activeControllers[id]){
    activeControllers[id].abort();
    delete activeControllers[id];
    return;
  }
  const bar=document.getElementById('bar-'+id);
  const stat=document.getElementById('stat-'+id);
  if(bar){bar.style.display='block';bar.firstChild.style.width='0%';bar.firstChild.style.background='#38bdf8';}
  if(stat){stat.textContent='• Starting…';}
  // Use 4-stream parallel Range download for files 8 MB .. 1.8 GB (saturates full Wi-Fi speed!)
  if(totalBytes>=8*1024*1024&&totalBytes<=1800*1024*1024&&window.AbortController&&window.Blob){
    parallelDownload(id,fileName,totalBytes);
  }else{
    connectEvents();
    document.getElementById('dlFrame').src='/download/'+encodeURIComponent(id)+'?t='+Date.now();
  }
}

async function parallelDownload(id,fileName,totalBytes){
  const btn=document.getElementById('btn-'+id);
  const bar=document.getElementById('bar-'+id);
  const stat=document.getElementById('stat-'+id);
  const ctrl=new AbortController();
  activeControllers[id]=ctrl;
  if(btn){btn.textContent='Cancel';btn.style.background='#dc2626';}

  const chunkSize=8*1024*1024;
  const totalChunks=Math.ceil(totalBytes/chunkSize);
  const parts=new Array(totalChunks);
  let nextIdx=0,loaded=0,lastUi=0,prevLoaded=0,prevMs=Date.now(),smoothBps=0;

  function updateUi(force){
    const now=Date.now();
    if(!force&&now-lastUi<250)return;
    const dt=now-prevMs;
    if(dt>=400){
      const inst=((loaded-prevLoaded)*1000)/dt;
      smoothBps=smoothBps>0?smoothBps*0.35+inst*0.65:inst;
      prevLoaded=loaded;prevMs=now;
    }
    lastUi=now;
    const pct=Math.min(100,Math.round(loaded*100/totalBytes));
    if(bar){bar.style.display='block';bar.firstChild.style.width=pct+'%';}
    if(stat){stat.textContent='• '+pct+'%'+(smoothBps>0?' ('+fmtSpeed(smoothBps)+')':'')+' • saves when complete';}
  }

  async function worker(){
    while(true){
      const idx=nextIdx++;
      if(idx>=totalChunks)return;
      const start=idx*chunkSize;
      const end=Math.min(totalBytes-1,start+chunkSize-1);
      const r=await fetch('/download/'+encodeURIComponent(id),{
        headers:{'Range':'bytes='+start+'-'+end},
        signal:ctrl.signal,
        cache:'no-store'
      });
      if(!r.ok&&r.status!==206)throw new Error('HTTP '+r.status);
      if(r.body&&r.body.getReader){
        const reader=r.body.getReader();
        const segs=[];
        while(true){
          const {done,value}=await reader.read();
          if(done)break;
          segs.push(value);
          loaded+=value.byteLength;
          updateUi(false);
        }
        parts[idx]=new Blob(segs);
      }else{
        const b=await r.blob();
        parts[idx]=b;
        loaded+=b.size;
        updateUi(false);
      }
    }
  }

  try{
    const workers=[];
    const conc=Math.min(4,totalChunks);
    for(let i=0;i<conc;i++)workers.push(worker());
    await Promise.all(workers);
    updateUi(true);
    const fullBlob=new Blob(parts,{type:'application/octet-stream'});
    parts.length=0;
    const url=URL.createObjectURL(fullBlob);
    readyBlobs[id]={url:url,fileName:fileName||'download'};
    delete activeControllers[id];
    if(bar){bar.style.display='block';bar.firstChild.style.width='100%';bar.firstChild.style.background='#22c55e';}
    if(stat)stat.textContent='• Ready — click Save file';
    if(btn){btn.textContent='Save file';btn.style.background='#16a34a';}
  }catch(e){
    parts.length=0;
    delete activeControllers[id];
    if(btn){btn.textContent='Download';btn.style.background='#2563eb';}
    if(ctrl.signal.aborted){
      if(stat)stat.textContent='• Cancelled';
      setTimeout(()=>{if(bar)bar.style.display='none';if(stat)stat.textContent='';},2000);
    }else{
      if(stat)stat.textContent='• Falling back…';
      document.getElementById('dlFrame').src='/download/'+encodeURIComponent(id)+'?t='+Date.now();
    }
  }
}
function connectEvents(){
  if(evtSrc&&evtSrc.readyState!==2)return;
  evtSrc=new EventSource('/events');
  evtSrc.onopen=()=>setBadge(true);
  evtSrc.addEventListener('files',ev=>{
    try{setBadge(true);renderFiles(JSON.parse(ev.data));}catch(e){}
  });
  evtSrc.onmessage=ev=>{
    try{
      const list=JSON.parse(ev.data);
      const activeIds=new Set();
      for(const d of list){
        activeIds.add(d.id);
        const bar=document.getElementById('bar-'+d.id);
        const stat=document.getElementById('stat-'+d.id);
        const pct=d.total>0?Math.min(100,Math.round(d.sent*100/d.total)):0;
        if(bar){bar.style.display='block';bar.firstChild.style.width=pct+'%';}
        if(stat){stat.textContent='• '+pct+'% ('+fmtSpeed(d.bps)+')';}
      }
      document.querySelectorAll('.dl-bar').forEach(b=>{
        const id=b.id.replace('bar-','');
        if(!activeIds.has(id)&&b.style.display==='block'){
          const st=document.getElementById('stat-'+id);
          if(st&&st.textContent!=='• Starting…'){
            b.firstChild.style.width='100%';
            st.textContent='• Done';
            setTimeout(()=>{b.style.display='none';st.textContent='';},2500);
          }
        }
      });
    }catch(e){}
  };
  evtSrc.onerror=()=>{
    setBadge(false);
    if(evtSrc){evtSrc.close();evtSrc=null;}
    if(!reconnectTimer){
      reconnectTimer=setTimeout(()=>{reconnectTimer=null;connectEvents();},2000);
    }
  };
}
connectEvents();

async function removeItem(id){
  if(readyBlobs[id]){URL.revokeObjectURL(readyBlobs[id].url);delete readyBlobs[id];}
  if(activeControllers[id]){activeControllers[id].abort();delete activeControllers[id];}
  try{
    const r=await fetch('/remove?id='+encodeURIComponent(id),{method:'POST'});
    if(r.ok){
      const row=document.getElementById('row-'+id);
      if(row)row.remove();
      const list=document.getElementById('fileList');
      const rem=list?list.children.length:0;
      const zip=document.getElementById('zipBtn');
      if(zip){
        if(rem<=1)zip.remove();
        else zip.textContent='Download all ('+rem+') as ZIP';
      }
      if(rem===0&&list){
        list.outerHTML="<p class='muted'>No files selected for download. You can still upload files to your phone below.</p>";
      }
    }
  }catch(e){}
}

async function uploadAll(files){
  for(const f of files){
    const el=document.createElement('div');el.className='prog';
    el.innerHTML='<div>'+f.name+' <span class="muted">Waiting for approval on phone…</span></div><div class="bar"><div></div></div>';
    status.prepend(el);
    const pct=el.querySelector('span'),bar=el.querySelector('.bar>div');
    let token=null;
    try{
      const r=await fetch('/request-upload?name='+encodeURIComponent(f.name)+'&size='+f.size);
      if(r.ok){token=(await r.text()).trim();}
      else{pct.textContent='Declined';continue;}
    }catch(e){pct.textContent='Failed';continue;}
    pct.textContent='0%';
    const t0=Date.now();
    await new Promise(resolve=>{
      const xhr=new XMLHttpRequest();
      xhr.open('PUT','/upload?token='+encodeURIComponent(token),true);
      xhr.setRequestHeader('X-Filename',encodeURIComponent(f.name));
      xhr.upload.onprogress=e=>{
        if(e.lengthComputable){
          const p=Math.round(e.loaded*100/e.total);
          const sec=Math.max(0.1,(Date.now()-t0)/1000);
          pct.textContent=p+'% ('+fmtSpeed(e.loaded/sec)+')';
          bar.style.width=p+'%';
        }
      };
      xhr.onload=()=>{
        if(xhr.status===200){
          const saved=(xhr.responseText||'').trim();
          if(saved&&saved!==f.name)el.firstChild.firstChild.textContent=saved+' ';
          pct.textContent='Sent ✓';
          bar.style.width='100%';
        }else{pct.textContent='Failed ('+xhr.status+')';}
        resolve();
      };
      xhr.onerror=()=>{pct.textContent='Failed';resolve()};
      xhr.send(f);
    });
  }
}
</script></body></html>"""
    }

    companion object {
        private const val UI_VERSION = 4
        private val NON_ASCII_REGEX = Regex("[^\\x20-\\x7E]")
        private val UNSAFE_FILENAME_REGEX = Regex("[\\x00-\\x1F:*?\"<>|]")

        private fun expandFiles(context: Context, input: List<File>): List<File> {
            val privateDir = context.filesDir.canonicalPath
            val result = ArrayList<File>()
            fun addRec(f: File) {
                val canon = runCatching { f.canonicalPath }.getOrNull() ?: return
                if (canon == privateDir || canon.startsWith(privateDir + File.separator)) return
                if (f.isFile && f.canRead()) {
                    result.add(f)
                } else if (f.isDirectory && f.canRead()) {
                    f.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { child ->
                        if (result.size < 500) addRec(child)
                    }
                }
            }
            input.forEach { addRec(it) }
            return result
        }

        fun findLocalIpv4(): String? {
            val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull() ?: return null
            val candidates = mutableListOf<Pair<Int, String>>()
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                val name = ni.name.lowercase()
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("ap") || name.startsWith("swlan") -> 1
                    name.startsWith("eth") || name.startsWith("en") -> 2
                    else -> 3
                }
                for (addr in ni.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates += priority to (addr.hostAddress ?: continue)
                    }
                }
            }
            return candidates.minByOrNull { it.first }?.second
        }

        private fun readAsciiLine(input: InputStream): String? {
            val out = ByteArrayOutputStream(128)
            var b = input.read()
            if (b == -1) return null
            while (b != -1 && b != '\n'.code) {
                if (b != '\r'.code) out.write(b)
                if (out.size() > 8192) break
                b = input.read()
            }
            return out.toString("UTF-8")
        }

        private fun readFully(input: InputStream, buf: ByteArray) {
            var off = 0
            while (off < buf.size) {
                val n = input.read(buf, off, buf.size - off)
                if (n <= 0) break
                off += n
            }
        }

        private fun parseCookie(header: String?, name: String): String? {
            if (header.isNullOrBlank()) return null
            return header.split(';').map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
        }

        private fun parseQueryParam(query: String, name: String): String? {
            if (query.isBlank()) return null
            return query.split('&').firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
        }

        /**
         * Picks a unique destination filename in [dir], always appending ` (N)` above the highest
         * existing numbered copy (so even if an older unnumbered copy was deleted, the newest
         * transfer always gets the highest number in brackets).
         */
        private fun nextUniqueUploadTarget(dir: File, name: String): File {
            val archiveExt = FileTypes.archiveExtension(name)
            val (base, ext) = when {
                archiveExt != null -> name.dropLast(archiveExt.length + 1) to ".$archiveExt"
                name.lastIndexOf('.') > 0 -> name.substringBeforeLast('.') to "." + name.substringAfterLast('.')
                else -> name to ""
            }
            val exact = File(dir, name)
            val pattern = Regex("^${Regex.escape(base)} \\((\\d+)\\)${Regex.escape(ext)}$", RegexOption.IGNORE_CASE)
            var maxNum = 0
            var anyMatch = exact.exists()
            dir.list()?.forEach { existing ->
                val m = pattern.matchEntire(existing)
                if (m != null) {
                    anyMatch = true
                    val n = m.groupValues[1].toIntOrNull() ?: 0
                    if (n > maxNum) maxNum = n
                }
            }
            if (!anyMatch) return exact
            var next = maxNum + 1
            var candidate = File(dir, "$base ($next)$ext")
            while (candidate.exists()) {
                next++
                candidate = File(dir, "$base ($next)$ext")
            }
            return candidate
        }

        private fun sanitizeFilename(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
            return base.replace(UNSAFE_FILENAME_REGEX, "_").ifEmpty { "upload_${System.currentTimeMillis()}" }
        }

        private fun escapeHtml(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        private fun escapeJson(s: String): String = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", "")

        private fun formatBytes(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            else -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

/**
 * Minimal RFC 6762 mDNS responder for `cabinet.local`.
 * Listens on 224.0.0.251:5353 and replies with an IPv4 A record whenever a PC on the LAN
 * resolves `cabinet.local`.
 */
internal class MdnsResponder(
    context: Context,
    private val hostname: String,
    private val ipv4: String,
) {
    private val appCtx = context.applicationContext
    private val running = AtomicBoolean(false)
    private var socket: MulticastSocket? = null
    private var lock: WifiManager.MulticastLock? = null

    fun setPaused(paused: Boolean) {
        runCatching {
            if (paused) {
                if (lock?.isHeld == true) lock?.release()
            } else if (running.get()) {
                if (lock?.isHeld == false) lock?.acquire()
            }
        }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val thread = Thread({
            val group = InetAddress.getByName("224.0.0.251")
            val ipBytes = runCatching { InetAddress.getByName(ipv4).address }.getOrNull() ?: return@Thread
            if (ipBytes.size != 4) return@Thread
            val responseBytes = buildARecordResponse(hostname, ipBytes)

            try {
                val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                lock = wm?.createMulticastLock("theka_mdns")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
                val ms = MulticastSocket(5353).apply {
                    reuseAddress = true
                    @Suppress("DEPRECATION")
                    joinGroup(group)
                    soTimeout = 2000
                }
                socket = ms

                // Proactive unsolicited announcement on start
                runCatching {
                    ms.send(DatagramPacket(responseBytes, responseBytes.size, group, 5353))
                }

                val buf = ByteArray(1500)
                val targetLabels = hostname.lowercase().split('.').filter { it.isNotEmpty() }
                while (running.get()) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        ms.receive(pkt)
                    } catch (_: IOException) {
                        continue
                    }
                    if (pkt.length < 12) continue
                    // Only respond to queries (QR bit == 0)
                    if ((buf[2].toInt() and 0x80) != 0) continue
                    val qdCount = ((buf[4].toInt() and 0xFF) shl 8) or (buf[5].toInt() and 0xFF)
                    if (qdCount <= 0) continue
                    if (queriesHost(buf, pkt.length, qdCount, targetLabels)) {
                        runCatching {
                            ms.send(DatagramPacket(responseBytes, responseBytes.size, group, 5353))
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { socket?.leaveGroup(group) }
                runCatching { socket?.close() }
                runCatching { if (lock?.isHeld == true) lock?.release() }
            }
        }, "ThekaMdns").apply {
            isDaemon = true
        }
        thread.start()
    }

    fun stop() {
        running.set(false)
        runCatching { socket?.close() }
        runCatching { if (lock?.isHeld == true) lock?.release() }
    }

    private fun queriesHost(buf: ByteArray, len: Int, qdCount: Int, target: List<String>): Boolean {
        var pos = 12
        for (q in 0 until qdCount) {
            val labels = ArrayList<String>(4)
            var jumps = 0
            var cur = pos
            var afterName = -1
            while (cur < len && jumps < 8) {
                val l = buf[cur].toInt() and 0xFF
                if (l == 0) {
                    if (afterName == -1) afterName = cur + 1
                    break
                } else if ((l and 0xC0) == 0xC0) {
                    if (cur + 1 >= len) return false
                    if (afterName == -1) afterName = cur + 2
                    cur = ((l and 0x3F) shl 8) or (buf[cur + 1].toInt() and 0xFF)
                    jumps++
                } else {
                    cur++
                    if (cur + l > len) return false
                    labels += String(buf, cur, l, Charsets.UTF_8).lowercase()
                    cur += l
                }
            }
            if (afterName == -1 || afterName + 4 > len) return false
            val qType = ((buf[afterName].toInt() and 0xFF) shl 8) or (buf[afterName + 1].toInt() and 0xFF)
            pos = afterName + 4
            if (labels == target && (qType == 1 || qType == 255)) return true
        }
        return false
    }

    private fun buildARecordResponse(host: String, ipBytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(64)
        // DNS Header: ID=0, Flags=0x8400 (Response + Authoritative), QD=0, AN=1, NS=0, AR=0
        out.write(byteArrayOf(0, 0, 0x84.toByte(), 0, 0, 0, 0, 1, 0, 0, 0, 0))
        // QNAME labels
        for (label in host.split('.').filter { it.isNotEmpty() }) {
            val b = label.toByteArray(Charsets.UTF_8)
            out.write(b.size)
            out.write(b)
        }
        out.write(0)
        // Type A (1), Class IN + cache-flush (0x8001), TTL 120s, RDLENGTH 4, IPv4
        out.write(byteArrayOf(0, 1, 0x80.toByte(), 1, 0, 0, 0, 120, 0, 4))
        out.write(ipBytes)
        return out.toByteArray()
    }
}
