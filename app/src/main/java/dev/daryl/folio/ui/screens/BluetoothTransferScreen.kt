package dev.daryl.folio.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.daryl.folio.data.BluetoothPeerDevice
import dev.daryl.folio.data.BluetoothTransferEvent
import dev.daryl.folio.data.BluetoothTransferProgress
import dev.daryl.folio.data.BluetoothTransferService
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.PendingBluetoothReceive
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.I18n
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.FolderPickerSheet
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BluetoothTransferScreen(vm: MainViewModel, screen: Screen.BluetoothTransfer) {
    val context = LocalContext.current
    val view = LocalView.current
    val mainScope = rememberCoroutineScope()

    val adapter = remember { BluetoothTransferService.adapter(context) }
    var hasBtPerms by remember {
        mutableStateOf(
            BluetoothTransferService.hasConnectPermission(context) &&
                BluetoothTransferService.hasAdvertisePermission(context),
        )
    }
    var btEnabled by remember { mutableStateOf(adapter?.isEnabled == true) }
    var receiveDir by remember(screen.receiveDir) { mutableStateOf(screen.receiveDir) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var serverActive by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var activeProgress by remember { mutableStateOf<BluetoothTransferProgress?>(null) }
    var fallbackPeerOffer by remember { mutableStateOf<BluetoothPeerDevice?>(null) }

    val queuedFiles = remember(screen.sessionId) {
        mutableStateListOf<File>().apply { addAll(screen.files.filter { it.isFile }) }
    }
    val events = remember { mutableStateListOf<BluetoothTransferEvent>() }
    val pendingQueue = remember { mutableStateListOf<PendingBluetoothReceive>() }

    LaunchedEffect(screen.files) {
        val existing = queuedFiles.mapTo(HashSet()) { it.absolutePath }
        screen.files.filter { it.isFile && it.absolutePath !in existing }.forEach { queuedFiles.add(it) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasBtPerms = BluetoothTransferService.hasConnectPermission(context) &&
            BluetoothTransferService.hasAdvertisePermission(context)
        btEnabled = adapter?.isEnabled == true
        refreshTick++
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        btEnabled = adapter?.isEnabled == true
        refreshTick++
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode > 0) {
            Toast.makeText(
                context,
                I18n.tr(context, "Phone is now visible to nearby Bluetooth devices"),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        mainScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                uris.mapNotNull { resolveDocumentUriToFile(context, it) }
            }
            val existing = queuedFiles.mapTo(HashSet()) { it.absolutePath }
            resolved.filter { it.isFile && it.absolutePath !in existing }.forEach { queuedFiles.add(it) }
            vm.syncBluetoothFiles(queuedFiles.toList())
        }
    }

    // Listen for Bluetooth adapter on/off state changes in real time
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    btEnabled = state == BluetoothAdapter.STATE_ON
                    refreshTick++
                }
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val service = remember(screen.sessionId) {
        BluetoothTransferService(
            context = context.applicationContext,
            receiveDir = receiveDir,
            onIncomingRequest = { req ->
                mainScope.launch { pendingQueue.add(req) }
            },
            onProgress = { prog ->
                mainScope.launch { activeProgress = prog }
            },
            onEvent = { ev ->
                mainScope.launch { events.add(0, ev) }
            },
            onFileReceived = { file ->
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(file.absolutePath), null, null)
                mainScope.launch { vm.refresh() }
            },
        )
    }

    DisposableEffect(service, view) {
        val prevKeepOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = prevKeepOn
            service.stop()
        }
    }

    LaunchedEffect(hasBtPerms, btEnabled, refreshTick) {
        serverActive = if (hasBtPerms && btEnabled) {
            withContext(Dispatchers.IO) { service.startServer() }
        } else {
            withContext(Dispatchers.IO) { service.stopServer() }
            false
        }
    }

    // Monitor standard Android Bluetooth OPP receive folders while this screen is open
    LaunchedEffect(screen.sessionId) {
        val watchDirs = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "Bluetooth"),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        ).distinctBy { it.absolutePath }
        val known = HashSet<String>()
        val seenSize = HashMap<String, Long>()
        withContext(Dispatchers.IO) {
            watchDirs.forEach { d ->
                d.listFiles()?.forEach { f -> if (f.isFile) known.add(f.absolutePath) }
            }
        }
        while (true) {
            delay(2_500L)
            val arrived = withContext(Dispatchers.IO) {
                buildList {
                    for (d in watchDirs) {
                        val kids = d.listFiles() ?: continue
                        for (f in kids) {
                            if (!f.isFile || f.name.startsWith(".") || f.name.endsWith(".part") || f.name.endsWith(".tmp")) continue
                            val path = f.absolutePath
                            if (path in known) continue
                            val sz = f.length()
                            val prev = seenSize[path]
                            if (prev != null && prev == sz && sz > 0L) {
                                known.add(path)
                                seenSize.remove(path)
                                add(f)
                            } else {
                                seenSize[path] = sz
                            }
                        }
                    }
                }
            }
            for (f in arrived) {
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(f.absolutePath), null, null)
                events.add(0, BluetoothTransferEvent("Received ${f.name} (Bluetooth)", isIncoming = true, file = f))
                vm.refresh()
            }
        }
    }

    val pairedDevices = remember(hasBtPerms, btEnabled, refreshTick) {
        if (hasBtPerms && btEnabled) BluetoothTransferService.pairedDevices(context) else emptyList()
    }
    val localName = remember(hasBtPerms, btEnabled, refreshTick) {
        if (hasBtPerms && btEnabled) BluetoothTransferService.localDeviceName(context) else null
    }

    fun requestBtPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                ),
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun requestEnableBt() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BluetoothTransferService.hasConnectPermission(context)) {
            requestBtPermissions()
            return
        }
        runCatching { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            .onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }
    }

    @SuppressLint("MissingPermission")
    fun requestDiscoverable() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BluetoothTransferService.hasAdvertisePermission(context)) {
            requestBtPermissions()
            return
        }
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        }
        runCatching { discoverableLauncher.launch(intent) }
            .onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }
    }

    BackHandler { vm.stopBluetoothTransfer() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.stopBluetoothTransfer() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = { Text(t("Bluetooth Transfer"), fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = {
                        btEnabled = adapter?.isEnabled == true
                        refreshTick++
                    }) {
                        Icon(Icons.Rounded.Refresh, t("Refresh"))
                    }
                    IconButton(onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    }) {
                        Icon(Icons.Rounded.Settings, t("Bluetooth settings"))
                    }
                },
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
                        onClick = { vm.stopBluetoothTransfer() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(t("Close Bluetooth Transfer"))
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
            if (adapter == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BluetoothDisabled, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            t("Bluetooth hardware isn't available on this device."),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                // Status pill
                val ready = btEnabled && (!hasBtPerms || serverActive)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (ready && hasBtPerms) Color(0xFF16A34A).copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        btEnabled && hasBtPerms -> Color(0xFF22C55E)
                                        btEnabled -> Color(0xFFF59E0B)
                                        else -> MaterialTheme.colorScheme.error
                                    },
                                ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            if (btEnabled) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
                            null,
                            Modifier.size(16.dp),
                            tint = if (btEnabled && hasBtPerms) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                !btEnabled -> t("Bluetooth is turned off")
                                !hasBtPerms -> t("Grant Nearby devices access for direct transfer")
                                localName != null -> "${t("Bluetooth ready")} • $localName"
                                else -> t("Bluetooth ready to send & receive")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Android 12+ permission prompt card (standard system BT sending still works below!)
                if (!hasBtPerms) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                t("Allow Nearby devices"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                t("Needed to list paired devices, make your phone discoverable, and receive files directly between Theka devices."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Button(onClick = ::requestBtPermissions, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Bluetooth, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(t("Grant permission"))
                            }
                        }
                    }
                } else if (!btEnabled) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.BluetoothDisabled, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    t("Turn on Bluetooth to send and receive files."),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Button(onClick = ::requestEnableBt, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Bluetooth, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(t("Enable Bluetooth"))
                            }
                        }
                    }
                }

                // Live transfer progress card (Direct Theka-to-Theka)
                activeProgress?.let { prog ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (prog.isSending) Icons.Rounded.Upload else Icons.Rounded.Download,
                                    null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (prog.isSending) "${t("Sending to")} ${prog.peerName}"
                                    else "${t("Receiving from")} ${prog.peerName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { service.cancelActiveTransfer() }) {
                                    Text(t("Cancel"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                            Text(
                                "${prog.currentFileName} (${prog.fileIndex + 1}/${prog.fileCount})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            LinearProgressIndicator(
                                progress = { prog.fraction },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Text(
                                "${formatSize(prog.bytesDone)} / ${formatSize(prog.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                // Queued files to send card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Upload, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (queuedFiles.isEmpty()) t("Select files to send over Bluetooth")
                                else "${t("Ready to send")}: ${queuedFiles.size} ${t(if (queuedFiles.size == 1) "file" else "files")}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = { filePickerLauncher.launch(arrayOf("*/*")) }) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(t("Add files"))
                            }
                        }

                        if (queuedFiles.isNotEmpty()) {
                            queuedFiles.take(8).forEach { f ->
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 28.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${f.name} (${formatSize(f.length())})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            queuedFiles.remove(f)
                                            vm.syncBluetoothFiles(queuedFiles.toList())
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = t("Remove"),
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (queuedFiles.size > 8) {
                                Text(
                                    "+${queuedFiles.size - 8} ${t("more")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 28.dp),
                                )
                            }

                            Button(
                                onClick = {
                                    val filesToSend = queuedFiles.toList()
                                    if (FileIntents.sendViaBluetooth(context, filesToSend)) {
                                        val label = if (filesToSend.size == 1) {
                                            "Shared ${filesToSend[0].name} via Bluetooth"
                                        } else {
                                            "Shared ${filesToSend.size} files via Bluetooth"
                                        }
                                        events.add(0, BluetoothTransferEvent(label, isIncoming = false, file = filesToSend.singleOrNull()))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(t("Send via Bluetooth"))
                            }
                            Text(
                                t("Works with any PC, Mac, Linux machine, or phone — or tap a paired Theka phone below for direct transfer (supports APKs)."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Receive & discoverability card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                t("Receive files"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        FilledTonalButton(
                            onClick = ::requestDiscoverable,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t("Make discoverable (5 min)"))
                        }
                        HorizontalDivider()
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
                                    "${t("Save received files to")}: ${receiveDir.name.ifEmpty { receiveDir.absolutePath }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    receiveDir.absolutePath,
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
                        Text(
                            t("Theka-to-Theka transfers save to this folder; standard Bluetooth files from a PC or another phone arrive in Downloads / Bluetooth."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Paired devices card (Direct Theka transfer + quick pairing shortcut)
                if (hasBtPerms && btEnabled) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    t("Paired devices"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                                }) {
                                    Text(t("Pair new"))
                                }
                            }
                            if (pairedDevices.isEmpty()) {
                                Text(
                                    t("No paired Bluetooth devices found. Tap Pair new to connect a PC or phone."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                pairedDevices.forEach { peer ->
                                    val icon = when (peer.kind) {
                                        BluetoothPeerDevice.PeerKind.PHONE -> Icons.Rounded.PhoneAndroid
                                        BluetoothPeerDevice.PeerKind.COMPUTER -> Icons.Rounded.Computer
                                        BluetoothPeerDevice.PeerKind.AUDIO -> Icons.Rounded.BluetoothAudio
                                        BluetoothPeerDevice.PeerKind.OTHER -> Icons.Rounded.Bluetooth
                                    }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = queuedFiles.isNotEmpty() && activeProgress == null) {
                                                service.sendFilesToDevice(
                                                    peer = peer,
                                                    files = queuedFiles.toList(),
                                                    onConnectionFailed = {
                                                        mainScope.launch { fallbackPeerOffer = peer }
                                                    },
                                                )
                                            }
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            icon,
                                            null,
                                            tint = if (peer.kind == BluetoothPeerDevice.PeerKind.AUDIO) {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            } else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                peer.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                if (queuedFiles.isNotEmpty()) t("Tap for direct Theka transfer")
                                                else peer.address,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (queuedFiles.isNotEmpty()) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = t("Send"),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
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
                                            if (ev.isIncoming && receivedFile != null && receivedFile.exists()) {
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
                                                    vm.stopBluetoothTransfer()
                                                    if (targetFilter != null) {
                                                        vm.openMedia(targetFilter, recent = false)
                                                    } else {
                                                        receivedFile.parentFile?.let { vm.openFolder(it, galleryMode = false) }
                                                    }
                                                }
                                            } else Modifier,
                                        )
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (ev.isIncoming) Icons.Rounded.Download else Icons.Rounded.Upload,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = if (ev.isIncoming) Color(0xFF22C55E) else MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        ev.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (ev.isIncoming && receivedFile != null) {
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

    // Incoming direct Theka Bluetooth approval dialog
    val pending = pendingQueue.firstOrNull()
    if (pending != null) {
        AlertDialog(
            onDismissRequest = {
                pending.decision.complete(false)
                pendingQueue.remove(pending)
            },
            icon = { Icon(Icons.Rounded.Bluetooth, null) },
            title = { Text(t("Incoming Bluetooth transfer")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${t("From")}: ${pending.senderName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val summary = if (pending.files.size == 1) {
                        pending.files[0].name
                    } else {
                        "${pending.files.size} ${t("files")} (${pending.files[0].name}, …)"
                    }
                    Text(summary, style = MaterialTheme.typography.bodyMedium)
                    if (pending.totalBytes > 0L) {
                        Text(
                            "${t("Size")}: ${formatSize(pending.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${t("Save received files to")}: ${receiveDir.name.ifEmpty { receiveDir.absolutePath }}",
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

    // Automatic fallback offer if the remote device isn't running Theka's Bluetooth screen (e.g. a PC or another phone)
    fallbackPeerOffer?.let { peer ->
        AlertDialog(
            onDismissRequest = { fallbackPeerOffer = null },
            icon = { Icon(Icons.Rounded.Bluetooth, null) },
            title = { Text(t("Use standard Bluetooth?")) },
            text = {
                Text(
                    t("Couldn't connect directly to Theka on \"${peer.name}\". Send using standard Bluetooth instead (works with any PC or phone)?"),
                )
            },
            confirmButton = {
                Button(onClick = {
                    fallbackPeerOffer = null
                    val filesToSend = queuedFiles.toList()
                    if (FileIntents.sendViaBluetooth(context, filesToSend)) {
                        events.add(0, BluetoothTransferEvent("Shared ${filesToSend.size} file(s) via Bluetooth", isIncoming = false))
                    }
                }) {
                    Text(t("Send via Bluetooth"))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { fallbackPeerOffer = null }) {
                    Text(t("Cancel"))
                }
            },
        )
    }

    if (showFolderPicker) {
        val quickFolders = remember(vm.volumes) {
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
                vm.volumes.filter { it.root.isDirectory }.forEach { v ->
                    add(Triple(v.name, v.root, v.isRemovable))
                }
            }
        }
        FolderPickerSheet(
            title = t("Choose receive folder"),
            quickSectionTitle = t("Quick folders"),
            quickFolders = quickFolders,
            currentDir = receiveDir,
            recentDestinations = vm.recentDestinations,
            pinnedFolders = vm.pinnedFolders,
            volumes = vm.volumes,
            quickFoldersFirst = false,
            onPick = { dir ->
                receiveDir = dir
                service.receiveDir = dir
                vm.setBluetoothReceiveDir(dir)
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false },
        )
    }
}

private fun resolveDocumentUriToFile(context: Context, uri: Uri): File? {
    if (uri.scheme == "file") {
        return uri.path?.let { File(it) }?.takeIf { it.isFile }
    }
    if (DocumentsContract.isDocumentUri(context, uri) &&
        uri.authority == "com.android.externalstorage.documents"
    ) {
        val docId = DocumentsContract.getDocumentId(uri)
        val parts = docId.split(":", limit = 2)
        if (parts.size == 2) {
            val root = if (parts[0].equals("primary", ignoreCase = true)) {
                Environment.getExternalStorageDirectory()
            } else {
                File("/storage/${parts[0]}")
            }
            val direct = File(root, parts[1])
            if (direct.isFile && direct.canRead()) return direct
        }
    }
    return runCatching {
        val dir = File(context.cacheDir, "bt_send_queue").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { old -> if (old.isFile && old.lastModified() < cutoff) old.delete() }
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "file_${System.currentTimeMillis()}"
        val safeName = name.replace(Regex("""[/\\:*?"<>|]"""), "_")
        val out = File(dir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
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
