package dev.daryl.folio.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

data class BluetoothPeerDevice(
    val name: String,
    val address: String,
    val device: BluetoothDevice,
    val kind: PeerKind,
) {
    enum class PeerKind { PHONE, COMPUTER, AUDIO, OTHER }
}

data class BluetoothFileOffer(
    val name: String,
    val sizeBytes: Long,
)

data class PendingBluetoothReceive(
    val senderName: String,
    val files: List<BluetoothFileOffer>,
    val decision: CompletableDeferred<Boolean> = CompletableDeferred(),
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
}

data class BluetoothTransferProgress(
    val peerName: String,
    val currentFileName: String,
    val fileIndex: Int,
    val fileCount: Int,
    val bytesDone: Long,
    val totalBytes: Long,
    val isSending: Boolean,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDone.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class BluetoothTransferEvent(
    val message: String,
    val isIncoming: Boolean,
    val file: File? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Direct Theka-to-Theka Bluetooth RFCOMM file transfer service (works alongside standard Android
 * Bluetooth OPP for PCs and other phones). Supports arbitrary file types (including .apk),
 * multi-file batches, Accept/Decline prompts, live progress, and custom save folders.
 */
class BluetoothTransferService(
    private val context: Context,
    @Volatile var receiveDir: File,
    private val onIncomingRequest: (PendingBluetoothReceive) -> Unit,
    private val onProgress: (BluetoothTransferProgress?) -> Unit,
    private val onEvent: (BluetoothTransferEvent) -> Unit,
    private val onFileReceived: (File) -> Unit,
) {
    companion object {
        private val SERVICE_UUID: UUID = UUID.fromString("7e9a3d10-4c6b-4e82-9a1f-5b8d2c3e4f10")
        private const val SERVICE_NAME = "Theka Bluetooth Transfer"
        private val MAGIC = byteArrayOf('T'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte(), 'T'.code.toByte())
        private const val PROTOCOL_VERSION: Byte = 1
        private const val RESP_DECLINED: Byte = 0
        private const val RESP_ACCEPTED: Byte = 1
        private const val RESP_COMPLETE: Byte = 2

        fun adapter(context: Context): BluetoothAdapter? {
            val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            return mgr?.adapter
        }

        fun hasConnectPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else true

        fun hasAdvertisePermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) ==
                    PackageManager.PERMISSION_GRANTED
            } else true

        @SuppressLint("MissingPermission")
        fun localDeviceName(context: Context): String? {
            if (!hasConnectPermission(context)) return null
            return runCatching { adapter(context)?.name?.takeIf { it.isNotBlank() } }.getOrNull()
        }

        @SuppressLint("MissingPermission")
        fun pairedDevices(context: Context): List<BluetoothPeerDevice> {
            if (!hasConnectPermission(context)) return emptyList()
            val bt = adapter(context) ?: return emptyList()
            if (!bt.isEnabled) return emptyList()
            return runCatching {
                bt.bondedDevices.orEmpty().map { dev ->
                    val major = dev.bluetoothClass?.majorDeviceClass ?: 0
                    val kind = when (major) {
                        BluetoothClass.Device.Major.PHONE -> BluetoothPeerDevice.PeerKind.PHONE
                        BluetoothClass.Device.Major.COMPUTER -> BluetoothPeerDevice.PeerKind.COMPUTER
                        BluetoothClass.Device.Major.AUDIO_VIDEO -> BluetoothPeerDevice.PeerKind.AUDIO
                        else -> BluetoothPeerDevice.PeerKind.OTHER
                    }
                    BluetoothPeerDevice(
                        name = dev.name?.takeIf { it.isNotBlank() } ?: dev.address,
                        address = dev.address,
                        device = dev,
                        kind = kind,
                    )
                }.sortedWith(
                    compareBy<BluetoothPeerDevice> {
                        when (it.kind) {
                            BluetoothPeerDevice.PeerKind.PHONE -> 0
                            BluetoothPeerDevice.PeerKind.COMPUTER -> 1
                            BluetoothPeerDevice.PeerKind.OTHER -> 2
                            BluetoothPeerDevice.PeerKind.AUDIO -> 3
                        }
                    }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
                )
            }.getOrDefault(emptyList())
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private var sendJob: Job? = null
    private val activeSocket = AtomicReference<BluetoothSocket?>(null)
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun startServer(): Boolean {
        if (running) return true
        if (!hasConnectPermission(context)) return false
        val bt = adapter(context) ?: return false
        if (!bt.isEnabled) return false

        val ss = try {
            bt.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
        } catch (_: Throwable) {
            return false
        }
        serverSocket = ss
        running = true
        acceptJob = scope.launch {
            try {
                while (running) {
                    val sock = try {
                        ss.accept()
                    } catch (_: IOException) {
                        break
                    }
                    if (!running) {
                        runCatching { sock.close() }
                        break
                    }
                    handleIncomingSocket(sock)
                }
            } finally {
                running = false
                runCatching { ss.close() }
                if (serverSocket === ss) serverSocket = null
            }
        }
        return true
    }

    fun stopServer() {
        running = false
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun stop() {
        stopServer()
        cancelActiveTransfer()
        scope.cancel()
    }

    fun cancelActiveTransfer() {
        sendJob?.cancel()
        sendJob = null
        runCatching { activeSocket.getAndSet(null)?.close() }
        onProgress(null)
    }

    @SuppressLint("MissingPermission")
    fun sendFilesToDevice(
        peer: BluetoothPeerDevice,
        files: List<File>,
        onConnectionFailed: () -> Unit,
    ) {
        val sendable = files.filter { it.isFile && it.canRead() }
        if (sendable.isEmpty()) return
        if (!hasConnectPermission(context)) {
            onConnectionFailed()
            return
        }
        cancelActiveTransfer()
        sendJob = scope.launch {
            var socket: BluetoothSocket? = null
            try {
                socket = peer.device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                activeSocket.set(socket)
                socket.connect()
            } catch (_: Throwable) {
                runCatching { socket?.close() }
                activeSocket.compareAndSet(socket, null)
                onProgress(null)
                onConnectionFailed()
                return@launch
            }

            try {
                val out = DataOutputStream(BufferedOutputStream(socket.outputStream, 32 * 1024))
                val inp = DataInputStream(BufferedInputStream(socket.inputStream, 8 * 1024))
                val totalBytes = sendable.sumOf { it.length().coerceAtLeast(0L) }

                out.write(MAGIC)
                out.writeByte(PROTOCOL_VERSION.toInt())
                out.writeInt(sendable.size)
                for (f in sendable) {
                    val nameBytes = f.name.toByteArray(Charsets.UTF_8)
                    out.writeInt(nameBytes.size)
                    out.write(nameBytes)
                    out.writeLong(f.length().coerceAtLeast(0L))
                }
                out.flush()

                onProgress(
                    BluetoothTransferProgress(
                        peerName = peer.name,
                        currentFileName = sendable[0].name,
                        fileIndex = 0,
                        fileCount = sendable.size,
                        bytesDone = 0L,
                        totalBytes = totalBytes,
                        isSending = true,
                    ),
                )

                val resp = inp.readByte()
                if (resp != RESP_ACCEPTED) {
                    onEvent(BluetoothTransferEvent("${peer.name} declined transfer", isIncoming = false))
                    return@launch
                }

                val buf = ByteArray(16 * 1024)
                var sentTotal = 0L
                var lastReport = 0L
                for ((idx, f) in sendable.withIndex()) {
                    FileInputStream(f).use { fis ->
                        var remaining = f.length().coerceAtLeast(0L)
                        while (remaining > 0L) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val n = fis.read(buf, 0, toRead)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            remaining -= n
                            sentTotal += n
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 100L || sentTotal == totalBytes) {
                                lastReport = now
                                onProgress(
                                    BluetoothTransferProgress(
                                        peerName = peer.name,
                                        currentFileName = f.name,
                                        fileIndex = idx,
                                        fileCount = sendable.size,
                                        bytesDone = sentTotal,
                                        totalBytes = totalBytes,
                                        isSending = true,
                                    ),
                                )
                            }
                        }
                    }
                    onEvent(BluetoothTransferEvent("Sent ${f.name} → ${peer.name}", isIncoming = false, file = f))
                }
                out.flush()
                runCatching { inp.readByte() } // Wait for RESP_COMPLETE ack
            } catch (_: Throwable) {
                if (running) {
                    onEvent(BluetoothTransferEvent("Transfer to ${peer.name} interrupted", isIncoming = false))
                }
            } finally {
                onProgress(null)
                runCatching { socket?.close() }
                activeSocket.compareAndSet(socket, null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleIncomingSocket(socket: BluetoothSocket) {
        activeSocket.set(socket)
        val peerName = runCatching {
            if (hasConnectPermission(context)) socket.remoteDevice?.name?.takeIf { it.isNotBlank() } else null
        }.getOrNull() ?: socket.remoteDevice?.address ?: "Bluetooth device"

        var tempFile: File? = null
        try {
            val inp = DataInputStream(BufferedInputStream(socket.inputStream, 32 * 1024))
            val out = DataOutputStream(BufferedOutputStream(socket.outputStream, 8 * 1024))

            val magic = ByteArray(4)
            inp.readFully(magic)
            if (!magic.contentEquals(MAGIC)) return
            val version = inp.readByte()
            if (version != PROTOCOL_VERSION) return

            val count = inp.readInt()
            if (count <= 0 || count > 1000) return

            val offers = ArrayList<BluetoothFileOffer>(count)
            repeat(count) {
                val nameLen = inp.readInt()
                if (nameLen <= 0 || nameLen > 4096) return
                val nameBytes = ByteArray(nameLen)
                inp.readFully(nameBytes)
                val rawName = String(nameBytes, Charsets.UTF_8)
                val safeName = File(rawName).name.replace(Regex("""[/\\:*?"<>|]"""), "_").ifBlank { "bluetooth_file" }
                val size = inp.readLong()
                if (size < 0L) return
                offers += BluetoothFileOffer(safeName, size)
            }

            val pending = PendingBluetoothReceive(peerName, offers)
            onIncomingRequest(pending)
            val accepted = runBlocking {
                withTimeoutOrNull(90_000L) { pending.decision.await() } ?: false
            }
            if (!accepted) {
                out.writeByte(RESP_DECLINED.toInt())
                out.flush()
                onEvent(BluetoothTransferEvent("Declined transfer from $peerName", isIncoming = true))
                return
            }

            out.writeByte(RESP_ACCEPTED.toInt())
            out.flush()

            val destDir = receiveDir.apply { mkdirs() }
            val totalBytes = offers.sumOf { it.sizeBytes }
            val buf = ByteArray(16 * 1024)
            var receivedTotal = 0L
            var lastReport = 0L

            for ((idx, offer) in offers.withIndex()) {
                val part = File(destDir, ".theka_bt_${System.nanoTime()}.part")
                tempFile = part
                FileOutputStream(part).use { fos ->
                    var remaining = offer.sizeBytes
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val n = inp.read(buf, 0, toRead)
                        if (n <= 0) throw IOException("Unexpected end of stream")
                        fos.write(buf, 0, n)
                        remaining -= n
                        receivedTotal += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 100L || receivedTotal == totalBytes) {
                            lastReport = now
                            onProgress(
                                BluetoothTransferProgress(
                                    peerName = peerName,
                                    currentFileName = offer.name,
                                    fileIndex = idx,
                                    fileCount = offers.size,
                                    bytesDone = receivedTotal,
                                    totalBytes = totalBytes,
                                    isSending = false,
                                ),
                            )
                        }
                    }
                    fos.fd.sync()
                }
                val finalTarget = FileOperations.uniqueTarget(destDir, offer.name)
                if (!part.renameTo(finalTarget)) {
                    part.copyTo(finalTarget, overwrite = true)
                    part.delete()
                }
                tempFile = null
                onFileReceived(finalTarget)
                onEvent(BluetoothTransferEvent("Received ${finalTarget.name} ← $peerName", isIncoming = true, file = finalTarget))
            }

            out.writeByte(RESP_COMPLETE.toInt())
            out.flush()
        } catch (_: Throwable) {
            tempFile?.delete()
            if (running) {
                onEvent(BluetoothTransferEvent("Transfer from $peerName interrupted", isIncoming = true))
            }
        } finally {
            onProgress(null)
            runCatching { socket.close() }
            activeSocket.compareAndSet(socket, null)
        }
    }
}
