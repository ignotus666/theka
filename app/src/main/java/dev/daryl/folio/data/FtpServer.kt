package dev.daryl.folio.data

import android.content.Context
import android.net.wifi.WifiManager
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class FtpEvent(
    val message: String,
    val isWrite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Pure-Kotlin local FTP server (RFC 959 + RFC 2428 EPSV + RFC 2640 UTF-8 + RFC 3659 MLSD/SIZE/MDTM).
 * Mounts natively in Linux (Nemo/Nautilus/Dolphin/Thunar), Windows Explorer, and FileZilla,
 * streaming files directly to/from disk with zero browser RAM buffering and zero external libraries.
 */
class FtpServer(
    private val context: Context,
    @Volatile var rootDir: File,
    @Volatile var readOnly: Boolean = false,
    @Volatile var requireAuth: Boolean = false,
    @Volatile var username: String = "theka",
    @Volatile var password: String = "%04d".format((1000..9999).random()),
    @Volatile var showHidden: Boolean = false,
    private val onEvent: (FtpEvent) -> Unit,
    private val onFileChanged: (File) -> Unit,
    private val onClientsChanged: (Int) -> Unit = {},
) {
    private val running = AtomicBoolean(false)
    private var controlSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var mdnsResponder: MdnsResponder? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val pool = Executors.newCachedThreadPool()
    private val activeClients = AtomicInteger(0)
    private val activeTransfers = AtomicInteger(0)

    private val privateAppPath: String = runCatching { context.filesDir.canonicalPath }.getOrDefault("")

    var port: Int = 2121
        private set

    var localIp: String? = null
        private set

    val mdnsHostname: String = "theka.local"

    val ipUrl: String?
        get() = localIp?.let { "ftp://$it:$port" }

    val friendlyUrl: String
        get() = "ftp://$mdnsHostname:$port"

    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        val ip = WifiTransferServer.findLocalIpv4()
        localIp = ip

        var bound: ServerSocket? = null
        for (candidate in 2121..2140) {
            try {
                bound = ServerSocket().apply {
                    reuseAddress = true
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
        controlSocket = bound

        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "theka_ftp_high_perf")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        if (ip != null) {
            mdnsResponder = MdnsResponder(context, mdnsHostname, ip).also { it.start() }
        }

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = bound.accept()
                    pool.execute { handleSession(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "ThekaFtpAccept").apply {
            isDaemon = true
            start()
        }
        return true
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
        runCatching { mdnsResponder?.stop() }
        mdnsResponder = null
        runCatching { controlSocket?.close() }
        controlSocket = null
        pool.shutdownNow()
    }

    private fun beginDataTransfer() {
        if (activeTransfers.getAndIncrement() == 0) {
            mdnsResponder?.setPaused(true)
        }
    }

    private fun endDataTransfer() {
        if (activeTransfers.decrementAndGet() <= 0) {
            activeTransfers.set(0)
            if (running.get()) mdnsResponder?.setPaused(false)
        }
    }

    private fun handleSession(socket: Socket) {
        val count = activeClients.incrementAndGet()
        onClientsChanged(count)
        var pasvServer: ServerSocket? = null
        try {
            socket.use { s ->
                s.soTimeout = 300_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val writer = PrintWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8), false)

                fun reply(code: Int, msg: String) {
                    writer.print("$code $msg\r\n")
                    writer.flush()
                }

                val remoteIp = s.inetAddress?.hostAddress ?: "client"
                onEvent(FtpEvent("Connected: $remoteIp"))
                reply(220, "Theka FTP Server ready")

                var authenticated = !requireAuth
                var pendingUser: String? = null
                var cwdVirtual = "/"
                var restOffset = 0L
                var renameFrom: File? = null

                fun closePasv() {
                    runCatching { pasvServer?.close() }
                    pasvServer = null
                }

                fun openDataSocket(): Socket? {
                    val ps = pasvServer ?: return null
                    return try {
                        ps.soTimeout = 20_000
                        ps.accept().apply {
                            soTimeout = 60_000
                            runCatching {
                                sendBufferSize = 4 * 1024 * 1024
                                receiveBufferSize = 4 * 1024 * 1024
                            }
                        }
                    } catch (_: Throwable) {
                        null
                    } finally {
                        closePasv()
                    }
                }

                while (running.get()) {
                    val rawLine = reader.readLine() ?: break
                    val trimmed = rawLine.trim()
                    if (trimmed.isEmpty()) continue
                    val sp = trimmed.indexOf(' ')
                    val cmd = (if (sp < 0) trimmed else trimmed.substring(0, sp)).uppercase(Locale.US)
                    val arg = if (sp < 0) "" else trimmed.substring(sp + 1)

                    when (cmd) {
                        "USER" -> {
                            pendingUser = arg.trim()
                            if (!requireAuth) {
                                authenticated = true
                                reply(230, "Logged in")
                            } else {
                                authenticated = false
                                reply(331, "Password required")
                            }
                        }
                        "PASS" -> {
                            if (!requireAuth) {
                                authenticated = true
                                reply(230, "Logged in")
                            } else if (pendingUser.equals(username, ignoreCase = true) && arg == password) {
                                authenticated = true
                                reply(230, "Logged in")
                            } else {
                                authenticated = false
                                reply(530, "Invalid username or password")
                            }
                        }
                        "SYST" -> reply(215, "UNIX Type: L8")
                        "FEAT" -> {
                            writer.print("211-Features:\r\n")
                            writer.print(" UTF8\r\n")
                            writer.print(" SIZE\r\n")
                            writer.print(" MDTM\r\n")
                            writer.print(" REST STREAM\r\n")
                            writer.print(" PASV\r\n")
                            writer.print(" EPSV\r\n")
                            writer.print(" MLST type*;size*;modify*;perm*;\r\n")
                            writer.print(" MLSD\r\n")
                            writer.print("211 End\r\n")
                            writer.flush()
                        }
                        "OPTS" -> {
                            if (arg.uppercase(Locale.US).startsWith("UTF8")) reply(200, "UTF8 enabled")
                            else reply(200, "OK")
                        }
                        "NOOP" -> reply(200, "OK")
                        "TYPE" -> reply(200, "Type set to ${arg.ifEmpty { "I" }}")
                        "MODE" -> reply(200, "Mode set to S")
                        "STRU" -> reply(200, "Structure set to F")
                        "QUIT" -> {
                            reply(221, "Goodbye")
                            break
                        }
                        else -> {
                            if (!authenticated) {
                                reply(530, "Please login with USER and PASS")
                                continue
                            }
                            when (cmd) {
                                "PWD", "XPWD" -> reply(257, "\"${cwdVirtual.replace("\"", "\"\"")}\" is current directory")
                                "CWD" -> {
                                    val resolved = resolvePath(cwdVirtual, arg)
                                    if (resolved != null && resolved.second.isDirectory && resolved.second.canRead()) {
                                        cwdVirtual = resolved.first
                                        reply(250, "Directory changed to $cwdVirtual")
                                    } else {
                                        reply(550, "Directory not found")
                                    }
                                }
                                "CDUP", "XCUP" -> {
                                    val resolved = resolvePath(cwdVirtual, "..")
                                    if (resolved != null && resolved.second.isDirectory) {
                                        cwdVirtual = resolved.first
                                        reply(250, "Directory changed to $cwdVirtual")
                                    } else {
                                        reply(550, "Failed to change directory")
                                    }
                                }
                                "PASV" -> {
                                    closePasv()
                                    val ps = createPasvSocket()
                                    if (ps == null) {
                                        reply(425, "Cannot open passive connection")
                                    } else {
                                        pasvServer = ps
                                        val ip = localIp ?: s.localAddress?.hostAddress ?: "127.0.0.1"
                                        val p = ps.localPort
                                        val ipParts = ip.split('.')
                                        if (ipParts.size == 4) {
                                            reply(227, "Entering Passive Mode (${ipParts[0]},${ipParts[1]},${ipParts[2]},${ipParts[3]},${p ushr 8},${p and 0xFF}).")
                                        } else {
                                            reply(425, "IPv4 address unavailable")
                                        }
                                    }
                                }
                                "EPSV" -> {
                                    closePasv()
                                    val ps = createPasvSocket()
                                    if (ps == null) {
                                        reply(425, "Cannot open extended passive connection")
                                    } else {
                                        pasvServer = ps
                                        reply(229, "Entering Extended Passive Mode (|||${ps.localPort}|)")
                                    }
                                }
                                "PORT", "EPRT" -> reply(502, "Use passive mode (PASV/EPSV)")
                                "REST" -> {
                                    val off = arg.trim().toLongOrNull()
                                    if (off != null && off >= 0L) {
                                        restOffset = off
                                        reply(350, "Restarting at $off")
                                    } else {
                                        reply(501, "Invalid offset")
                                    }
                                }
                                "SIZE" -> {
                                    val resolved = resolvePath(cwdVirtual, arg)
                                    val f = resolved?.second
                                    if (f != null && f.isFile) reply(213, "${f.length()}")
                                    else reply(550, "File not found")
                                }
                                "MDTM" -> {
                                    val resolved = resolvePath(cwdVirtual, arg)
                                    val f = resolved?.second
                                    if (f != null && f.exists()) reply(213, formatMdtm(f.lastModified()))
                                    else reply(550, "File not found")
                                }
                                "MLST" -> {
                                    val resolved = resolvePath(cwdVirtual, arg)
                                    val f = resolved?.second
                                    if (f != null && f.exists()) {
                                        writer.print("250-Listing ${resolved.first}\r\n")
                                        writer.print(" ${formatMlsLine(f, resolved.first)}\r\n")
                                        writer.print("250 End\r\n")
                                        writer.flush()
                                    } else {
                                        reply(550, "Not found")
                                    }
                                }
                                "LIST", "NLST", "MLSD" -> {
                                    // Strip common client flags like "-la" / "-a"
                                    val cleanArg = arg.trim().let { a ->
                                        if (a.startsWith("-")) a.substringAfter(' ', "").trim() else a
                                    }
                                    val resolved = resolvePath(cwdVirtual, cleanArg)
                                    val target = resolved?.second
                                    if (target == null || !target.exists()) {
                                        closePasv()
                                        reply(550, "Not found")
                                    } else {
                                        reply(150, "Opening data connection for directory listing")
                                        val dataSock = openDataSocket()
                                        if (dataSock == null) {
                                            reply(425, "Can't open data connection")
                                        } else {
                                            try {
                                                dataSock.use { ds ->
                                                    val out = PrintWriter(OutputStreamWriter(BufferedOutputStream(ds.getOutputStream(), 32 * 1024), Charsets.UTF_8), false)
                                                    val entries = if (target.isDirectory) {
                                                        target.listFiles()
                                                            ?.filter { showHidden || !it.name.startsWith(".") }
                                                            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                                                            .orEmpty()
                                                    } else {
                                                        listOf(target)
                                                    }
                                                    for (f in entries) {
                                                        when (cmd) {
                                                            "NLST" -> out.print("${f.name}\r\n")
                                                            "MLSD" -> out.print("${formatMlsLine(f, f.name)}\r\n")
                                                            else -> out.print("${formatUnixListLine(f)}\r\n")
                                                        }
                                                    }
                                                    out.flush()
                                                }
                                                reply(226, "Transfer complete")
                                            } catch (_: Throwable) {
                                                reply(426, "Connection closed")
                                            }
                                        }
                                    }
                                }
                                "RETR" -> {
                                    val resolved = resolvePath(cwdVirtual, arg)
                                    val f = resolved?.second
                                    val offset = restOffset
                                    restOffset = 0L
                                    if (f == null || !f.isFile || !f.canRead()) {
                                        closePasv()
                                        reply(550, "File not found")
                                    } else {
                                        reply(150, "Opening binary mode data connection for ${f.name} (${f.length()} bytes)")
                                        val dataSock = openDataSocket()
                                        if (dataSock == null) {
                                            reply(425, "Can't open data connection")
                                        } else {
                                            beginDataTransfer()
                                            try {
                                                dataSock.use { ds ->
                                                    val out = ds.getOutputStream()
                                                    FileInputStream(f).use { fis ->
                                                        if (offset > 0L) fis.channel.position(offset)
                                                        val buf = ByteArray(256 * 1024)
                                                        while (running.get()) {
                                                            val n = fis.read(buf)
                                                            if (n <= 0) break
                                                            out.write(buf, 0, n)
                                                        }
                                                    }
                                                    out.flush()
                                                }
                                                onEvent(FtpEvent("Sent ${f.name}", isWrite = false))
                                                reply(226, "Transfer complete")
                                            } catch (_: Throwable) {
                                                reply(426, "Transfer aborted")
                                            } finally {
                                                endDataTransfer()
                                            }
                                        }
                                    }
                                }
                                "STOR", "APPE" -> {
                                    val offset = restOffset
                                    restOffset = 0L
                                    if (readOnly) {
                                        closePasv()
                                        reply(550, "Server is in read-only mode")
                                    } else {
                                        val resolved = resolvePath(cwdVirtual, arg)
                                        val f = resolved?.second
                                        if (f == null || f.isDirectory) {
                                            closePasv()
                                            reply(550, "Invalid destination path")
                                        } else {
                                            f.parentFile?.mkdirs()
                                            reply(150, "Ok to send data")
                                            val dataSock = openDataSocket()
                                            if (dataSock == null) {
                                                reply(425, "Can't open data connection")
                                            } else {
                                                beginDataTransfer()
                                                try {
                                                    dataSock.use { ds ->
                                                        val inp = ds.getInputStream()
                                                        val append = cmd == "APPE" || offset > 0L
                                                        BufferedOutputStream(FileOutputStream(f, append), 256 * 1024).use { bos ->
                                                            val buf = ByteArray(256 * 1024)
                                                            while (running.get()) {
                                                                val n = inp.read(buf)
                                                                if (n <= 0) break
                                                                bos.write(buf, 0, n)
                                                            }
                                                            bos.flush()
                                                        }
                                                    }
                                                    onFileChanged(f)
                                                    onEvent(FtpEvent("Received ${f.name}", isWrite = true))
                                                    reply(226, "Transfer complete")
                                                } catch (_: Throwable) {
                                                    reply(426, "Transfer aborted")
                                                } finally {
                                                    endDataTransfer()
                                                }
                                            }
                                        }
                                    }
                                }
                                "MKD", "XMKD" -> {
                                    if (readOnly) {
                                        reply(550, "Server is in read-only mode")
                                    } else {
                                        val resolved = resolvePath(cwdVirtual, arg)
                                        val f = resolved?.second
                                        if (f != null && !f.exists() && f.mkdirs()) {
                                            onEvent(FtpEvent("Created folder ${f.name}", isWrite = true))
                                            reply(257, "\"${resolved.first}\" created")
                                        } else {
                                            reply(550, "Couldn't create folder")
                                        }
                                    }
                                }
                                "RMD", "XRMD", "DELE" -> {
                                    if (readOnly) {
                                        reply(550, "Server is in read-only mode")
                                    } else {
                                        val resolved = resolvePath(cwdVirtual, arg)
                                        val f = resolved?.second
                                        if (f != null && f.exists() && f.canonicalPath != rootDir.canonicalPath) {
                                            val ok = if (cmd == "DELE") f.isFile && f.delete() else f.isDirectory && f.deleteRecursively()
                                            if (ok) {
                                                onFileChanged(f)
                                                onEvent(FtpEvent("Deleted ${f.name}", isWrite = true))
                                                reply(250, "Deleted")
                                            } else {
                                                reply(550, "Couldn't delete")
                                            }
                                        } else {
                                            reply(550, "Not found")
                                        }
                                    }
                                }
                                "RNFR" -> {
                                    if (readOnly) {
                                        reply(550, "Server is in read-only mode")
                                    } else {
                                        val resolved = resolvePath(cwdVirtual, arg)
                                        val f = resolved?.second
                                        if (f != null && f.exists() && f.canonicalPath != rootDir.canonicalPath) {
                                            renameFrom = f
                                            reply(350, "Ready for destination name")
                                        } else {
                                            renameFrom = null
                                            reply(550, "File not found")
                                        }
                                    }
                                }
                                "RNTO" -> {
                                    val src = renameFrom
                                    renameFrom = null
                                    if (readOnly) {
                                        reply(550, "Server is in read-only mode")
                                    } else if (src == null) {
                                        reply(503, "RNFR required first")
                                    } else {
                                        val resolved = resolvePath(cwdVirtual, arg)
                                        val dst = resolved?.second
                                        if (dst != null && !dst.exists() && src.renameTo(dst)) {
                                            onFileChanged(src)
                                            onFileChanged(dst)
                                            onEvent(FtpEvent("Renamed to ${dst.name}", isWrite = true))
                                            reply(250, "Renamed")
                                        } else {
                                            reply(550, "Rename failed")
                                        }
                                    }
                                }
                                "STAT" -> reply(211, "Theka FTP Server OK")
                                else -> reply(502, "Command not implemented: $cmd")
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Client disconnected cleanly or mid-command
        } finally {
            runCatching { pasvServer?.close() }
            val rem = activeClients.decrementAndGet().coerceAtLeast(0)
            onClientsChanged(rem)
        }
    }

    private fun createPasvSocket(): ServerSocket? = runCatching {
        ServerSocket().apply {
            reuseAddress = true
            runCatching { receiveBufferSize = 4 * 1024 * 1024 }
            bind(InetSocketAddress(0))
        }
    }.getOrNull()

    /**
     * Resolves a virtual FTP path (relative to [cwdVirtual] or absolute `/...`) safely inside [rootDir].
     * Strictly prevents `..` directory traversal and blocks private app storage (Safe Vault).
     */
    private fun resolvePath(cwdVirtual: String, rawArg: String): Pair<String, File>? {
        val rootCanon = runCatching { rootDir.canonicalPath }.getOrNull() ?: return null
        val arg = rawArg.trim()
        val combined = when {
            arg.isEmpty() -> cwdVirtual
            arg.startsWith("/") -> arg
            cwdVirtual == "/" -> "/$arg"
            else -> "$cwdVirtual/$arg"
        }
        val parts = ArrayDeque<String>()
        for (seg in combined.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(seg)
            }
        }
        val virtualPath = if (parts.isEmpty()) "/" else "/" + parts.joinToString("/")
        val target = if (parts.isEmpty()) rootDir else File(rootDir, parts.joinToString(File.separator))
        val targetCanon = runCatching { target.canonicalPath }.getOrNull() ?: return null
        if (targetCanon != rootCanon && !targetCanon.startsWith(rootCanon + File.separator)) return null
        if (privateAppPath.isNotEmpty() && (targetCanon == privateAppPath || targetCanon.startsWith(privateAppPath + File.separator))) {
            return null
        }
        return virtualPath to target
    }

    private fun formatMdtm(timeMs: Long): String =
        MDTM_FMT.format(Instant.ofEpochMilli(timeMs))

    private fun formatMlsLine(file: File, displayName: String): String {
        val type = if (file.isDirectory) "dir" else "file"
        val sizePart = if (file.isDirectory) "" else "size=${file.length()};"
        val perm = when {
            file.isDirectory && readOnly -> "el"
            file.isDirectory -> "cdeflmp"
            readOnly -> "r"
            else -> "adfrw"
        }
        return "type=$type;${sizePart}modify=${formatMdtm(file.lastModified())};perm=$perm; $displayName"
    }

    private fun formatUnixListLine(file: File): String {
        val perms = if (file.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
        val size = if (file.isDirectory) 0L else file.length()
        val lastMod = file.lastModified()
        val sixMonthsAgo = System.currentTimeMillis() - 180L * 24 * 3600 * 1000
        val fmt = if (lastMod >= sixMonthsAgo) UNIX_RECENT_FMT else UNIX_OLD_FMT
        val formattedDate = fmt.format(Instant.ofEpochMilli(lastMod).atZone(ZoneId.systemDefault()))
        return "$perms 1 theka theka $size $formattedDate ${file.name}"
    }

    companion object {
        private val MDTM_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.US).withZone(ZoneOffset.UTC)
        private val UNIX_RECENT_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("MMM dd HH:mm", Locale.US)
        private val UNIX_OLD_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("MMM dd  yyyy", Locale.US)
    }
}
