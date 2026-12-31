package dev.daryl.folio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.daryl.folio.data.AppLanguage
import dev.daryl.folio.data.NavBarAutoHide
import dev.daryl.folio.data.ThemeMode
import dev.daryl.folio.ui.I18n
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.BuiltInNowPlayingBar
import dev.daryl.folio.ui.components.FileDialogs
import dev.daryl.folio.ui.components.FileTreeDrawer
import dev.daryl.folio.ui.components.NowPlayingBar
import dev.daryl.folio.ui.components.ProgressDialog
import dev.daryl.folio.ui.components.rememberFileDialogState
import dev.daryl.folio.ui.screens.ArchiveBrowserScreen
import dev.daryl.folio.ui.screens.AudioPlayerScreen
import dev.daryl.folio.ui.screens.BluetoothTransferScreen
import dev.daryl.folio.ui.screens.BrowserScreen
import dev.daryl.folio.ui.screens.CollageScreen
import dev.daryl.folio.ui.screens.DocumentViewerScreen
import dev.daryl.folio.ui.screens.HomeScreen
import dev.daryl.folio.ui.screens.ManageFoldersScreen
import dev.daryl.folio.ui.screens.MediaScreen
import dev.daryl.folio.ui.screens.FtpServerScreen
import dev.daryl.folio.ui.screens.PdfViewerScreen
import dev.daryl.folio.ui.screens.PermissionScreen
import dev.daryl.folio.ui.screens.PhotoEditorScreen
import dev.daryl.folio.ui.screens.PhotoViewerScreen
import dev.daryl.folio.ui.screens.PickDestinationScreen
import dev.daryl.folio.ui.screens.SearchScreen
import dev.daryl.folio.ui.screens.SettingsScreen
import dev.daryl.folio.ui.screens.StorageAnalyzerScreen
import dev.daryl.folio.ui.screens.TextViewerScreen
import dev.daryl.folio.ui.screens.TrashScreen
import dev.daryl.folio.ui.screens.VaultScreen
import dev.daryl.folio.ui.screens.WifiTransferScreen
import dev.daryl.folio.ui.theme.FolioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var lastInteractionTick by mutableLongStateOf(0L)
    private var lastInteractionTimeMs = 0L
    private var windowHasFocus by mutableStateOf(true)

    private val legacyPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { checkPermission() }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Media playback works regardless; notification shows if granted */ }
    private var askedNotificationPermission = false

    fun requestNotificationPermissionIfNeeded() {
        if (askedNotificationPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askedNotificationPermission = true
            runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("folio", Context.MODE_PRIVATE)
        val raw = prefs.getString("app_language", null)
        val lang = raw?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM
        super.attachBaseContext(I18n.wrapContext(newBase, lang.tag))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        handleWifiShareIntent(intent)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val isDark = when (vm.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val darkBars = isDark || vm.screen is Screen.PhotoViewer || vm.screen is Screen.PhotoEditor || vm.screen is Screen.Collage

            LaunchedEffect(darkBars) {
                val style = if (darkBars) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val insetsController = remember(window) {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
            LaunchedEffect(vm.navBarAutoHide, lastInteractionTick, windowHasFocus) {
                if (vm.navBarAutoHide == NavBarAutoHide.OFF) {
                    insetsController.show(WindowInsetsCompat.Type.navigationBars())
                } else if (windowHasFocus) {
                    delay(vm.navBarAutoHide.timeoutMs)
                    insetsController.hide(WindowInsetsCompat.Type.navigationBars())
                }
            }

            FolioTheme(
                themeMode = vm.themeMode,
                amoledBlack = vm.amoledBlack,
                accentPalette = vm.accentPalette,
                fontChoice = vm.fontChoice,
                fontScale = vm.fontScale,
                fontColor = vm.fontColor,
            ) {
                if (vm.hasPermission) App(vm) else PermissionScreen(onGrant = ::requestPermission)
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (vm.navBarAutoHide != NavBarAutoHide.OFF) {
            val action = ev?.actionMasked
            val now = android.os.SystemClock.uptimeMillis()
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP || now - lastInteractionTimeMs >= 400L) {
                lastInteractionTimeMs = now
                lastInteractionTick++
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowHasFocus = hasFocus
        if (hasFocus && vm.navBarAutoHide != NavBarAutoHide.OFF) lastInteractionTick++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWifiShareIntent(intent)
    }

    private fun handleWifiShareIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            intent.removeExtra(EXTRA_WIFI_SHARE_PATHS)
            intent.removeExtra(EXTRA_OPEN_AUDIO_PLAYER)
            return
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_AUDIO_PLAYER, false)) {
            intent.removeExtra(EXTRA_OPEN_AUDIO_PLAYER)
            vm.openAudioPlayer(0)
        }
        val paths = intent.getStringArrayListExtra(EXTRA_WIFI_SHARE_PATHS) ?: return
        intent.removeExtra(EXTRA_WIFI_SHARE_PATHS)
        val files = paths.map { java.io.File(it) }.filter { it.exists() }
        if (files.isNotEmpty()) {
            vm.openWifiTransfer(files)
        }
    }

    override fun onResume() {
        super.onResume()
        checkPermission()
        vm.onActivityResumed()
    }

    override fun onStop() {
        super.onStop()
        vm.onActivityStopped()
    }

    private fun checkPermission() {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
        vm.onPermissionChecked(granted)
    }

    private fun requestPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyPermission.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    companion object {
        const val EXTRA_WIFI_SHARE_PATHS = "extra_wifi_share_paths"
        const val EXTRA_OPEN_AUDIO_PLAYER = "extra_open_audio_player"
    }
}

@Composable
private fun App(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val dialogs = rememberFileDialogState()
    val operation by vm.operation.collectAsStateWithLifecycle()
    val builtInAudio by vm.audioPlayerState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var nowPlayingBounds by remember { mutableStateOf<Rect?>(null) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(builtInAudio.isPlaying) {
        if (builtInAudio.isPlaying) {
            (ctx as? MainActivity)?.requestNotificationPermissionIfNeeded()
        }
    }
    LaunchedEffect(Unit) {
        var dismissJob: kotlinx.coroutines.Job? = null
        vm.messages.collect { msg ->
            dismissJob?.cancel()
            snackbar.currentSnackbarData?.dismiss()
            // Enforce a fixed 2.8s lifetime that is NEVER reset when switching folders/screens
            dismissJob = launch {
                delay(2800)
                snackbar.currentSnackbarData?.dismiss()
            }
            launch {
                snackbar.showSnackbar(I18n.tr(ctx, msg))
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Only let ModalNavigationDrawer handle swipe-to-close; opening is triggered strictly from the left edge below
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            FileTreeDrawer(
                volumes = vm.volumes,
                pinnedFolders = vm.pinnedFolders,
                currentDir = if (vm.screen is Screen.Browser) vm.currentDir else null,
                showHidden = vm.showHidden,
                onSelectFolder = { dir, volume ->
                    scope.launch { drawerState.close() }
                    vm.openFolder(dir, volume)
                },
                onUnpinFolder = vm::togglePinFolder,
                onOpenVault = {
                    scope.launch { drawerState.close() }
                    vm.openVault()
                },
                onOpenWifiTransfer = {
                    scope.launch { drawerState.close() }
                    vm.openWifiTransfer()
                },
                onOpenFtpServer = {
                    scope.launch { drawerState.close() }
                    vm.openFtpServer()
                },
                onOpenBluetoothTransfer = {
                    scope.launch { drawerState.close() }
                    vm.openBluetoothTransfer()
                },
                onOpenTrash = {
                    scope.launch { drawerState.close() }
                    vm.openTrash()
                },
                onOpenCleaner = {
                    scope.launch { drawerState.close() }
                    vm.openStorageAnalyzer()
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    vm.openSettings()
                },
            )
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val edgeWidthPx = 36.dp.toPx()
                    val edgeClaimPx = 6.dp.toPx()
                    val drawerTriggerPx = 44.dp.toPx()
                    val swipeThresholdPx = 42.dp.toPx()
                    val topBarSkipPx = 148.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startX = down.position.x
                        val startY = down.position.y
                        // Don't hijack drags that begin on the movable Now Playing bar
                        if (nowPlayingBounds?.contains(down.position) == true) return@awaitEachGesture
                        // Ignore horizontal drags inside the scrollable top pills strip
                        if (startY < topBarSkipPx && startX > edgeWidthPx) return@awaitEachGesture
                        var totalDx = 0f
                        var totalDy = 0f
                        var lastX = startX
                        var lastY = startY
                        var edgeClaimed = false
                        var triggered = false
                        var multiTouch = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size > 1) {
                                multiTouch = true
                            } else if (pressed.size == 1 && !multiTouch) {
                                val p = pressed[0].position
                                totalDx += p.x - lastX
                                totalDy += p.y - lastY
                                lastX = p.x
                                lastY = p.y
                                val curScreen = vm.screen
                                val canDrawer = curScreen is Screen.Gallery || curScreen is Screen.Browser || curScreen is Screen.Media
                                // Claim left-edge right-swipes BEFORE HorizontalPager reaches touchSlop
                                if (startX <= edgeWidthPx && canDrawer && vm.selection.isEmpty() && !drawerState.isOpen) {
                                    if (!edgeClaimed && totalDx > edgeClaimPx && totalDx > abs(totalDy) * 1.15f) {
                                        edgeClaimed = true
                                    }
                                    if (edgeClaimed) {
                                        pressed[0].consume()
                                        if (!triggered && totalDx > drawerTriggerPx) {
                                            triggered = true
                                            scope.launch { drawerState.open() }
                                        }
                                    }
                                } else if (!triggered && vm.selection.isEmpty() && !drawerState.isOpen) {
                                    val isHorizontal = abs(totalDx) > swipeThresholdPx && abs(totalDx) > abs(totalDy) * 1.15f
                                    if (isHorizontal && startX > edgeWidthPx) {
                                        if (curScreen is Screen.Gallery && totalDx < 0f) {
                                            if (vm.swipePill(1)) {
                                                triggered = true
                                                pressed[0].consume()
                                            }
                                        } else if (curScreen is Screen.Media && !curScreen.recent && curScreen.filter == dev.daryl.folio.data.MediaFilter.FAVORITES && totalDx > 0f) {
                                            if (vm.swipePill(-1)) {
                                                triggered = true
                                                pressed[0].consume()
                                            }
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            AnimatedContent(
                targetState = vm.screen,
                transitionSpec = {
                    val fromPill = vm.pillIndexFor(initialState)
                    val toPill = vm.pillIndexFor(targetState)
                    when {
                        // Gallery <-> Favourites: clean side-by-side slide with both screens visible
                        fromPill >= 0 && toPill >= 0 && fromPill != toPill -> {
                            val dir = if (toPill > fromPill) 1 else -1
                            slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * it } togetherWith
                                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -dir * it }
                        }
                        targetState is Screen.PhotoViewer ->
                            (scaleIn(tween(220), initialScale = 0.92f) + fadeIn(tween(200))) togetherWith
                                fadeOut(tween(180))
                        initialState is Screen.PhotoViewer && targetState !is Screen.PhotoEditor ->
                            fadeIn(tween(200)) togetherWith
                                (scaleOut(tween(180), targetScale = 0.90f) + fadeOut(tween(180)))
                        else -> {
                            val forward = initialState is Screen.Gallery ||
                                (initialState is Screen.Media && targetState is Screen.Browser)
                            (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260))) togetherWith
                                (slideOutHorizontally(tween(260)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(200)))
                        }
                    }
                },
                contentKey = {
                    when {
                        it is Screen.Media && it.recent -> "Recent"
                        it is Screen.Media -> "Category"
                        else -> it::class
                    }
                },
                label = "screens",
            ) { screen ->
                when (screen) {
                    Screen.Gallery -> HomeScreen(
                        vm = vm,
                        isHome = vm.isAtHome,
                        dialogs = dialogs,
                        snackbar = snackbar,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                    )
                    is Screen.Browser -> BrowserScreen(vm, screen, dialogs, snackbar)
                    is Screen.Media -> MediaScreen(
                        vm = vm,
                        screen = screen,
                        isHome = vm.isAtHome,
                        dialogs = dialogs,
                        snackbar = snackbar,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                    )
                    is Screen.PhotoViewer -> PhotoViewerScreen(vm, screen, snackbar)
                    is Screen.PhotoEditor -> PhotoEditorScreen(vm, screen)
                    is Screen.Collage -> CollageScreen(vm, screen)
                    Screen.Vault -> VaultScreen(vm, snackbar)
                    Screen.GlobalSearch -> SearchScreen(vm, dialogs, snackbar)
                    Screen.Trash -> TrashScreen(vm, snackbar)
                    Screen.StorageAnalyzer -> StorageAnalyzerScreen(vm, dialogs, snackbar)
                    Screen.Settings -> SettingsScreen(vm, snackbar)
                    Screen.ManageFolders -> ManageFoldersScreen(vm, snackbar)
                    is Screen.ArchiveBrowser -> ArchiveBrowserScreen(vm, screen, snackbar)
                    is Screen.TextViewer -> TextViewerScreen(vm, screen, snackbar)
                    is Screen.PdfViewer -> PdfViewerScreen(vm, screen, snackbar)
                    is Screen.DocumentViewer -> DocumentViewerScreen(vm, screen, snackbar)
                    is Screen.WifiTransfer -> WifiTransferScreen(vm, screen)
                    is Screen.FtpServer -> FtpServerScreen(vm, screen)
                    is Screen.BluetoothTransfer -> BluetoothTransferScreen(vm, screen)
                    is Screen.AudioPlayer -> AudioPlayerScreen(vm, screen, snackbar)
                    is Screen.PickDestination -> PickDestinationScreen(vm, screen, snackbar)
                }
            }

            val showBuiltInBar = vm.useBuiltInAudioPlayer && builtInAudio.hasQueue
            val playingState = vm.nowPlaying
            val showNowPlaying = (showBuiltInBar || playingState != null) &&
                vm.selection.isEmpty() &&
                (vm.screen is Screen.Gallery || vm.screen is Screen.Media || vm.screen is Screen.Browser || vm.screen is Screen.GlobalSearch)
            LaunchedEffect(showNowPlaying) {
                if (!showNowPlaying) nowPlayingBounds = null
            }
            val dragRange = remember { IntArray(2) }
            val onDragBarBy: (Float, Float) -> Unit = { dx, dy ->
                val rX = dragRange[0]
                val rY = dragRange[1]
                val nextX = if (rX > 0) {
                    (vm.nowPlayingXFraction * rX + dx) / rX.toFloat()
                } else vm.nowPlayingXFraction
                val nextY = if (rY > 0) {
                    (vm.nowPlayingYFraction * rY + dy) / rY.toFloat()
                } else vm.nowPlayingYFraction
                vm.updateNowPlayingPosition(nextX, nextY)
            }
            Layout(
                content = {
                    AnimatedVisibility(
                        visible = showNowPlaying,
                        enter = fadeIn() + scaleIn(initialScale = 0.94f),
                        exit = fadeOut() + scaleOut(targetScale = 0.94f),
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .onGloballyPositioned { coords ->
                                nowPlayingBounds = if (showNowPlaying) coords.boundsInRoot() else null
                            },
                    ) {
                        if (showBuiltInBar) {
                            BuiltInNowPlayingBar(
                                state = builtInAudio,
                                onMaximise = { vm.openAudioPlayer(0) },
                                onOpenQueue = { vm.openAudioPlayer(1) },
                                onPlayPause = vm.audioEngine::togglePlayPause,
                                onPrevious = vm.audioEngine::skipPrevious,
                                onNext = vm.audioEngine::skipNext,
                                onSeekTo = vm.audioEngine::seekTo,
                                onDismiss = vm.audioEngine::clearQueue,
                                onDragBy = onDragBarBy,
                                onDragEnd = vm::saveNowPlayingPosition,
                            )
                        } else {
                            playingState?.let { state ->
                                NowPlayingBar(
                                    state = state,
                                    onOpenPlayer = { vm.openMediaPlayer(ctx) },
                                    onPlayPause = { vm.toggleMediaPlayPause(ctx) },
                                    onPrevious = { vm.mediaSkipPrevious(ctx) },
                                    onNext = { vm.mediaSkipNext(ctx) },
                                    onPlayTrackIndex = { idx -> vm.playFromPlaylistIndex(ctx, idx) },
                                    onRemoveTrack = vm::removeFromPlaylist,
                                    onDismiss = vm::dismissNowPlaying,
                                    onDragBy = onDragBarBy,
                                    onDragEnd = vm::saveNowPlayingPosition,
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) { measurables, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val placeables = measurables.map { it.measure(loose) }
                val maxW = constraints.maxWidth
                val maxH = constraints.maxHeight
                layout(maxW, maxH) {
                    placeables.forEach { p ->
                        val rX = (maxW - p.width).coerceAtLeast(0)
                        val rY = (maxH - p.height).coerceAtLeast(0)
                        dragRange[0] = rX
                        dragRange[1] = rY
                        val x = (vm.nowPlayingXFraction * rX).roundToInt().coerceIn(0, rX)
                        val y = (vm.nowPlayingYFraction * rY).roundToInt().coerceIn(0, rY)
                        p.placeRelative(x, y)
                    }
                }
            }
        }
    }

    FileDialogs(dialogs, vm, showInFolder = vm.screen !is Screen.Browser)
    operation?.let { ProgressDialog(it) { vm.cancelOperation() } }
}
