package dev.daryl.folio.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.DocumentParser
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.VaultAuthType
import dev.daryl.folio.data.VaultEntry
import dev.daryl.folio.data.VaultManager
import kotlinx.coroutines.delay
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.t
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.CategoryBadge
import dev.daryl.folio.ui.components.TextInputDialog
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

@Composable
fun VaultScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    var changingAuth by remember { mutableStateOf(false) }

    // Prevent screenshots/recents previews while inside Safe Vault, and lock cleanly on exit
    // (skipping lock when temporarily pushing the built-in PhotoViewer for a vaulted image).
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (vm.screen !is Screen.Vault &&
                vm.screen !is Screen.PhotoViewer &&
                vm.screen !is Screen.PdfViewer &&
                vm.screen !is Screen.DocumentViewer &&
                vm.screen !is Screen.TextViewer
            ) {
                vm.lockVault()
            }
        }
    }

    BackHandler {
        if (changingAuth) {
            changingAuth = false
        } else {
            vm.back()
        }
    }

    when {
        !vm.vaultConfigured -> VaultSetupView(
            isChangeMode = false,
            initialType = VaultAuthType.PIN,
            initialBiometric = VaultManager.canUseBiometrics(context),
            snackbar = snackbar,
            onBack = { vm.back() },
            onComplete = { type, secret, bio ->
                vm.configureVault(type, secret, bio)
            },
        )
        changingAuth -> VaultSetupView(
            isChangeMode = true,
            initialType = vm.vaultAuthType,
            initialBiometric = vm.vaultBiometricEnabled,
            snackbar = snackbar,
            onBack = { changingAuth = false },
            onComplete = { type, secret, bio ->
                vm.configureVault(type, secret, bio)
                changingAuth = false
                vm.message("Unlock method updated")
            },
        )
        !vm.vaultUnlocked -> VaultLockView(
            authType = vm.vaultAuthType,
            biometricEnabled = vm.vaultBiometricEnabled,
            isActive = vm.screen is Screen.Vault,
            lockoutRemainingMs = vm::vaultLockoutRemainingMs,
            snackbar = snackbar,
            onBack = { vm.back() },
            onVerify = vm::verifyVaultSecret,
            onBiometricSuccess = vm::unlockVaultWithBiometric,
        )
        else -> VaultUnlockedView(
            vm = vm,
            snackbar = snackbar,
            onChangeAuth = { changingAuth = true },
            onLock = { vm.back() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultSetupView(
    isChangeMode: Boolean,
    initialType: VaultAuthType,
    initialBiometric: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onComplete: (VaultAuthType, String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val hasBiometric = remember { VaultManager.canUseBiometrics(context) }
    var method by remember {
        mutableStateOf(if (initialType == VaultAuthType.PATTERN) VaultAuthType.PATTERN else VaultAuthType.PIN)
    }
    var useBiometric by remember { mutableStateOf(initialBiometric && hasBiometric) }
    var firstSecret by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = {
                    Text(
                        if (isChangeMode) "Change unlock method" else "Set up Safe Vault",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!isChangeMode) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                ) {
                    Text(
                        "Files moved here are encrypted and hidden from all other apps. " +
                            "Note: uninstalling Theka permanently deletes files still inside the vault unless restored first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // Method selector (PIN vs Pattern)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = method == VaultAuthType.PIN,
                    onClick = {
                        method = VaultAuthType.PIN
                        firstSecret = null
                        pinInput = ""
                        errorText = null
                    },
                    leadingIcon = { Icon(Icons.Rounded.Pin, null, Modifier.size(18.dp)) },
                    label = { Text(t("PIN")) },
                )
                FilterChip(
                    selected = method == VaultAuthType.PATTERN,
                    onClick = {
                        method = VaultAuthType.PATTERN
                        firstSecret = null
                        pinInput = ""
                        errorText = null
                    },
                    leadingIcon = { Icon(Icons.Rounded.GridOn, null, Modifier.size(18.dp)) },
                    label = { Text(t("Pattern")) },
                )
            }

            if (hasBiometric) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Fingerprint, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Also unlock with fingerprint",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = useBiometric, onCheckedChange = { useBiometric = it })
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            val prompt = when {
                method == VaultAuthType.PIN && firstSecret == null -> "Choose a PIN (4–8 digits)"
                method == VaultAuthType.PIN -> "Confirm your PIN"
                firstSecret == null -> "Draw an unlock pattern (min 4 dots)"
                else -> "Draw the pattern again to confirm"
            }
            Text(prompt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)

            if (errorText != null) {
                Spacer(Modifier.height(6.dp))
                Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(16.dp))

            if (method == VaultAuthType.PIN) {
                PinDots(count = pinInput.length, max = 8)
                Spacer(Modifier.height(20.dp))
                PinPad(
                    onDigit = { d ->
                        if (pinInput.length < 8) {
                            pinInput += d
                            errorText = null
                        }
                    },
                    onBackspace = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                    onSubmit = {
                        if (pinInput.length < 4) {
                            errorText = "PIN must be at least 4 digits"
                        } else if (firstSecret == null) {
                            firstSecret = pinInput
                            pinInput = ""
                        } else if (pinInput != firstSecret) {
                            errorText = "PINs didn't match — try again"
                            firstSecret = null
                            pinInput = ""
                        } else {
                            onComplete(VaultAuthType.PIN, pinInput, useBiometric)
                        }
                    },
                    submitEnabled = pinInput.length >= 4,
                )
            } else {
                PatternLockGrid(
                    modifier = Modifier.size(268.dp),
                    onPatternComplete = { pattern ->
                        if (pattern.size < 4) {
                            errorText = "Connect at least 4 dots"
                        } else {
                            val key = pattern.joinToString("-")
                            if (firstSecret == null) {
                                firstSecret = key
                                errorText = null
                            } else if (key != firstSecret) {
                                errorText = "Patterns didn't match — draw again"
                                firstSecret = null
                            } else {
                                onComplete(VaultAuthType.PATTERN, key, useBiometric)
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultLockView(
    authType: VaultAuthType,
    biometricEnabled: Boolean,
    isActive: Boolean,
    lockoutRemainingMs: () -> Long,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onVerify: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableIntStateOf(((lockoutRemainingMs() + 999L) / 1000L).toInt()) }

    LaunchedEffect(lockoutSec) {
        if (lockoutSec > 0) {
            delay(1000)
            lockoutSec = ((lockoutRemainingMs() + 999L) / 1000L).toInt()
        }
    }

    val triggerBio = {
        VaultManager.promptBiometric(
            context = context,
            title = "Unlock Safe Vault",
            subtitle = "Use your fingerprint to access private files",
            onSuccess = onBiometricSuccess,
            onFallback = {},
        )
    }

    LaunchedEffect(biometricEnabled, isActive) {
        if (isActive && biometricEnabled && lockoutSec == 0) triggerBio()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = { Text(t("Safe Vault"), fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                when {
                    lockoutSec > 0 -> "Too many attempts"
                    authType == VaultAuthType.PIN -> "Enter your PIN"
                    else -> "Draw your unlock pattern"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            val statusMessage = if (lockoutSec > 0) "Try again in ${lockoutSec}s" else errorText
            if (statusMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(20.dp))

            if (lockoutSec == 0) {
                if (authType == VaultAuthType.PIN) {
                    PinDots(count = pinInput.length, max = 8)
                    Spacer(Modifier.height(20.dp))
                    PinPad(
                        onDigit = { d ->
                            if (pinInput.length < 8) {
                                pinInput += d
                                errorText = null
                            }
                        },
                        onBackspace = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                        onSubmit = {
                            if (!onVerify(pinInput)) {
                                lockoutSec = ((lockoutRemainingMs() + 999L) / 1000L).toInt()
                                errorText = if (lockoutSec > 0) null else "Wrong PIN"
                                pinInput = ""
                            }
                        },
                        submitEnabled = pinInput.length >= 4,
                    )
                } else {
                    PatternLockGrid(
                        modifier = Modifier.size(268.dp),
                        onPatternComplete = { pattern ->
                            if (!onVerify(pattern.joinToString("-"))) {
                                lockoutSec = ((lockoutRemainingMs() + 999L) / 1000L).toInt()
                                errorText = if (lockoutSec > 0) null else "Wrong pattern"
                            }
                        },
                    )
                }
            }

            if (biometricEnabled && lockoutSec == 0) {
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(onClick = triggerBio) {
                    Icon(Icons.Rounded.Fingerprint, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Use fingerprint"))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun VaultUnlockedView(
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    onChangeAuth: () -> Unit,
    onLock: () -> Unit,
) {
    val entries = vm.vaultEntries
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val selectionMode = selectedIds.isNotEmpty()
    var confirmDelete by remember { mutableStateOf<List<VaultEntry>?>(null) }
    var confirmExternalOpen by remember { mutableStateOf<VaultEntry?>(null) }
    var vaultMenu by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, "Clear selection")
                        }
                    },
                    title = { Text(t("${selectedIds.size} selected"), fontWeight = FontWeight.SemiBold) },
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onLock) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    },
                    title = {
                        Column {
                            Text(t("Safe Vault"), fontWeight = FontWeight.SemiBold)
                            Text(
                                if (entries.size == 1) "1 encrypted file" else "${entries.size} encrypted files",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onChangeAuth) {
                            Icon(Icons.Rounded.Key, "Change unlock method")
                        }
                        IconButton(onClick = onLock) {
                            Icon(Icons.Rounded.Lock, "Lock vault")
                        }
                        Box {
                            IconButton(onClick = { vaultMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, "More")
                            }
                            DropdownMenu(vaultMenu, onDismissRequest = { vaultMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(t("Export encrypted backup")) },
                                    leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) },
                                    enabled = entries.isNotEmpty(),
                                    onClick = { vaultMenu = false; showExportDialog = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Import backup from Downloads")) },
                                    leadingIcon = { Icon(Icons.Rounded.UploadFile, null) },
                                    onClick = { vaultMenu = false; showImportDialog = true },
                                )
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = selectionMode) {
                val chosen = entries.filter { it.id in selectedIds }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                selectedIds = emptySet()
                                vm.restoreFromVault(chosen)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t("Restore"))
                        }
                        Button(
                            onClick = { confirmDelete = chosen },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t("Delete"))
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.LockOpen,
                    title = "Your Safe Vault is empty",
                    message = "Use \"Move to Safe Vault\" from any file's menu or selection bar to encrypt and hide files here.",
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 80.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                items(entries, key = { it.id }) { entry ->
                    val isSelected = entry.id in selectedIds
                    var rowMenu by remember { mutableStateOf(false) }
                    val parentName = remember(entry.originalPath) {
                        File(entry.originalPath).parentFile?.name ?: ""
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .combinedClickable(
                                onClick = {
                                    val canOpenInApp = entry.category == FileCategory.IMAGE ||
                                        entry.category == FileCategory.PDF ||
                                        entry.category == FileCategory.TEXT ||
                                        entry.category == FileCategory.CODE ||
                                        FileTypes.extension(entry.name) in DocumentParser.supportedExtensions
                                    if (selectionMode) {
                                        selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                    } else if (canOpenInApp) {
                                        vm.openVaultEntry(entry)
                                    } else {
                                        confirmExternalOpen = entry
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                },
                            )
                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (entry.category == FileCategory.IMAGE) {
                            VaultRamThumbnail(entry, vm)
                        } else {
                            CategoryBadge(entry.category)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis,
                            )
                            Text(
                                "${formatSize(entry.size)}  •  ${formatDate(entry.lastModified)}" +
                                    if (parentName.isNotEmpty()) "  •  from $parentName" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selectionMode) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = {
                                    selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                },
                            )
                        } else {
                            Box {
                                IconButton(onClick = { rowMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                DropdownMenu(rowMenu, onDismissRequest = { rowMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(t("Restore to original folder")) },
                                        leadingIcon = { Icon(Icons.Rounded.Restore, null) },
                                        onClick = {
                                            rowMenu = false
                                            vm.restoreFromVault(listOf(entry))
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            rowMenu = false
                                            confirmDelete = listOf(entry)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        TextInputDialog(
            title = "Export encrypted backup",
            initial = "",
            confirmLabel = "Export",
            password = true,
            icon = Icons.Rounded.SaveAlt,
            message = "Choose a password. Your files will be exported as a standard AES-256 encrypted Theka_Vault_Backup.zip in Downloads — openable with 7-Zip, WinRAR, or Theka.",
            onConfirm = { pw ->
                showExportDialog = false
                vm.exportVaultBackup(pw)
            },
            onDismiss = { showExportDialog = false },
        )
    }

    if (showImportDialog) {
        TextInputDialog(
            title = "Import vault backup",
            initial = "",
            confirmLabel = "Import",
            password = true,
            icon = Icons.Rounded.UploadFile,
            message = "Enter the password for the latest Theka_Vault_Backup.zip in your Downloads folder.",
            onConfirm = { pw ->
                showImportDialog = false
                vm.importVaultBackupFromDownloads(pw)
            },
            onDismiss = { showImportDialog = false },
        )
    }

    confirmExternalOpen?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmExternalOpen = null },
            title = { Text("Open in external app?") },
            text = {
                Text(
                    "\"${entry.name}\" will be temporarily decrypted so an external app can open it. " +
                        "External apps may keep their own thumbnail or recent-files copy. " +
                        "Theka clears its temporary copy as soon as you return."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmExternalOpen = null
                    vm.openVaultEntry(entry)
                }) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExternalOpen = null }) { Text("Cancel") }
            },
        )
    }

    confirmDelete?.let { list ->
        val what = if (list.size == 1) "\"${list[0].name}\"" else "${list.size} vaulted files"
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete $what?") },
            text = { Text("This permanently deletes the encrypted file(s) from your Safe Vault and can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    selectedIds = emptySet()
                    vm.deleteFromVault(list)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun VaultRamThumbnail(entry: VaultEntry, vm: MainViewModel) {
    val bmp by produceState<Bitmap?>(null, entry.id) {
        value = withContext(Dispatchers.IO) { vm.decodeVaultThumbnail(entry) }
    }
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CategoryBadge(entry.category, size = 48.dp)
        }
    }
}

@Composable
private fun PinDots(count: Int, max: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val visibleDots = maxOf(4, count).coerceAtMost(max)
        for (i in 0 until visibleDots) {
            val filled = i < count
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                        if (filled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
            )
        }
    }
}

@Composable
private fun PinPad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    submitEnabled: Boolean,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("BACK", "0", "OK"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { key ->
                    when (key) {
                        "BACK" -> Surface(
                            onClick = onBackspace,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace")
                            }
                        }
                        "OK" -> Surface(
                            onClick = onSubmit,
                            enabled = submitEnabled,
                            shape = CircleShape,
                            color = if (submitEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Check, "Confirm",
                                    tint = if (submitEnabled) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                        else -> Surface(
                            onClick = { onDigit(key) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(key, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternLockGrid(
    modifier: Modifier = Modifier,
    onPatternComplete: (List<Int>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnComplete by rememberUpdatedState(onPatternComplete)
    val selected = remember { mutableStateListOf<Int>() }
    var currentFinger by remember { mutableStateOf<Offset?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val inactive = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier
            .aspectRatio(1f)
            .pointerInput(Unit) {
                val cell = size.width / 3f
                val hitRadius = cell * 0.36f
                fun dotCenter(index: Int): Offset =
                    Offset((index % 3) * cell + cell / 2f, (index / 3) * cell + cell / 2f)

                fun checkHit(pos: Offset) {
                    for (i in 0 until 9) {
                        if (i !in selected && hypot(pos.x - dotCenter(i).x, pos.y - dotCenter(i).y) <= hitRadius) {
                            selected.add(i)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            break
                        }
                    }
                }

                detectDragGestures(
                    onDragStart = { start ->
                        selected.clear()
                        currentFinger = start
                        checkHit(start)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentFinger = change.position
                        checkHit(change.position)
                    },
                    onDragEnd = {
                        val result = selected.toList()
                        currentFinger = null
                        selected.clear()
                        if (result.isNotEmpty()) latestOnComplete(result)
                    },
                    onDragCancel = {
                        currentFinger = null
                        selected.clear()
                    },
                )
            },
    ) {
        val cell = size.width / 3f
        fun dotCenter(index: Int): Offset =
            Offset((index % 3) * cell + cell / 2f, (index / 3) * cell + cell / 2f)

        // Connecting lines between selected dots
        val lineStroke = 5.dp.toPx()
        for (i in 0 until selected.size - 1) {
            drawLine(
                color = primary.copy(alpha = 0.7f),
                start = dotCenter(selected[i]),
                end = dotCenter(selected[i + 1]),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round,
            )
        }
        val finger = currentFinger
        if (finger != null && selected.isNotEmpty()) {
            drawLine(
                color = primary.copy(alpha = 0.45f),
                start = dotCenter(selected.last()),
                end = finger,
                strokeWidth = lineStroke,
                cap = StrokeCap.Round,
            )
        }

        // 3x3 dots
        for (i in 0 until 9) {
            val c = dotCenter(i)
            val isHit = i in selected
            if (isHit) {
                drawCircle(color = primaryContainer, radius = 22.dp.toPx(), center = c)
            }
            drawCircle(
                color = if (isHit) primary else inactive,
                radius = if (isHit) 9.dp.toPx() else 7.dp.toPx(),
                center = c,
            )
        }
    }
}
