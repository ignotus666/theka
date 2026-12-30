package dev.daryl.folio.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.PendingUpload
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.TransferEvent
import dev.daryl.folio.data.WifiTransferServer
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.QrCodeView
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiTransferScreen(vm: MainViewModel, screen: Screen.WifiTransfer) {
    val context = LocalContext.current
    val view = LocalView.current
    var pinEnabled by remember { mutableStateOf(false) }
    var pinCode by remember { mutableStateOf("%04d".format((1000..9999).random())) }
    var uploadDir by remember(screen.uploadDir) { mutableStateOf(screen.uploadDir) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var ipUrl by remember { mutableStateOf<String?>(null) }
    var friendlyUrl by remember { mutableStateOf("http://theka.local:8080") }
    val events = remember { mutableStateListOf<TransferEvent>() }
    val pendingQueue = remember { mutableStateListOf<PendingUpload>() }
    var sharedVersion by remember { mutableIntStateOf(0) }
    val mainScope = remember { CoroutineScope(Dispatchers.Main) }

    val server = remember(screen.sessionId) {
        WifiTransferServer(
            context = context.applicationContext,
            initialFiles = screen.files,
            uploadDir = uploadDir,
            pinEnabled = pinEnabled,
            pinCode = pinCode,
            onPendingUpload = { req ->
                mainScope.launch { pendingQueue.add(req) }
            },
            onEvent = { ev ->
                mainScope.launch { events.add(0, ev) }
            },
            onFileReceived = { file ->
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(file.absolutePath), null, null)
                mainScope.launch { vm.refresh() }
            },
            onSharedChanged = { remaining ->
                mainScope.launch {
                    sharedVersion++
                    vm.syncWifiSharedFiles(remaining)
                }
            },
        )
    }

    LaunchedEffect(screen.files) {
        if (screen.files.isNotEmpty()) {
            server.addSharedFiles(screen.files)
        }
    }

    DisposableEffect(server, view) {
        val prevKeepOn = view.keepScreenOn
        view.keepScreenOn = true
        val ok = server.start()
        started = ok
        ipUrl = server.ipUrl
        friendlyUrl = server.friendlyUrl
        onDispose {
            view.keepScreenOn = prevKeepOn
            server.stop()
        }
    }

    val copiedMsg = t("Address copied")
    fun copyUrl(url: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Theka URL", url))
        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
    }

    BackHandler { vm.stopWifiTransfer() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.stopWifiTransfer() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = { Text(t("Wi-Fi Transfer"), fontWeight = FontWeight.SemiBold) },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = { vm.stopWifiTransfer() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(t("Stop server"))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!started || ipUrl == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.WifiOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            t("Connect to Wi-Fi to share files with your PC or another device."),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                // Status pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.16f),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF22C55E)))
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Wifi, null, Modifier.size(16.dp), tint = Color(0xFF22C55E))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            t("Open this address in any browser on the same Wi-Fi"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Friendly address + Direct IP card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { copyUrl(friendlyUrl) }
                                .padding(4.dp),
                        ) {
                            Text(
                                t("Easy address"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    friendlyUrl,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        HorizontalDivider()

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { copyUrl(ipUrl!!) }
                                .padding(4.dp),
                        ) {
                            Text(
                                t("Direct IP (if theka.local doesn't open)"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    ipUrl!!,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // QR code for scanning with another phone/tablet
                QrCodeView(content = ipUrl!!, size = 184.dp)

                // Optional 4-digit PIN card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t("Require 4-digit PIN"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    t("Protects access on shared Wi-Fi"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = pinEnabled,
                                onCheckedChange = { enabled ->
                                    pinEnabled = enabled
                                    server.pinEnabled = enabled
                                },
                            )
                        }
                        if (pinEnabled) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    pinCode,
                                    fontSize = 26.sp,
                                    letterSpacing = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    val next = "%04d".format((1000..9999).random())
                                    pinCode = next
                                    server.pinCode = next
                                }) {
                                    Icon(Icons.Rounded.Refresh, t("New PIN"))
                                }
                            }
                        }
                    }
                }

                // Shared files & Upload folder summary
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sharedEntries = remember(sharedVersion) { server.sharedList() }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Upload, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            val count = sharedEntries.size
                            Text(
                                if (count == 0) t("No files queued for download (upload-only)")
                                else "${t("Sharing")}: $count ${t(if (count == 1) "file" else "files")}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (sharedEntries.isNotEmpty()) {
                            sharedEntries.take(8).forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 28.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        entry.file.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { server.removeShared(entry.id) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove",
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showFolderPicker = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${t("Save uploads to")}: ${uploadDir.name.ifEmpty { uploadDir.absolutePath }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    uploadDir.absolutePath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                t("Change"),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Live activity log
                if (events.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                t("Activity"),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            events.take(15).forEach { ev ->
                                val receivedFile = ev.file
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (ev.isUpload && receivedFile != null && receivedFile.exists()) {
                                                Modifier.clickable {
                                                    val cat = FileTypes.category(receivedFile, isDir = false)
                                                    val targetFilter = when (cat) {
                                                        FileCategory.IMAGE -> MediaFilter.IMAGES
                                                        FileCategory.VIDEO -> MediaFilter.VIDEOS
                                                        FileCategory.AUDIO -> MediaFilter.AUDIO
                                                        FileCategory.DOCUMENT, FileCategory.TEXT, FileCategory.CODE -> MediaFilter.DOCUMENTS
                                                        FileCategory.ARCHIVE -> MediaFilter.ARCHIVES
                                                        FileCategory.APK -> MediaFilter.APKS
                                                        else -> null
                                                    }
                                                    vm.stopWifiTransfer()
                                                    if (targetFilter != null) {
                                                        vm.openMedia(targetFilter, recent = false)
                                                    } else {
                                                        receivedFile.parentFile?.let { vm.openFolder(it, galleryMode = false) }
                                                    }
                                                }
                                            } else Modifier
                                        )
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (ev.isUpload) Icons.Rounded.Download else Icons.Rounded.Upload,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = if (ev.isUpload) Color(0xFF22C55E) else MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        ev.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (ev.isUpload && receivedFile != null) {
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = "Open",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    val pending = pendingQueue.firstOrNull()
    if (pending != null) {
        AlertDialog(
            onDismissRequest = {
                pending.decision.complete(false)
                pendingQueue.remove(pending)
            },
            icon = { Icon(Icons.Rounded.Download, null) },
            title = { Text(t("Incoming file")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        pending.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (pending.sizeBytes > 0L) {
                        Text(
                            "${t("Size")}: ${formatSize(pending.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${t("Save uploads to")}: ${uploadDir.name.ifEmpty { uploadDir.absolutePath }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    pending.decision.complete(true)
                    pendingQueue.remove(pending)
                }) {
                    Text(t("Accept"))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pending.decision.complete(false)
                    pendingQueue.remove(pending)
                }) {
                    Text(t("Decline"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    if (showFolderPicker) {
        UploadFolderPickerSheet(
            currentDir = uploadDir,
            recentDestinations = vm.recentDestinations,
            pinnedFolders = vm.pinnedFolders,
            volumes = vm.volumes,
            onPick = { dir ->
                uploadDir = dir
                server.uploadDir = dir
                server.notifyUploadDirChanged()
                vm.setWifiUploadDir(dir)
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UploadFolderPickerSheet(
    currentDir: File,
    recentDestinations: List<String>,
    pinnedFolders: List<String>,
    volumes: List<StorageVolumeInfo>,
    onPick: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    var browsingDir by remember { mutableStateOf<File?>(null) }

    val quickFolders = remember(volumes) {
        buildList {
            val std = listOf(
                "Downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                "Pictures" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "DCIM" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                "Music" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "Movies" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            )
            std.forEach { (name, f) -> if (f.isDirectory) add(Triple(name, f, false)) }
            volumes.filter { it.root.isDirectory }.forEach { v ->
                add(Triple(v.name, v.root, v.isRemovable))
            }
        }
    }
    val recentDirs = remember(recentDestinations) {
        recentDestinations.map { File(it) }.filter { it.isDirectory }
    }
    val pinnedDirs = remember(pinnedFolders) {
        pinnedFolders.map { File(it) }.filter { it.isDirectory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            val activeBrowse = browsingDir
            if (activeBrowse != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        val parent = activeBrowse.parentFile
                        val isVolumeRoot = volumes.any { it.root.absolutePath == activeBrowse.absolutePath }
                        browsingDir = if (parent != null && !isVolumeRoot && parent.canRead()) parent else null
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Up")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeBrowse.name.ifEmpty { activeBrowse.absolutePath },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            activeBrowse.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { onPick(activeBrowse) }) {
                        Text(t("Use this folder"), fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                val subdirs = remember(activeBrowse) {
                    activeBrowse.listFiles()
                        ?.filter { it.isDirectory && !it.name.startsWith(".") }
                        ?.sortedBy { it.name.lowercase() }
                        .orEmpty()
                }
                if (subdirs.isEmpty()) {
                    Text(
                        t("No subfolders"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                } else {
                    subdirs.forEach { sub ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { browsingDir = sub }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(sub.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text(
                    t("Choose upload folder"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                if (recentDirs.isNotEmpty()) {
                    Text(t("Recent"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp))
                    recentDirs.forEach { dir ->
                        UploadFolderRow(
                            name = dir.name.ifEmpty { dir.absolutePath },
                            path = dir.absolutePath,
                            icon = Icons.Rounded.History,
                            selected = dir.absolutePath == currentDir.absolutePath,
                            onSelect = { onPick(dir) },
                            onBrowse = { browsingDir = dir },
                        )
                    }
                }

                if (pinnedDirs.isNotEmpty()) {
                    Text(t("Pinned"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp))
                    pinnedDirs.forEach { dir ->
                        UploadFolderRow(
                            name = dir.name.ifEmpty { dir.absolutePath },
                            path = dir.absolutePath,
                            icon = Icons.Rounded.PushPin,
                            selected = dir.absolutePath == currentDir.absolutePath,
                            onSelect = { onPick(dir) },
                            onBrowse = { browsingDir = dir },
                        )
                    }
                }

                Text(t("Quick folders"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp))
                quickFolders.forEach { (label, dir, isSd) ->
                    UploadFolderRow(
                        name = label,
                        path = dir.absolutePath,
                        icon = if (isSd) Icons.Rounded.SdCard else Icons.Rounded.Folder,
                        selected = dir.absolutePath == currentDir.absolutePath,
                        onSelect = { onPick(dir) },
                        onBrowse = { browsingDir = dir },
                    )
                }
            }
        }
    }
}

@Composable
private fun UploadFolderRow(
    name: String,
    path: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onSelect: () -> Unit,
    onBrowse: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onBrowse) {
            Icon(Icons.Rounded.ChevronRight, "Browse subfolders", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
