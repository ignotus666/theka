package dev.daryl.folio.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.daryl.folio.audio.AudioPlayerState
import dev.daryl.folio.audio.AudioQueueTrack
import dev.daryl.folio.audio.PlaylistStore
import dev.daryl.folio.audio.SavedPlaylist
import dev.daryl.folio.audio.ThekaAudioEngine
import dev.daryl.folio.data.AccentPalette
import dev.daryl.folio.data.AppLanguage
import dev.daryl.folio.data.Archives
import dev.daryl.folio.data.AudioLibrary
import dev.daryl.folio.data.CategoryFolder
import dev.daryl.folio.data.DeleteBehavior
import dev.daryl.folio.data.DocumentParser
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileOperations
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.FontChoice
import dev.daryl.folio.data.FontColorChoice
import dev.daryl.folio.data.FontScaleOption
import dev.daryl.folio.data.HomeSortBy
import dev.daryl.folio.data.HomeSortOrder
import dev.daryl.folio.data.HomeTab
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.LocalThumbnailFetcher
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.MediaFolder
import dev.daryl.folio.data.MediaQueries
import dev.daryl.folio.data.NaturalOrder
import dev.daryl.folio.data.NavBarAutoHide
import dev.daryl.folio.data.PasswordRequiredException
import dev.daryl.folio.data.PhotoEditState
import dev.daryl.folio.data.PhotoEditorEngine
import dev.daryl.folio.data.Settings
import dev.daryl.folio.data.SortBy
import dev.daryl.folio.data.SortOrder
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.data.ThemeMode
import dev.daryl.folio.data.TrashEntry
import dev.daryl.folio.data.TrashManager
import dev.daryl.folio.data.VaultAuthType
import dev.daryl.folio.data.VaultEntry
import dev.daryl.folio.data.VaultManager
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.data.WrongPasswordException
import dev.daryl.folio.data.sortedWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Screen {
    data object Gallery : Screen
    data class Browser(val root: File, val rootName: String, val dir: File, val galleryMode: Boolean = false) : Screen
    data class Media(val filter: MediaFilter, val recent: Boolean) : Screen
    data class PhotoViewer(val photos: List<FileItem>, val initialIndex: Int) : Screen
    data class PhotoEditor(val item: FileItem, val viewerIndex: Int) : Screen
    data class Collage(val items: List<FileItem>) : Screen
    data object Vault : Screen
    data object GlobalSearch : Screen
    data object Trash : Screen
    data object StorageAnalyzer : Screen
    data object Settings : Screen
    data object ManageFolders : Screen
    data class ArchiveBrowser(val archive: File) : Screen
    data class TextViewer(val item: FileItem, val startEditing: Boolean = false) : Screen
    data class PdfViewer(val item: FileItem) : Screen
    data class DocumentViewer(val item: FileItem, val startEditing: Boolean = false) : Screen
    data class WifiTransfer(
        val files: List<File>,
        val uploadDir: File,
        val sessionId: Long = System.nanoTime(),
    ) : Screen
    data class FtpServer(val rootDir: File) : Screen
    data class BluetoothTransfer(
        val files: List<File>,
        val receiveDir: File,
        val sessionId: Long = System.nanoTime(),
    ) : Screen
    data class AudioPlayer(val initialTab: Int = 0) : Screen
    data class PickDestination(val files: List<File>, val move: Boolean) : Screen
}

data class OperationState(val title: String, val detail: String = "", val progress: Float? = null)
data class PasswordPrompt(val archive: File, val toFolder: Boolean, val wrongPassword: Boolean)
data class QueuedTrack(
    val file: File,
    val title: String,
    val album: String = "",
    val artist: String? = null,
    val durationMs: Long = 0L,
    val coverThumb: LocalThumb? = null,
)
data class NowPlayingState(
    val title: String,
    val trackCount: Int,
    val currentTrackTitle: String? = null,
    val currentArtist: String? = null,
    val currentAlbum: String? = null,
    val currentTrackIndex: Int = 0,
    val tracks: List<QueuedTrack> = emptyList(),
    val launchedBatchStart: Int = 0,
    val launchedBatchEnd: Int = 0,
    val hasLaunchedPlayer: Boolean = false,
    val liveMetadataReceived: Boolean = false,
    val coverThumb: LocalThumb? = null,
    val playerPackage: String? = null,
    val isPlaying: Boolean = true,
    val trackDurationMs: Long = 0L,
    val trackPositionMs: Long = 0L,
    val positionAnchorElapsedMs: Long = 0L,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = Settings(app)
    private val vault = VaultManager(app)
    private val trash = TrashManager(app)
    val audioEngine = ThekaAudioEngine.get(app)
    val audioPlayerState = audioEngine.state
    private val context get() = getApplication<Application>()

    // ---- global ---------------------------------------------------------------------------
    var hasPermission by mutableStateOf(false)
        private set
    var homeTab by mutableStateOf(settings.homeTab)
        private set
    val stack = mutableStateListOf<Screen>(rootScreenFor(settings.homeTab))
    val screen: Screen get() = stack.last()
    val isAtHome: Boolean get() = stack.size == 1

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _operation = MutableStateFlow<OperationState?>(null)
    val operation = _operation.asStateFlow()
    private var operationJob: Job? = null

    var passwordPrompt by mutableStateOf<PasswordPrompt?>(null)
        private set

    var showHidden by mutableStateOf(settings.showHidden)
        private set
    var viewMode by mutableStateOf(settings.viewMode)
        private set
    var gridColumns by mutableStateOf(settings.gridColumns)
        private set
    var folderColumnsOverrides by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var recentSectionColumns by mutableStateOf(
        mapOf(
            "Today" to settings.recentSectionColumns("Today"),
            "Yesterday" to settings.recentSectionColumns("Yesterday"),
            "This week" to settings.recentSectionColumns("This week"),
            "Earlier" to settings.recentSectionColumns("Earlier"),
        )
    )
        private set
    var galleryColumns by mutableStateOf(settings.galleryColumns)
        private set
    var themeMode by mutableStateOf(settings.themeMode)
        private set
    var amoledBlack by mutableStateOf(settings.amoledBlack)
        private set
    var accentPalette by mutableStateOf(settings.accentPalette)
        private set
    var fontChoice by mutableStateOf(settings.fontChoice)
        private set
    var fontScale by mutableStateOf(settings.fontScale)
        private set
    var fontColor by mutableStateOf(settings.fontColor)
        private set
    var deleteBehavior by mutableStateOf(settings.deleteBehavior)
        private set
    var navBarAutoHide by mutableStateOf(settings.navBarAutoHide)
        private set
    var appLanguage by mutableStateOf(settings.appLanguage)
        private set
    var galleryViewMode by mutableStateOf(settings.galleryViewMode)
        private set
    var recentViewMode by mutableStateOf(settings.recentViewMode)
        private set
    private var folderSortOverrides by mutableStateOf<Map<String, SortOrder>>(emptyMap())
    val sortOrder: SortOrder
        get() {
            val browser = screen as? Screen.Browser
            val dir = browser?.dir ?: currentDir
            val galleryMode = browser?.galleryMode == true
            return if (dir == null) defaultSortOrder(galleryMode) else sortOrderFor(dir, galleryMode)
        }
    var homeSortOrder by mutableStateOf(settings.homeSortOrder)
        private set
    var galleryMediaOnly by mutableStateOf(settings.galleryMediaOnly)
        private set
    var showAudioFolders by mutableStateOf(settings.showAudioFolders)
        private set
    var useBuiltInAudioPlayer by mutableStateOf(settings.useBuiltInAudioPlayer)
        private set
    var savedPlaylists by mutableStateOf<List<SavedPlaylist>>(emptyList())
        private set
    var hasSavedAudioSession by mutableStateOf(audioEngine.hasSavedSession())
        private set
    var pinnedFolders by mutableStateOf(settings.pinnedFolders)
        private set
    var hiddenGalleryFolders by mutableStateOf(settings.hiddenGalleryFolders)
        private set
    var includedGalleryFolders by mutableStateOf(settings.includedGalleryFolders)
        private set
    var favorites by mutableStateOf(settings.favorites)
        private set
    var recentDestinations by mutableStateOf(settings.recentDestinations)
        private set
    var trashEntries by mutableStateOf<List<TrashEntry>>(emptyList())
        private set

    // ---- photo editor (survives orientation / configuration changes) ---------------------
    var editorEditState by mutableStateOf(PhotoEditState())
        private set
    var editorTabName by mutableStateOf("CROP")
        private set
    var editorUndoStack by mutableStateOf<List<PhotoEditState>>(emptyList())
        private set
    var editorRedoStack by mutableStateOf<List<PhotoEditState>>(emptyList())
        private set

    // ---- home -----------------------------------------------------------------------------
    var volumes by mutableStateOf<List<StorageVolumeInfo>>(emptyList())
        private set
    private var rawMediaFolders by mutableStateOf<List<MediaFolder>>(emptyList())
    var homeLoading by mutableStateOf(false)
        private set

    val mediaFolders: List<MediaFolder> by derivedStateOf {
        val cmp: Comparator<MediaFolder> = when (homeSortOrder.by) {
            HomeSortBy.DATE -> compareBy<MediaFolder> { it.lastModified }.thenBy(NaturalOrder) { it.name }
            HomeSortBy.NAME -> compareBy(NaturalOrder) { it.name }
            HomeSortBy.COUNT -> compareBy<MediaFolder> { it.count }.thenBy(NaturalOrder) { it.name }
        }
        rawMediaFolders.sortedWith(if (homeSortOrder.ascending) cmp else cmp.reversed())
    }

    // ---- browser --------------------------------------------------------------------------
    var currentDir by mutableStateOf<File?>(null)
        private set
    private var rawItems by mutableStateOf<List<FileItem>>(emptyList())
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var query by mutableStateOf("")
    var searchActive by mutableStateOf(false)
    var selection by mutableStateOf<Set<File>>(emptySet())
        private set
    private val scrollPositions = mutableMapOf<String, Int>()
    private var loadJob: Job? = null

    val items: List<FileItem> by derivedStateOf {
        val q = query.trim()
        val inGalleryMode = (screen as? Screen.Browser)?.galleryMode == true
        val byType = if (inGalleryMode && galleryMediaOnly) {
            rawItems.filter {
                it.isDirectory || it.category == FileCategory.IMAGE || it.category == FileCategory.VIDEO
            }
        } else rawItems
        val filtered = if (q.isEmpty()) byType else byType.filter { it.name.contains(q, ignoreCase = true) }
        filtered.sortedWith(sortOrder)
    }

    // ---- media / recent -------------------------------------------------------------------
    var mediaItems by mutableStateOf<List<FileItem>>(emptyList())
        private set
    var mediaCache by mutableStateOf<Map<String, List<FileItem>>>(emptyMap())
        private set
    var mediaLoading by mutableStateOf(false)
        private set
    var audioLibrary by mutableStateOf<AudioLibrary?>(null)
        private set
    var audioLibraryLoading by mutableStateOf(false)
        private set
    var nowPlaying by mutableStateOf<NowPlayingState?>(null)
        private set
    private var hasBuiltInAudioQueue by mutableStateOf(false)
    val hasActiveAudioBar: Boolean
        get() = (useBuiltInAudioPlayer && hasBuiltInAudioQueue) || nowPlaying != null
    var nowPlayingXFraction by mutableStateOf(settings.nowPlayingXFraction)
        private set
    var nowPlayingYFraction by mutableStateOf(settings.nowPlayingYFraction)
        private set

    fun updateNowPlayingPosition(xFraction: Float, yFraction: Float) {
        nowPlayingXFraction = xFraction.coerceIn(0f, 1f)
        nowPlayingYFraction = yFraction.coerceIn(0f, 1f)
    }

    fun saveNowPlayingPosition() {
        settings.nowPlayingXFraction = nowPlayingXFraction
        settings.nowPlayingYFraction = nowPlayingYFraction
    }

    private val audioManager = app.getSystemService(Application.AUDIO_SERVICE) as? AudioManager
    private var playbackLaunchMs = 0L
    private var playbackSyncJob: Job? = null
    private var trackAdvanceJob: Job? = null
    private var activityInForeground = true
    private var pendingContinuationIndex: Int? = null

    private fun computedTrackPositionMs(state: NowPlayingState, nowUptimeMs: Long = SystemClock.uptimeMillis()): Long {
        val raw = if (state.isPlaying && state.positionAnchorElapsedMs > 0L) {
            state.trackPositionMs + (nowUptimeMs - state.positionAnchorElapsedMs).coerceAtLeast(0L)
        } else {
            state.trackPositionMs
        }
        return if (state.trackDurationMs > 0L) raw.coerceIn(0L, state.trackDurationMs) else raw.coerceAtLeast(0L)
    }

    private fun readLongExtraCompat(intent: Intent, key: String): Long? {
        if (!intent.hasExtra(key)) return null
        val asLong = intent.getLongExtra(key, Long.MIN_VALUE)
        if (asLong != Long.MIN_VALUE) return asLong
        val asInt = intent.getIntExtra(key, Int.MIN_VALUE)
        if (asInt != Int.MIN_VALUE) return asInt.toLong()
        return null
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            schedulePlaybackSync(delayMs = 300L)
        }
    }
    private val mediaMetadataReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val cur = nowPlaying ?: return
            if (!cur.hasLaunchedPlayer) return
            val now = SystemClock.uptimeMillis()

            if (action == "com.android.music.playbackcomplete") {
                trackAdvanceJob?.cancel()
                if (cur.launchedBatchEnd < cur.tracks.size) {
                    launchQueuedBatchFrom(context, cur.launchedBatchEnd)
                } else {
                    nowPlaying = cur.copy(
                        isPlaying = false,
                        trackPositionMs = if (cur.trackDurationMs > 0L) cur.trackDurationMs else computedTrackPositionMs(cur, now),
                        positionAnchorElapsedMs = now,
                    )
                }
                return
            }

            val rawTrack = intent.getStringExtra("track")?.trim()?.takeIf { it.isNotEmpty() }
            val validTrack = rawTrack?.takeUnless {
                it.endsWith(".m3u8", ignoreCase = true) || it.endsWith(".m3u", ignoreCase = true)
            }
            val rawArtist = intent.getStringExtra("artist")?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            }
            val rawAlbum = intent.getStringExtra("album")?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            }
            val rawPkg = intent.getStringExtra("package")?.trim()?.takeIf { it.isNotEmpty() }
            val broadcastDur = (readLongExtraCompat(intent, "duration") ?: readLongExtraCompat(intent, "length"))
                ?.takeIf { it > 0L }
            val broadcastPos = readLongExtraCompat(intent, "position")?.takeIf { it >= 0L }
            val hasPlaying = intent.hasExtra("playing")
            val playing = if (hasPlaying) intent.getBooleanExtra("playing", cur.isPlaying) else cur.isPlaying

            fun matchTrackIndex(range: IntRange, queryLower: String): Int? {
                for (i in range) {
                    val t = cur.tracks.getOrNull(i) ?: continue
                    if (t.title.lowercase(java.util.Locale.ROOT) == queryLower ||
                        t.file.nameWithoutExtension.lowercase(java.util.Locale.ROOT) == queryLower ||
                        t.file.name.lowercase(java.util.Locale.ROOT) == queryLower ||
                        t.file.nameWithoutExtension.lowercase(java.util.Locale.ROOT).contains(queryLower)
                    ) {
                        return i
                    }
                }
                return null
            }

            val matchedIdx = if (validTrack != null && cur.tracks.isNotEmpty()) {
                val lower = validTrack.lowercase(java.util.Locale.ROOT)
                val batchRange = cur.launchedBatchStart.coerceIn(0, cur.tracks.lastIndex)..
                    (cur.launchedBatchEnd - 1).coerceIn(0, cur.tracks.lastIndex)
                matchTrackIndex(batchRange, lower) ?: matchTrackIndex(cur.tracks.indices, lower)
            } else null

            val resolvedIdx = matchedIdx ?: cur.currentTrackIndex
            val trackChanged = (matchedIdx != null && matchedIdx != cur.currentTrackIndex) ||
                (validTrack != null && !validTrack.equals(cur.currentTrackTitle, ignoreCase = true))
            val matchedTrack = cur.tracks.getOrNull(resolvedIdx)
            val resolvedDur = broadcastDur
                ?: matchedTrack?.durationMs?.takeIf { it > 0L }
                ?: if (trackChanged) 0L else cur.trackDurationMs
            val resolvedPos = when {
                broadcastPos != null -> broadcastPos
                trackChanged -> 0L
                else -> computedTrackPositionMs(cur, now)
            }

            val gotLiveTrack = validTrack != null
            if (gotLiveTrack) trackAdvanceJob?.cancel()
            nowPlaying = cur.copy(
                currentTrackTitle = validTrack ?: matchedTrack?.title ?: cur.currentTrackTitle,
                currentArtist = rawArtist ?: matchedTrack?.artist ?: cur.currentArtist,
                currentAlbum = matchedTrack?.album?.takeIf { it.isNotEmpty() } ?: rawAlbum ?: cur.currentAlbum,
                currentTrackIndex = resolvedIdx,
                coverThumb = matchedTrack?.coverThumb ?: cur.coverThumb,
                liveMetadataReceived = cur.liveMetadataReceived || gotLiveTrack,
                playerPackage = rawPkg ?: cur.playerPackage,
                isPlaying = playing,
                trackDurationMs = resolvedDur,
                trackPositionMs = if (resolvedDur > 0L) resolvedPos.coerceIn(0L, resolvedDur) else resolvedPos.coerceAtLeast(0L),
                positionAnchorElapsedMs = now,
            )
            if (playing && !cur.liveMetadataReceived && !gotLiveTrack) {
                scheduleFallbackAdvance()
            }
        }
    }

    init {
        viewModelScope.launch {
            audioEngine.state.collect { st ->
                hasBuiltInAudioQueue = st.hasQueue
            }
        }
        runCatching {
            audioManager?.registerAudioPlaybackCallback(playbackCallback, Handler(Looper.getMainLooper()))
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction("com.android.music.metachanged")
                addAction("com.android.music.playstatechanged")
                addAction("com.android.music.playbackcomplete")
            }
            ContextCompat.registerReceiver(app, mediaMetadataReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
    }

    override fun onCleared() {
        trackAdvanceJob?.cancel()
        runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        runCatching { getApplication<Application>().unregisterReceiver(mediaMetadataReceiver) }
        super.onCleared()
    }

    private fun schedulePlaybackSync(delayMs: Long = 300L) {
        if (nowPlaying == null) return
        playbackSyncJob?.cancel()
        playbackSyncJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            val cur = nowPlaying ?: return@launch
            if (!cur.hasLaunchedPlayer) return@launch
            val active = audioManager?.isMusicActive == true
            val now = SystemClock.uptimeMillis()
            val withinGrace = now - playbackLaunchMs < 1_800L
            if (!active && withinGrace) return@launch
            if (cur.isPlaying != active) {
                val pos = computedTrackPositionMs(cur, now)
                // If playback stopped right at the end of the launched batch and more tracks are queued, continue automatically
                val nearBatchEnd = !active &&
                    cur.launchedBatchEnd < cur.tracks.size &&
                    cur.currentTrackIndex >= cur.launchedBatchEnd - 1 &&
                    cur.trackDurationMs > 0L &&
                    (cur.trackDurationMs - pos) <= 4_000L
                if (nearBatchEnd) {
                    launchQueuedBatchFrom(context, cur.launchedBatchEnd)
                    return@launch
                }
                nowPlaying = cur.copy(
                    isPlaying = active,
                    trackPositionMs = pos,
                    positionAnchorElapsedMs = now,
                )
                if (!active) trackAdvanceJob?.cancel() else scheduleFallbackAdvance()
            }
        }
    }

    private fun scheduleFallbackAdvance() {
        trackAdvanceJob?.cancel()
        val cur = nowPlaying ?: return
        if (!cur.hasLaunchedPlayer || cur.liveMetadataReceived || !cur.isPlaying) return
        val track = cur.tracks.getOrNull(cur.currentTrackIndex) ?: return
        val dur = cur.trackDurationMs.takeIf { it > 0L } ?: track.durationMs
        if (dur <= 1_000L) return
        val now = SystemClock.uptimeMillis()
        val elapsed = computedTrackPositionMs(cur, now)
        val remaining = (dur - elapsed).coerceAtLeast(1_000L)
        val hasMoreInBatch = cur.currentTrackIndex + 1 < cur.launchedBatchEnd
        val hasQueuedBatch = cur.launchedBatchEnd < cur.tracks.size
        if (!hasMoreInBatch && !hasQueuedBatch) return

        trackAdvanceJob = viewModelScope.launch {
            delay(remaining)
            val latest = nowPlaying ?: return@launch
            if (!latest.hasLaunchedPlayer || latest.liveMetadataReceived || !latest.isPlaying) return@launch
            val nextIdx = latest.currentTrackIndex + 1
            if (nextIdx < latest.launchedBatchEnd) {
                val nextTrack = latest.tracks[nextIdx]
                val ts = SystemClock.uptimeMillis()
                nowPlaying = latest.copy(
                    currentTrackIndex = nextIdx,
                    currentTrackTitle = nextTrack.title,
                    currentArtist = nextTrack.artist ?: latest.currentArtist,
                    currentAlbum = nextTrack.album.ifEmpty { latest.currentAlbum },
                    coverThumb = nextTrack.coverThumb ?: latest.coverThumb,
                    trackDurationMs = nextTrack.durationMs,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = ts,
                )
                scheduleFallbackAdvance()
            } else if (latest.launchedBatchEnd < latest.tracks.size) {
                launchQueuedBatchFrom(context, latest.launchedBatchEnd)
            }
        }
    }

    // ---- safe vault -----------------------------------------------------------------------
    var vaultConfigured by mutableStateOf(vault.isConfigured)
        private set
    var vaultAuthType by mutableStateOf(vault.authType)
        private set
    var vaultBiometricEnabled by mutableStateOf(vault.biometricEnabled)
        private set
    var vaultUnlocked by mutableStateOf(false)
        private set
    var vaultEntries by mutableStateOf<List<VaultEntry>>(emptyList())
        private set
    private var pendingVaultFiles: List<File>? = null
    private var externalVaultOpen = false

    fun vaultLockoutRemainingMs(): Long = vault.lockoutRemainingMs

    // =======================================================================================

    fun onPermissionChecked(granted: Boolean) {
        val changed = granted != hasPermission
        hasPermission = granted
        if (granted) {
            refreshHome()
            if (changed && screen is Screen.Media) {
                val s = screen as Screen.Media
                loadMedia(s.filter, s.recent)
            } else if (!changed) {
                reloadCurrent()
            }
        }
    }

    fun refreshHome() {
        viewModelScope.launch {
            homeLoading = true
            volumes = withContext(Dispatchers.IO) { StorageVolumes.list(context) }
            rawMediaFolders = withContext(Dispatchers.IO) {
                runCatching {
                    MediaQueries.queryMediaFolders(
                        context,
                        showHidden = showHidden,
                        includeAudioFolders = showAudioFolders,
                        hiddenFolders = hiddenGalleryFolders,
                        includedFolders = includedGalleryFolders,
                    )
                }.getOrDefault(emptyList())
            }
            homeLoading = false
        }
    }

    // ---- navigation -----------------------------------------------------------------------

    /** Opens [dir] in the browser, rooted at the volume containing it, pushing onto the history stack. */
    fun openFolder(dir: File, volume: StorageVolumeInfo? = null, galleryMode: Boolean = false) {
        val vol = volume ?: StorageVolumes.volumeFor(dir, volumes)
        val root = vol?.root ?: Environment.getExternalStorageDirectory()
        val browser = Screen.Browser(root, vol?.name ?: "Storage", dir, galleryMode = galleryMode)
        if (screen != browser) stack += browser
        loadFolderState(dir)
    }

    fun showInFolder(file: File) {
        val parent = file.parentFile ?: return
        openFolder(parent)
        selection = setOf(file)
    }

    fun openGallery() {
        if (screen is Screen.Gallery) return
        stack += Screen.Gallery
        refreshHome()
    }

    fun openGlobalSearch() {
        if (screen is Screen.GlobalSearch) return
        stack += Screen.GlobalSearch
    }

    fun openTrash() {
        if (screen is Screen.Trash) return
        stack += Screen.Trash
        refreshTrash()
    }

    fun openStorageAnalyzer() {
        if (screen is Screen.StorageAnalyzer) return
        stack += Screen.StorageAnalyzer
    }

    fun openSettings() {
        if (screen is Screen.Settings) return
        stack += Screen.Settings
    }

    fun openManageFolders() {
        if (screen is Screen.ManageFolders) return
        if (volumes.isEmpty()) refreshHome()
        stack += Screen.ManageFolders
    }

    fun openWifiTransfer(files: List<File> = emptyList(), uploadDir: File? = null) {
        selection = emptySet()
        val saved = settings.wifiUploadDir?.let { File(it) }?.takeIf { it.isDirectory && it.canWrite() }
        val dest = saved
            ?: uploadDir
            ?: currentDir
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val cur = screen
        if (cur is Screen.WifiTransfer && files.isNotEmpty()) {
            val merged = (cur.files + files).distinctBy { it.absolutePath }
            stack[stack.lastIndex] = cur.copy(files = merged, uploadDir = dest)
        } else {
            // Drop any stale Wi-Fi Transfer screen so starting again always begins with a clean queue
            stack.removeAll { it is Screen.WifiTransfer }
            stack += Screen.WifiTransfer(files, dest)
        }
    }

    fun syncWifiSharedFiles(files: List<File>) {
        val cur = screen as? Screen.WifiTransfer ?: return
        stack[stack.lastIndex] = cur.copy(files = files)
    }

    fun stopWifiTransfer() {
        val hadWifi = stack.any { it is Screen.WifiTransfer }
        if (!hadWifi) {
            back()
            return
        }
        stack.removeAll { it is Screen.WifiTransfer }
        if (stack.isEmpty()) {
            stack += rootScreenFor(homeTab)
        }
        selection = emptySet()
        searchActive = false
        query = ""
        reloadCurrent()
    }

    fun setWifiUploadDir(dir: File) {
        settings.wifiUploadDir = dir.absolutePath
    }

    fun openFtpServer() {
        selection = emptySet()
        val saved = settings.ftpRootDir?.let { File(it) }?.takeIf { it.isDirectory && it.canRead() }
        val root = saved ?: Environment.getExternalStorageDirectory()
        if (screen !is Screen.FtpServer) {
            stack += Screen.FtpServer(root)
        }
    }

    fun setFtpRootDir(dir: File) {
        settings.ftpRootDir = dir.absolutePath
    }

    fun openBluetoothTransfer(files: List<File> = emptyList(), receiveDir: File? = null) {
        selection = emptySet()
        val saved = settings.bluetoothReceiveDir?.let { File(it) }?.takeIf { it.isDirectory && it.canWrite() }
        val defaultBt = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Bluetooth")
        val dest = saved
            ?: receiveDir
            ?: (if (defaultBt.isDirectory && defaultBt.canWrite()) defaultBt else null)
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val cur = screen
        if (cur is Screen.BluetoothTransfer && files.isNotEmpty()) {
            val merged = (cur.files + files).distinctBy { it.absolutePath }
            stack[stack.lastIndex] = cur.copy(files = merged, receiveDir = dest)
        } else {
            stack.removeAll { it is Screen.BluetoothTransfer }
            stack += Screen.BluetoothTransfer(files, dest)
        }
    }

    fun syncBluetoothFiles(files: List<File>) {
        val cur = screen as? Screen.BluetoothTransfer ?: return
        stack[stack.lastIndex] = cur.copy(files = files)
    }

    fun stopBluetoothTransfer() {
        val hadBt = stack.any { it is Screen.BluetoothTransfer }
        if (!hadBt) {
            back()
            return
        }
        stack.removeAll { it is Screen.BluetoothTransfer }
        if (stack.isEmpty()) {
            stack += rootScreenFor(homeTab)
        }
        selection = emptySet()
        searchActive = false
        query = ""
        reloadCurrent()
    }

    fun setBluetoothReceiveDir(dir: File) {
        settings.bluetoothReceiveDir = dir.absolutePath
    }

    fun openAudioPlayer(initialTab: Int = 0) {
        val cur = screen
        if (cur is Screen.AudioPlayer) {
            if (cur.initialTab != initialTab) stack[stack.lastIndex] = Screen.AudioPlayer(initialTab)
            return
        }
        selection = emptySet()
        refreshSavedPlaylists()
        stack += Screen.AudioPlayer(initialTab)
    }

    fun toggleUseBuiltInAudioPlayer() {
        val next = !useBuiltInAudioPlayer
        useBuiltInAudioPlayer = next
        settings.useBuiltInAudioPlayer = next
        if (!next) {
            audioEngine.clearQueue()
        } else {
            dismissNowPlaying()
        }
    }

    fun refreshSavedPlaylists() {
        viewModelScope.launch {
            savedPlaylists = withContext(Dispatchers.IO) { PlaylistStore.listPlaylists() }
            hasSavedAudioSession = audioEngine.hasSavedSession()
        }
    }

    fun saveCurrentPlaylist(name: String) {
        val tracks = if (useBuiltInAudioPlayer) {
            audioEngine.state.value.tracks.map { it.file }
        } else {
            nowPlaying?.tracks?.map { it.file }.orEmpty()
        }
        if (tracks.isEmpty()) {
            message("Playlist is empty")
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { PlaylistStore.savePlaylist(name, tracks) }.getOrNull()
            }
            if (saved != null) {
                scan(listOf(saved))
                refreshSavedPlaylists()
                message("Saved playlist \"${saved.nameWithoutExtension}\"")
            } else {
                message("Couldn't save playlist")
            }
        }
    }

    fun loadSavedPlaylist(activityContext: Context, playlist: SavedPlaylist, autoPlay: Boolean = true) {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) { PlaylistStore.parsePlaylistFiles(playlist.file) }
            if (files.isEmpty()) {
                message("No audio tracks found")
                return@launch
            }
            if (autoPlay) {
                playAudioTargets(activityContext, files, titleHint = playlist.name)
            } else {
                addToPlaylist(files, titleHint = playlist.name)
            }
        }
    }

    fun renameSavedPlaylist(playlist: SavedPlaylist, newName: String) {
        viewModelScope.launch {
            val renamed = withContext(Dispatchers.IO) { PlaylistStore.renamePlaylist(playlist.file, newName) }
            if (renamed != null) {
                scan(listOf(playlist.file, renamed))
                refreshSavedPlaylists()
                message("Renamed playlist to \"${renamed.nameWithoutExtension}\"")
            } else {
                message("Couldn't rename playlist")
            }
        }
    }

    fun deleteSavedPlaylist(playlist: SavedPlaylist) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { PlaylistStore.deletePlaylist(playlist.file) }
            if (ok) {
                scan(listOf(playlist.file))
                refreshSavedPlaylists()
                message("Deleted playlist \"${playlist.name}\"")
            }
        }
    }

    fun resumeSavedAudioSession() {
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) { audioEngine.savedSessionSnapshot() }
            if (snap == null) {
                hasSavedAudioSession = false
                return@launch
            }
            val (files, idx, posMs) = snap
            val queued = collectAudioTracks(files)
            if (queued.isEmpty()) return@launch
            val engineTracks = queued.map { qt ->
                AudioQueueTrack(
                    file = qt.file,
                    title = qt.title,
                    album = qt.album,
                    artist = qt.artist,
                    durationMs = qt.durationMs,
                    coverThumb = qt.coverThumb,
                )
            }
            nowPlaying = null
            audioEngine.playTracks(engineTracks, startIndex = idx, startPositionMs = posMs, autoPlay = true)
        }
    }

    fun openArchiveBrowser(archive: File) {
        stack += Screen.ArchiveBrowser(archive)
    }

    fun openTextViewer(item: FileItem) {
        stack += Screen.TextViewer(item)
    }

    fun openPdfViewer(item: FileItem) {
        stack += Screen.PdfViewer(item)
    }

    fun openDocumentViewer(item: FileItem) {
        stack += Screen.DocumentViewer(item)
    }

    fun refreshTrash() {
        viewModelScope.launch {
            trashEntries = withContext(Dispatchers.IO) { trash.listEntries() }
        }
    }

    fun moveToTrash(files: List<File>) {
        selection = emptySet()
        runOperation("Moving to Bin") { progress ->
            val count = trash.moveToTrash(files, progress)
            scan(files)
            refreshTrash()
            if (count == 1) "Moved \"${files[0].name}\" to Bin" else "Moved $count items to Bin"
        }
    }

    fun restoreFromTrash(entries: List<TrashEntry>) {
        runOperation("Restoring from Bin") { progress ->
            val restored = trash.restore(entries, progress)
            scan(restored)
            refreshTrash()
            if (restored.size == 1) "Restored \"${restored[0].name}\"" else "Restored ${restored.size} items"
        }
    }

    fun deleteFromTrashPermanently(entries: List<TrashEntry>) {
        runOperation("Deleting permanently") { _ ->
            trash.deletePermanently(entries)
            refreshTrash()
            if (entries.size == 1) "Permanently deleted \"${entries[0].name}\"" else "Permanently deleted ${entries.size} items"
        }
    }

    fun emptyTrash() {
        runOperation("Emptying Bin") { _ ->
            trash.emptyTrash()
            refreshTrash()
            "Bin emptied"
        }
    }

    fun extractSingleFromArchive(archive: File, entryPath: String) {
        val destDir = archive.parentFile ?: return
        runOperation("Extracting file") { _ ->
            val out = Archives.extractEntry(archive, entryPath, destDir)
            scan(listOf(out))
            "Extracted \"${out.name}\""
        }
    }

    fun saveTextFile(file: File, text: String) {
        runOperation("Saving file") { _ ->
            file.writeText(text, Charsets.UTF_8)
            "Saved \"${file.name}\""
        }
    }

    fun saveEditedDocument(file: File, text: String, overwrite: Boolean) {
        runOperation("Saving document") { _ ->
            val saved = DocumentParser.saveEdited(file, text, overwrite)
            scan(listOf(saved))
            if (overwrite) "Saved \"${saved.name}\"" else "Saved copy \"${saved.name}\""
        }
    }

    fun batchRename(files: List<File>, prefix: String) {
        selection = emptySet()
        runOperation("Batch renaming") { _ ->
            val renamed = FileOperations.batchRename(files, prefix)
            scan(files + renamed)
            "Renamed ${renamed.size} items"
        }
    }

    fun togglePinFolder(path: String) {
        val current = pinnedFolders
        val updated = if (path in current) current - path else current + path
        pinnedFolders = updated
        settings.pinnedFolders = updated
        message(if (path in updated) "Pinned to drawer" else "Unpinned from drawer")
    }

    private fun applyFolderRules(hidden: Set<String>, included: Set<String>) {
        hiddenGalleryFolders = hidden
        includedGalleryFolders = included
        settings.hiddenGalleryFolders = hidden
        settings.includedGalleryFolders = included
        mediaCache = emptyMap()
        audioLibrary = null
        refreshHome()
    }

    fun hideFolderFromGallery(folder: File) {
        viewModelScope.launch {
            val (nextHidden, nextIncluded) = withContext(Dispatchers.IO) {
                val canon = MediaQueries.canonicalDir(folder)
                val key = MediaQueries.dirKey(canon)
                val cleanedIncluded = includedGalleryFolders.filterNot {
                    MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                }.toSet()
                val cleanedHidden = hiddenGalleryFolders.filterNot {
                    MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                }.toSet() + canon.absolutePath
                cleanedHidden to cleanedIncluded
            }
            applyFolderRules(nextHidden, nextIncluded)
            message("Hidden \"${folder.name}\" from Gallery")
        }
    }

    fun setChecklistFolderIncluded(folder: File, include: Boolean) {
        viewModelScope.launch {
            val (nextHidden, nextIncluded) = withContext(Dispatchers.IO) {
                val canon = MediaQueries.canonicalDir(folder)
                val key = MediaQueries.dirKey(canon)
                if (include) {
                    val remainingHidden = hiddenGalleryFolders.filterNot {
                        MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                    }.toSet()
                    val remHiddenKeys = remainingHidden.mapTo(HashSet()) { MediaQueries.dirKey(it) }
                    val curIncludedKeys = includedGalleryFolders.mapTo(HashSet()) { MediaQueries.dirKey(it) }
                    val stillExcluded = MediaQueries.isExcludedByRules(key, remHiddenKeys, curIncludedKeys)
                    val updatedIncluded = if (stillExcluded) {
                        includedGalleryFolders.filterNot { MediaQueries.dirKey(it) == key }.toSet() + canon.absolutePath
                    } else {
                        includedGalleryFolders
                    }
                    remainingHidden to updatedIncluded
                } else {
                    val remainingIncluded = includedGalleryFolders.filterNot {
                        MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                    }.toSet()
                    val cleanedHidden = hiddenGalleryFolders.filterNot {
                        MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                    }.toSet()
                    val cleanedHiddenKeys = cleanedHidden.mapTo(HashSet()) { MediaQueries.dirKey(it) }
                    val remIncludedKeys = remainingIncluded.mapTo(HashSet()) { MediaQueries.dirKey(it) }
                    val alreadyExcluded = MediaQueries.isExcludedByRules(key, cleanedHiddenKeys, remIncludedKeys)
                    val updatedHidden = if (alreadyExcluded) {
                        cleanedHidden
                    } else {
                        cleanedHidden + canon.absolutePath
                    }
                    updatedHidden to remainingIncluded
                }
            }
            applyFolderRules(nextHidden, nextIncluded)
        }
    }

    fun addExcludedFolder(dir: File) {
        viewModelScope.launch {
            val (nextHidden, nextIncluded) = withContext(Dispatchers.IO) {
                val canon = MediaQueries.canonicalDir(dir)
                val key = MediaQueries.dirKey(canon)
                val cleanedIncluded = includedGalleryFolders.filterNot {
                    MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                }.toSet()
                val cleanedHidden = hiddenGalleryFolders.filterNot {
                    MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                }.toSet() + canon.absolutePath
                cleanedHidden to cleanedIncluded
            }
            applyFolderRules(nextHidden, nextIncluded)
            message("Excluded \"${dir.name.ifEmpty { dir.absolutePath }}\"")
        }
    }

    fun addIncludedFolder(dir: File) {
        viewModelScope.launch {
            val (nextHidden, nextIncluded) = withContext(Dispatchers.IO) {
                val canon = MediaQueries.canonicalDir(dir)
                val key = MediaQueries.dirKey(canon)
                val cleanedHidden = hiddenGalleryFolders.filterNot {
                    MediaQueries.matchesRule(MediaQueries.dirKey(it), key)
                }.toSet()
                val cleanedIncluded = includedGalleryFolders.filterNot {
                    MediaQueries.dirKey(it) == key
                }.toSet() + canon.absolutePath
                cleanedHidden to cleanedIncluded
            }
            applyFolderRules(nextHidden, nextIncluded)
            message("Included \"${dir.name.ifEmpty { dir.absolutePath }}\"")
        }
    }

    fun removeExcludedRule(path: String) {
        viewModelScope.launch {
            val nextHidden = withContext(Dispatchers.IO) {
                val key = MediaQueries.dirKey(path)
                hiddenGalleryFolders.filterNot { it == path || MediaQueries.dirKey(it) == key }.toSet()
            }
            applyFolderRules(nextHidden, includedGalleryFolders)
            message("Exclusion removed")
        }
    }

    fun removeIncludedRule(path: String) {
        viewModelScope.launch {
            val nextIncluded = withContext(Dispatchers.IO) {
                val key = MediaQueries.dirKey(path)
                includedGalleryFolders.filterNot { it == path || MediaQueries.dirKey(it) == key }.toSet()
            }
            applyFolderRules(hiddenGalleryFolders, nextIncluded)
            message("Included folder removed")
        }
    }

    fun resetFolderFilters() {
        applyFolderRules(emptySet(), emptySet())
        message("Folder filters reset")
    }

    suspend fun loadAllManageableFolders(): List<CategoryFolder> = withContext(Dispatchers.IO) {
        runCatching {
            MediaQueries.queryAllCategoryFolders(
                context = context,
                showHidden = showHidden,
                includedFolders = includedGalleryFolders,
            )
        }.getOrDefault(emptyList())
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        settings.themeMode = mode
    }

    fun updateAccentPalette(palette: AccentPalette) {
        accentPalette = palette
        settings.accentPalette = palette
    }

    fun updateFontChoice(choice: FontChoice) {
        fontChoice = choice
        settings.fontChoice = choice
    }

    fun updateFontScale(scale: FontScaleOption) {
        fontScale = scale
        settings.fontScale = scale
    }

    fun updateDeleteBehavior(behavior: DeleteBehavior) {
        deleteBehavior = behavior
        settings.deleteBehavior = behavior
    }

    fun clearThumbnailCache() {
        viewModelScope.launch(Dispatchers.IO) {
            LocalThumbnailFetcher.thumbCacheDir(context).listFiles()?.forEach { it.delete() }
        }
        message("Thumbnail cache cleared")
    }

    fun gridColumnsFor(dir: File): Int =
        folderColumnsOverrides[dir.absolutePath] ?: settings.folderGridColumns(dir.absolutePath)

    fun updateFolderGridColumns(dir: File, cols: Int) {
        val clamped = cols.coerceIn(2, 4)
        settings.setFolderGridColumns(dir.absolutePath, clamped)
        folderColumnsOverrides = folderColumnsOverrides + (dir.absolutePath to clamped)
    }

    fun recentColumnsFor(section: String): Int =
        recentSectionColumns[section] ?: settings.recentSectionColumns(section)

    fun updateRecentSectionColumns(section: String, cols: Int) {
        val clamped = cols.coerceIn(2, 4)
        if (recentColumnsFor(section) != clamped) {
            settings.setRecentSectionColumns(section, clamped)
            recentSectionColumns = recentSectionColumns + (section to clamped)
        }
    }

    fun updateGridColumns(cols: Int) {
        val clamped = cols.coerceIn(2, 4)
        if (clamped != gridColumns) {
            gridColumns = clamped
            settings.gridColumns = clamped
        }
    }

    fun updateGalleryColumns(cols: Int) {
        val clamped = cols.coerceIn(2, 4)
        if (clamped != galleryColumns) {
            galleryColumns = clamped
            settings.galleryColumns = clamped
        }
    }

    fun toggleAmoledBlack() {
        amoledBlack = !amoledBlack
        settings.amoledBlack = amoledBlack
    }

    fun updateNavBarAutoHide(option: NavBarAutoHide) {
        navBarAutoHide = option
        settings.navBarAutoHide = option
    }

    fun updateAppLanguage(lang: AppLanguage) {
        appLanguage = lang
        settings.appLanguage = lang
    }

    fun updateFontColor(choice: FontColorChoice) {
        fontColor = choice
        settings.fontColor = choice
    }

    fun decodeVaultThumbnail(entry: VaultEntry) = vault.decodeVaultThumbnail(entry)

    fun exportVaultBackup(password: String) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = FileOperations.uniqueTarget(downloads, "Theka_Vault_Backup.zip")
        runOperation("Exporting AES-256 zip backup") { progress ->
            val count = vault.exportBackup(target, password, progress)
            scan(listOf(target))
            "Exported $count file(s) to Downloads/${target.name}"
        }
    }

    fun importVaultBackupFromDownloads(password: String) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val latest = downloads.listFiles()
            ?.filter {
                it.isFile && (
                    (it.name.startsWith("Theka_Vault_Backup", ignoreCase = true) && it.name.endsWith(".zip", ignoreCase = true)) ||
                    (it.name.startsWith("Cabinet_Vault_Backup", ignoreCase = true) && it.name.endsWith(".zip", ignoreCase = true)) ||
                        it.name.endsWith(".cbvault", ignoreCase = true)
                    )
            }
            ?.maxByOrNull { it.lastModified() }
        if (latest == null) {
            message("No Theka_Vault_Backup.zip found in Downloads")
            return
        }
        runOperation("Importing vault backup") { progress ->
            val count = vault.importBackup(latest, password, progress)
            refreshVaultEntries()
            "Imported $count file(s) from ${latest.name}"
        }
    }

    fun openVault() {
        if (screen is Screen.Vault) return
        vaultConfigured = vault.isConfigured
        vaultAuthType = vault.authType
        vaultBiometricEnabled = vault.biometricEnabled
        vaultUnlocked = false
        stack += Screen.Vault
    }

    fun configureVault(type: VaultAuthType, secret: String, enableBiometric: Boolean) {
        vault.configureAuth(type, secret, enableBiometric)
        vaultConfigured = true
        vaultAuthType = type
        vaultBiometricEnabled = vault.biometricEnabled
        vaultUnlocked = true
        refreshVaultEntries()
        val pending = pendingVaultFiles
        pendingVaultFiles = null
        if (!pending.isNullOrEmpty()) {
            moveToVault(pending)
        }
    }

    fun verifyVaultSecret(secret: String): Boolean {
        val ok = vault.verify(secret)
        if (ok) {
            vaultUnlocked = true
            refreshVaultEntries()
        }
        return ok
    }

    fun unlockVaultWithBiometric() {
        vault.resetLockout()
        vaultUnlocked = true
        refreshVaultEntries()
    }

    fun lockVault(keepSessionForExternal: Boolean = false) {
        vaultUnlocked = false
        vaultEntries = emptyList()
        if (!keepSessionForExternal) {
            externalVaultOpen = false
            viewModelScope.launch(Dispatchers.IO) { vault.clearTempSession() }
        }
    }

    fun onActivityStopped() {
        activityInForeground = false
        if (screen is Screen.Vault) {
            lockVault(keepSessionForExternal = externalVaultOpen)
        }
    }

    fun onActivityResumed() {
        activityInForeground = true
        if (externalVaultOpen) {
            externalVaultOpen = false
            viewModelScope.launch(Dispatchers.IO) { vault.clearTempSession() }
        }
        val pendingIdx = pendingContinuationIndex
        if (pendingIdx != null) {
            pendingContinuationIndex = null
            launchQueuedBatchFrom(context, pendingIdx)
        } else {
            schedulePlaybackSync(delayMs = 200L)
        }
    }

    private fun refreshVaultEntries() {
        viewModelScope.launch {
            vaultEntries = withContext(Dispatchers.IO) { vault.listEntries() }
        }
    }

    fun moveToVault(files: List<File>) {
        if (!vault.isConfigured) {
            pendingVaultFiles = files
            selection = emptySet()
            openVault()
            message("Set up your Safe Vault lock first")
            return
        }
        selection = emptySet()
        runOperation("Moving to Safe Vault") { progress ->
            val count = vault.moveToVault(files, progress)
            scan(files)
            if (vaultUnlocked) refreshVaultEntries()
            if (count == 1) "Moved 1 file to Safe Vault" else "Moved $count files to Safe Vault"
        }
    }

    fun restoreFromVault(entries: List<VaultEntry>) {
        runOperation("Restoring from Safe Vault") { progress ->
            val restored = vault.restore(entries, progress)
            scan(restored)
            refreshVaultEntries()
            if (restored.size == 1) "Restored \"${restored[0].name}\"" else "Restored ${restored.size} files"
        }
    }

    fun deleteFromVault(entries: List<VaultEntry>) {
        runOperation("Deleting from Safe Vault") { _ ->
            vault.delete(entries)
            refreshVaultEntries()
            if (entries.size == 1) "Deleted \"${entries[0].name}\"" else "Deleted ${entries.size} files"
        }
    }

    fun openVaultEntry(entry: VaultEntry) {
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { vault.decryptToSession(entry) } }
            val file = result.getOrNull()
            if (file == null) {
                val reason = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
                message("Couldn't open \"${entry.name}\"" + if (reason != null) " ($reason)" else "")
                return@launch
            }
            val item = FileItem.from(file, countChildren = false).copy(name = entry.name)
            when {
                entry.category == FileCategory.IMAGE -> stack += Screen.PhotoViewer(listOf(item), 0)
                entry.category == FileCategory.PDF -> stack += Screen.PdfViewer(item)
                DocumentParser.isSupported(file) -> stack += Screen.DocumentViewer(item)
                entry.category == FileCategory.TEXT || entry.category == FileCategory.CODE -> stack += Screen.TextViewer(item)
                else -> {
                    externalVaultOpen = true
                    FileIntents.open(context, file)
                }
            }
        }
    }

    fun pillIndexFor(s: Screen): Int = when (s) {
        Screen.Gallery -> 0
        is Screen.Media -> if (s.recent) {
            -1
        } else when (s.filter) {
            MediaFilter.FAVORITES -> 1
            MediaFilter.IMAGES -> 2
            MediaFilter.VIDEOS -> 3
            MediaFilter.AUDIO -> 4
            MediaFilter.DOCUMENTS -> 5
            MediaFilter.ARCHIVES -> 6
            MediaFilter.APKS -> 7
            else -> -1
        }
        else -> -1
    }

    /**
     * Swipes sideways through the pills that belong to the CURRENT mode only:
     * - In Recent mode: rotates through Recent's filter chips (Photos & Videos, Images, All, Videos, Audio, Documents, Archives, APKs).
     * - In Gallery / category mode: rotates through Gallery -> Favourites -> Images -> Videos -> Audio -> Docs -> Archives -> APKs
     *   (never jumping into Recent unexpectedly; Recent is entered only by tapping its pill).
     */
    fun swipePill(delta: Int): Boolean {
        val current = screen
        if (current is Screen.Media && current.recent) {
            val recentFilters = MediaFilter.entries.filter { it != MediaFilter.FAVORITES }
            val curIdx = recentFilters.indexOf(current.filter)
            if (curIdx < 0) return false
            val targetIdx = curIdx + delta
            if (targetIdx !in recentFilters.indices) return false
            setMediaFilter(recentFilters[targetIdx])
            return true
        }

        val cur = pillIndexFor(current)
        if (cur < 0) return false
        val galleryTargets = listOf(
            Screen.Gallery,
            Screen.Media(MediaFilter.FAVORITES, recent = false),
            Screen.Media(MediaFilter.IMAGES, recent = false),
            Screen.Media(MediaFilter.VIDEOS, recent = false),
            Screen.Media(MediaFilter.AUDIO, recent = false),
            Screen.Media(MediaFilter.DOCUMENTS, recent = false),
            Screen.Media(MediaFilter.ARCHIVES, recent = false),
            Screen.Media(MediaFilter.APKS, recent = false),
        )
        val targetIdx = cur + delta
        if (targetIdx !in galleryTargets.indices) return false
        val next = galleryTargets[targetIdx]
        selection = emptySet()
        when (next) {
            Screen.Gallery -> {
                if (stack.firstOrNull() == Screen.Gallery) {
                    while (stack.size > 1) stack.removeAt(stack.lastIndex)
                } else {
                    if (screen is Screen.Media && !isAtHome) stack[stack.lastIndex] = next
                    else stack += next
                }
                refreshHome()
            }
            is Screen.Media -> {
                if (screen is Screen.Media && !isAtHome) {
                    stack[stack.lastIndex] = next
                } else {
                    stack += next
                }
                loadMedia(next.filter, next.recent)
            }
            else -> Unit
        }
        return true
    }

    fun openMedia(filter: MediaFilter, recent: Boolean) {
        val target = Screen.Media(filter, recent)
        if (screen == target) return
        selection = emptySet()
        if (screen is Screen.Media && !isAtHome) {
            stack[stack.lastIndex] = target
        } else {
            stack += target
        }
        loadMedia(filter, recent)
    }

    fun chooseHomeTab(tab: HomeTab) {
        homeTab = tab
        settings.homeTab = tab
        val root = rootScreenFor(tab)
        stack.clear()
        stack += root
        selection = emptySet()
        when (root) {
            Screen.Gallery -> refreshHome()
            is Screen.Media -> loadMedia(root.filter, root.recent)
            else -> Unit
        }
        message(if (tab == HomeTab.RECENT) "Recent files set as home page" else "Gallery set as home page")
    }

    private fun rootScreenFor(tab: HomeTab): Screen = when (tab) {
        HomeTab.GALLERY -> Screen.Gallery
        HomeTab.RECENT -> Screen.Media(MediaFilter.MEDIA, recent = true)
    }

    private suspend fun collectAudioTracks(targets: List<File>): List<QueuedTrack> = withContext(Dispatchers.IO) {
        val seen = HashSet<String>()
        val out = ArrayList<QueuedTrack>()
        val coverCache = HashMap<String, LocalThumb?>()
        val albumMap = audioLibrary?.albums?.associateBy { it.folder.absolutePath }.orEmpty()

        fun coverFor(file: File, albumDir: File?): LocalThumb? {
            val dir = albumDir ?: file.parentFile
            val key = dir?.absolutePath ?: file.absolutePath
            if (coverCache.containsKey(key)) return coverCache[key]
            val matchedAlbum = dir?.let { albumMap[it.absolutePath] }
            val thumb = when {
                matchedAlbum?.coverImage != null ->
                    LocalThumb(matchedAlbum.coverImage, isVideo = false, isAudioArt = false)
                matchedAlbum?.embeddedArtTrack != null ->
                    LocalThumb(matchedAlbum.embeddedArtTrack, isVideo = false, isAudioArt = true)
                else -> {
                    val extCover = dir?.listFiles()?.firstOrNull { f ->
                        f.isFile && !f.name.startsWith(".") && FileTypes.category(f, false) == FileCategory.IMAGE &&
                            listOf("cover", "folder", "album", "front", "artwork").any {
                                f.nameWithoutExtension.lowercase(java.util.Locale.ROOT).contains(it)
                            }
                    }
                    if (extCover != null) LocalThumb(extCover, isVideo = false, isAudioArt = false)
                    else LocalThumb(file, isVideo = false, isAudioArt = true)
                }
            }
            coverCache[key] = thumb
            return thumb
        }

        fun addAudioFile(file: File, albumDir: File? = null) {
            if (!file.isFile) return
            val canon = runCatching { file.canonicalFile }.getOrDefault(file)
            if (seen.add(canon.absolutePath)) {
                val albumName = albumDir?.name ?: canon.parentFile?.name.orEmpty()
                out += QueuedTrack(
                    file = canon,
                    title = canon.nameWithoutExtension.ifEmpty { canon.name },
                    album = albumName,
                    coverThumb = coverFor(canon, albumDir),
                )
            }
        }

        fun collectFromFolder(dir: File): List<File> {
            val order = settings.folderSortOrder(dir.absolutePath, SortOrder(SortBy.NAME, ascending = true))
            val rawChildren = dir.listFiles() ?: return emptyList()
            val directTracks = rawChildren
                .asSequence()
                .filter { it.isFile && (showHidden || !it.name.startsWith(".")) && FileTypes.category(it, false) == FileCategory.AUDIO }
                .map { FileItem.from(it, countChildren = false) }
                .toList()
                .sortedWith(order)
                .map { it.file }
            if (directTracks.isNotEmpty()) return directTracks
            // Multi-disc / nested album folder fallback (1 level deep)
            return rawChildren
                .asSequence()
                .filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }
                .sortedWith(compareBy(NaturalOrder) { it.name })
                .flatMap { sub ->
                    val subOrder = settings.folderSortOrder(sub.absolutePath, SortOrder(SortBy.NAME, ascending = true))
                    (sub.listFiles() ?: emptyArray())
                        .asSequence()
                        .filter { it.isFile && (showHidden || !it.name.startsWith(".")) && FileTypes.category(it, false) == FileCategory.AUDIO }
                        .map { FileItem.from(it, countChildren = false) }
                        .toList()
                        .sortedWith(subOrder)
                        .map { it.file }
                        .asSequence()
                }
                .toList()
        }

        for (target in targets) {
            when {
                target.isFile && FileTypes.category(target, false) == FileCategory.AUDIO -> addAudioFile(target, null)
                target.isDirectory -> collectFromFolder(target).forEach { addAudioFile(it, target) }
            }
        }
        out
    }

    private fun enrichTrackMetadata(tracksToEnrich: List<QueuedTrack>, launchToken: Long) {
        if (tracksToEnrich.isEmpty()) return
        viewModelScope.launch {
            val enrichedByPath = withContext(Dispatchers.IO) {
                val mmr = MediaMetadataRetriever()
                val map = HashMap<String, QueuedTrack>(tracksToEnrich.size)
                try {
                    for (qt in tracksToEnrich) {
                        val updated = runCatching {
                            mmr.setDataSource(qt.file.absolutePath)
                            val tagTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                                ?.trim()?.takeIf { it.isNotEmpty() }
                            val tagArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
                            val tagAlbum = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                                ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
                            val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull() ?: 0L
                            qt.copy(
                                title = tagTitle ?: qt.title,
                                artist = tagArtist ?: qt.artist,
                                album = tagAlbum ?: qt.album,
                                durationMs = dur,
                            )
                        }.getOrDefault(qt)
                        map[qt.file.absolutePath] = updated
                    }
                } finally {
                    runCatching { mmr.release() }
                }
                map
            }
            val cur = nowPlaying ?: return@launch
            if (playbackLaunchMs != launchToken) return@launch
            val merged = cur.tracks.map { t -> enrichedByPath[t.file.absolutePath] ?: t }
            val active = merged.getOrNull(cur.currentTrackIndex)
            val updatedTitle = if (cur.liveMetadataReceived) {
                cur.currentTrackTitle
            } else {
                active?.title ?: cur.currentTrackTitle
            }
            val updatedDuration = cur.trackDurationMs.takeIf { it > 0L } ?: active?.durationMs ?: 0L
            nowPlaying = cur.copy(
                tracks = merged,
                currentTrackTitle = updatedTitle,
                currentArtist = cur.currentArtist ?: active?.artist,
                currentAlbum = cur.currentAlbum?.takeIf { it.isNotEmpty() } ?: active?.album,
                trackDurationMs = updatedDuration,
            )
            if (cur.hasLaunchedPlayer && cur.isPlaying && !cur.liveMetadataReceived) {
                scheduleFallbackAdvance()
            }
        }
    }

    private fun launchQueuedBatchFrom(launchContext: Context, startIndex: Int) {
        val cur = nowPlaying ?: return
        if (cur.tracks.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, cur.tracks.lastIndex)
        val batch = cur.tracks.subList(safeStart, cur.tracks.size)
        val batchFiles = batch.map { it.file }
        val batchTitle = batch.first().album.ifEmpty { cur.title }

        viewModelScope.launch {
            val launchedPkg: String? = if (batchFiles.size == 1) {
                FileIntents.openAudio(launchContext, batchFiles[0])
            } else {
                val playlist = withContext(Dispatchers.IO) {
                    runCatching { FileIntents.writePlaylistFile(launchContext, batchFiles, batchTitle) }.getOrNull()
                }
                if (playlist != null) {
                    FileIntents.launchPlaylist(launchContext, playlist, batchFiles, batchTitle)
                } else {
                    message("Couldn't create playlist")
                    null
                }
            }
            val latest = nowPlaying ?: return@launch
            if (launchedPkg != null) {
                pendingContinuationIndex = null
                val now = SystemClock.uptimeMillis()
                playbackLaunchMs = now
                trackAdvanceJob?.cancel()
                val firstTrack = latest.tracks.getOrNull(safeStart)
                nowPlaying = latest.copy(
                    currentTrackIndex = safeStart,
                    currentTrackTitle = firstTrack?.title ?: latest.currentTrackTitle,
                    currentArtist = firstTrack?.artist,
                    currentAlbum = firstTrack?.album?.takeIf { it.isNotEmpty() } ?: latest.currentAlbum,
                    coverThumb = firstTrack?.coverThumb ?: latest.coverThumb,
                    launchedBatchStart = safeStart,
                    launchedBatchEnd = latest.tracks.size,
                    hasLaunchedPlayer = true,
                    liveMetadataReceived = false,
                    playerPackage = launchedPkg.takeIf { it.isNotBlank() } ?: latest.playerPackage,
                    isPlaying = true,
                    trackDurationMs = firstTrack?.durationMs ?: 0L,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = now,
                )
                schedulePlaybackSync(delayMs = 2_000L)
                scheduleFallbackAdvance()
            } else if (!activityInForeground) {
                pendingContinuationIndex = safeStart
            }
        }
    }

    fun playAudioTargets(
        activityContext: android.content.Context,
        targets: List<File>,
        titleHint: String? = null,
    ) {
        if (targets.isEmpty()) return
        selection = emptySet()
        viewModelScope.launch {
            val initialTracks = collectAudioTracks(targets)
            if (initialTracks.isEmpty()) {
                message("No audio tracks found")
                return@launch
            }
            if (useBuiltInAudioPlayer) {
                nowPlaying = null
                val engineTracks = initialTracks.map { qt ->
                    AudioQueueTrack(
                        file = qt.file,
                        title = qt.title,
                        album = qt.album,
                        artist = qt.artist,
                        durationMs = qt.durationMs,
                        coverThumb = qt.coverThumb,
                    )
                }
                audioEngine.playTracks(engineTracks, startIndex = 0, startPositionMs = 0L, autoPlay = true)
                hasSavedAudioSession = true
                return@launch
            }
            val title = titleHint?.takeIf { it.isNotBlank() }
                ?: targets.singleOrNull()?.let { if (it.isDirectory) it.name else it.nameWithoutExtension.ifEmpty { it.name } }
                ?: "Playlist"
            val files = initialTracks.map { it.file }

            val launchedPkg: String? = if (files.size == 1) {
                FileIntents.openAudio(activityContext, files[0])
            } else {
                val playlist = withContext(Dispatchers.IO) {
                    runCatching { FileIntents.writePlaylistFile(activityContext, files, title) }.getOrNull()
                }
                if (playlist != null) {
                    FileIntents.launchPlaylist(activityContext, playlist, files, title)
                } else {
                    message("Couldn't create playlist")
                    null
                }
            }
            if (launchedPkg != null) {
                pendingContinuationIndex = null
                val launchTime = SystemClock.uptimeMillis()
                playbackLaunchMs = launchTime
                trackAdvanceJob?.cancel()
                val first = initialTracks.first()
                nowPlaying = NowPlayingState(
                    title = title,
                    trackCount = initialTracks.size,
                    currentTrackTitle = first.title,
                    currentArtist = first.artist,
                    currentAlbum = first.album.ifEmpty { title },
                    currentTrackIndex = 0,
                    tracks = initialTracks,
                    launchedBatchStart = 0,
                    launchedBatchEnd = initialTracks.size,
                    hasLaunchedPlayer = true,
                    liveMetadataReceived = false,
                    coverThumb = first.coverThumb,
                    playerPackage = launchedPkg.takeIf { it.isNotBlank() },
                    isPlaying = true,
                    trackDurationMs = first.durationMs,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = launchTime,
                )
                schedulePlaybackSync(delayMs = 2_000L)
                enrichTrackMetadata(initialTracks, launchTime)
            }
        }
    }

    fun playNextAudioTargets(
        targets: List<File>,
        titleHint: String? = null,
    ) {
        if (targets.isEmpty()) return
        selection = emptySet()
        viewModelScope.launch {
            val newTracks = collectAudioTracks(targets)
            if (newTracks.isEmpty()) {
                message("No audio tracks found")
                return@launch
            }
            if (useBuiltInAudioPlayer) {
                nowPlaying = null
                val engineTracks = newTracks.map { qt ->
                    AudioQueueTrack(
                        file = qt.file,
                        title = qt.title,
                        album = qt.album,
                        artist = qt.artist,
                        durationMs = qt.durationMs,
                        coverThumb = qt.coverThumb,
                    )
                }
                audioEngine.playNext(engineTracks)
                hasSavedAudioSession = true
                message(
                    if (newTracks.size == 1) "Playing \"${newTracks[0].title}\" next"
                    else "Queued ${newTracks.size} tracks to play next",
                )
            } else {
                addToPlaylist(targets, titleHint)
            }
        }
    }

    fun addToPlaylist(
        targets: List<File>,
        titleHint: String? = null,
    ) {
        if (targets.isEmpty()) return
        selection = emptySet()
        viewModelScope.launch {
            val newTracks = collectAudioTracks(targets)
            if (newTracks.isEmpty()) {
                message("No audio tracks found")
                return@launch
            }
            if (useBuiltInAudioPlayer) {
                nowPlaying = null
                val hadQueue = audioEngine.state.value.hasQueue
                val engineTracks = newTracks.map { qt ->
                    AudioQueueTrack(
                        file = qt.file,
                        title = qt.title,
                        album = qt.album,
                        artist = qt.artist,
                        durationMs = qt.durationMs,
                        coverThumb = qt.coverThumb,
                    )
                }
                val nextTotal = audioEngine.state.value.tracks.size + engineTracks.size
                audioEngine.addToQueueEnd(engineTracks)
                hasSavedAudioSession = true
                val addedMsg = when {
                    !hadQueue && newTracks.size == 1 -> "Added \"${newTracks[0].title}\" to playlist"
                    !hadQueue -> "Added ${newTracks.size} tracks to playlist"
                    newTracks.size == 1 -> "Added 1 track to playlist ($nextTotal total)"
                    else -> "Added ${newTracks.size} tracks to playlist ($nextTotal total)"
                }
                message(addedMsg)
                return@launch
            }
            val cur = nowPlaying
            if (cur == null) {
                val launchToken = SystemClock.uptimeMillis()
                playbackLaunchMs = launchToken
                val title = titleHint?.takeIf { it.isNotBlank() }
                    ?: targets.singleOrNull()?.let { if (it.isDirectory) it.name else it.nameWithoutExtension.ifEmpty { it.name } }
                    ?: "Playlist"
                val first = newTracks.first()
                nowPlaying = NowPlayingState(
                    title = title,
                    trackCount = newTracks.size,
                    currentTrackTitle = first.title,
                    currentArtist = first.artist,
                    currentAlbum = first.album.ifEmpty { title },
                    currentTrackIndex = 0,
                    tracks = newTracks,
                    launchedBatchStart = 0,
                    launchedBatchEnd = 0,
                    hasLaunchedPlayer = false,
                    liveMetadataReceived = false,
                    coverThumb = first.coverThumb,
                    isPlaying = false,
                    trackDurationMs = first.durationMs,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = 0L,
                )
                enrichTrackMetadata(newTracks, launchToken)
                val addedMsg = if (newTracks.size == 1) {
                    "Added \"${first.title}\" to playlist"
                } else {
                    "Added ${newTracks.size} tracks to playlist"
                }
                message(addedMsg)
            } else {
                val updatedTracks = cur.tracks + newTracks
                val token = playbackLaunchMs.takeIf { it > 0L } ?: SystemClock.uptimeMillis().also { playbackLaunchMs = it }
                nowPlaying = cur.copy(
                    tracks = updatedTracks,
                    trackCount = updatedTracks.size,
                )
                enrichTrackMetadata(newTracks, token)
                if (cur.hasLaunchedPlayer && cur.isPlaying && !cur.liveMetadataReceived) {
                    scheduleFallbackAdvance()
                }
                val addedMsg = if (newTracks.size == 1) {
                    "Added 1 track to playlist (${updatedTracks.size} total)"
                } else {
                    "Added ${newTracks.size} tracks to playlist (${updatedTracks.size} total)"
                }
                message(addedMsg)
            }
        }
    }

    fun playFromPlaylistIndex(activityContext: Context, index: Int) {
        launchQueuedBatchFrom(activityContext, index)
    }

    fun removeFromPlaylist(index: Int) {
        val cur = nowPlaying ?: return
        if (index !in cur.tracks.indices) return
        val updated = cur.tracks.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) {
            dismissNowPlaying()
            return
        }
        val newCurrent = when {
            index < cur.currentTrackIndex -> (cur.currentTrackIndex - 1).coerceAtLeast(0)
            index == cur.currentTrackIndex -> cur.currentTrackIndex.coerceAtMost(updated.lastIndex)
            else -> cur.currentTrackIndex
        }
        val newStart = if (index < cur.launchedBatchStart) (cur.launchedBatchStart - 1).coerceAtLeast(0) else cur.launchedBatchStart.coerceAtMost(updated.size)
        val newEnd = if (index < cur.launchedBatchEnd) (cur.launchedBatchEnd - 1).coerceAtLeast(newStart) else cur.launchedBatchEnd.coerceAtMost(updated.size)
        val active = updated[newCurrent]
        nowPlaying = cur.copy(
            tracks = updated,
            trackCount = updated.size,
            currentTrackIndex = newCurrent,
            currentTrackTitle = if (index == cur.currentTrackIndex) active.title else cur.currentTrackTitle,
            currentAlbum = if (index == cur.currentTrackIndex) active.album.ifEmpty { cur.title } else cur.currentAlbum,
            coverThumb = if (index == cur.currentTrackIndex) active.coverThumb ?: cur.coverThumb else cur.coverThumb,
            launchedBatchStart = newStart,
            launchedBatchEnd = newEnd,
        )
    }

    fun toggleMediaPlayPause(activityContext: Context) {
        val cur = nowPlaying ?: return
        if (!cur.hasLaunchedPlayer) {
            launchQueuedBatchFrom(activityContext, cur.currentTrackIndex)
            return
        }
        val now = SystemClock.uptimeMillis()
        val pos = computedTrackPositionMs(cur, now)
        FileIntents.dispatchMediaKey(activityContext, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        val nextPlaying = !cur.isPlaying
        nowPlaying = cur.copy(
            isPlaying = nextPlaying,
            trackPositionMs = pos,
            positionAnchorElapsedMs = now,
        )
        if (!nextPlaying) trackAdvanceJob?.cancel() else scheduleFallbackAdvance()
        schedulePlaybackSync(delayMs = 500L)
    }

    fun mediaSkipNext(activityContext: Context) {
        val cur = nowPlaying ?: return
        if (!cur.hasLaunchedPlayer) {
            val nextIdx = (cur.currentTrackIndex + 1).coerceAtMost(cur.tracks.lastIndex)
            val track = cur.tracks.getOrNull(nextIdx) ?: return
            nowPlaying = cur.copy(
                currentTrackIndex = nextIdx,
                currentTrackTitle = track.title,
                currentArtist = track.artist,
                currentAlbum = track.album.ifEmpty { cur.title },
                coverThumb = track.coverThumb ?: cur.coverThumb,
                trackDurationMs = track.durationMs,
                trackPositionMs = 0L,
            )
            return
        }
        // Seamlessly step into newly appended queued tracks when skipping past the end of the active batch
        if (cur.currentTrackIndex >= cur.launchedBatchEnd - 1 && cur.launchedBatchEnd < cur.tracks.size) {
            launchQueuedBatchFrom(activityContext, cur.launchedBatchEnd)
            return
        }
        val now = SystemClock.uptimeMillis()
        FileIntents.dispatchMediaKey(activityContext, KeyEvent.KEYCODE_MEDIA_NEXT)
        if (!cur.liveMetadataReceived && cur.tracks.size > 1) {
            val nextIdx = (cur.currentTrackIndex + 1).coerceAtMost(cur.tracks.lastIndex)
            if (nextIdx != cur.currentTrackIndex) {
                val track = cur.tracks[nextIdx]
                nowPlaying = cur.copy(
                    currentTrackIndex = nextIdx,
                    currentTrackTitle = track.title,
                    currentArtist = track.artist,
                    currentAlbum = track.album.ifEmpty { cur.title },
                    coverThumb = track.coverThumb ?: cur.coverThumb,
                    isPlaying = true,
                    trackDurationMs = track.durationMs,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = now,
                )
                scheduleFallbackAdvance()
            }
        } else {
            nowPlaying = cur.copy(trackPositionMs = 0L, positionAnchorElapsedMs = now)
        }
        schedulePlaybackSync(delayMs = 500L)
    }

    fun mediaSkipPrevious(activityContext: Context) {
        val cur = nowPlaying ?: return
        if (!cur.hasLaunchedPlayer) {
            val prevIdx = (cur.currentTrackIndex - 1).coerceAtLeast(0)
            val track = cur.tracks.getOrNull(prevIdx) ?: return
            nowPlaying = cur.copy(
                currentTrackIndex = prevIdx,
                currentTrackTitle = track.title,
                currentArtist = track.artist,
                currentAlbum = track.album.ifEmpty { cur.title },
                coverThumb = track.coverThumb ?: cur.coverThumb,
                trackDurationMs = track.durationMs,
                trackPositionMs = 0L,
            )
            return
        }
        if (cur.currentTrackIndex <= cur.launchedBatchStart && cur.launchedBatchStart > 0) {
            launchQueuedBatchFrom(activityContext, cur.launchedBatchStart - 1)
            return
        }
        val now = SystemClock.uptimeMillis()
        FileIntents.dispatchMediaKey(activityContext, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        if (!cur.liveMetadataReceived && cur.tracks.size > 1) {
            val prevIdx = (cur.currentTrackIndex - 1).coerceAtLeast(0)
            if (prevIdx != cur.currentTrackIndex) {
                val track = cur.tracks[prevIdx]
                nowPlaying = cur.copy(
                    currentTrackIndex = prevIdx,
                    currentTrackTitle = track.title,
                    currentArtist = track.artist,
                    currentAlbum = track.album.ifEmpty { cur.title },
                    coverThumb = track.coverThumb ?: cur.coverThumb,
                    isPlaying = true,
                    trackDurationMs = track.durationMs,
                    trackPositionMs = 0L,
                    positionAnchorElapsedMs = now,
                )
                scheduleFallbackAdvance()
            }
        } else {
            nowPlaying = cur.copy(trackPositionMs = 0L, positionAnchorElapsedMs = now)
        }
        schedulePlaybackSync(delayMs = 500L)
    }

    fun openMediaPlayer(activityContext: Context) {
        val cur = nowPlaying
        if (cur != null && !cur.hasLaunchedPlayer) {
            launchQueuedBatchFrom(activityContext, cur.currentTrackIndex)
            return
        }
        if (!FileIntents.openPlayerApp(activityContext, cur?.playerPackage)) {
            message("No audio player found")
        }
    }

    fun dismissNowPlaying() {
        pendingContinuationIndex = null
        trackAdvanceJob?.cancel()
        nowPlaying = null
    }

    fun openPhoto(item: FileItem) {
        val source = when (screen) {
            is Screen.Browser -> items
            is Screen.Media -> mediaItems
            else -> listOf(item)
        }
        val media = source.filter { it.category == FileCategory.IMAGE || it.category == FileCategory.VIDEO }
        val list = if (media.any { it.path == item.path }) media else listOf(item)
        val index = list.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
        stack += Screen.PhotoViewer(list, index)
    }

    fun openPhotoEditor(item: FileItem, viewerIndex: Int) {
        editorEditState = PhotoEditState()
        editorTabName = "CROP"
        editorUndoStack = emptyList()
        editorRedoStack = emptyList()
        stack += Screen.PhotoEditor(item, viewerIndex)
    }

    fun updateEditorState(state: PhotoEditState) {
        editorEditState = state
    }

    fun updateEditorTab(tabName: String) {
        editorTabName = tabName
    }

    fun updateEditorHistory(undo: List<PhotoEditState>, redo: List<PhotoEditState>) {
        editorUndoStack = undo
        editorRedoStack = redo
    }

    fun isFavorite(file: File): Boolean = file.absolutePath in favorites

    fun toggleFavorite(file: File) {
        val path = file.absolutePath
        val next = if (path in favorites) favorites - path else favorites + path
        favorites = next
        settings.favorites = next
        message(if (path in next) "Added to Favourites" else "Removed from Favourites")
        val s = screen as? Screen.Media
        if (s != null && s.filter == MediaFilter.FAVORITES) {
            loadMedia(MediaFilter.FAVORITES, recent = false)
        }
    }

    fun toggleFavorites(files: List<File>) {
        if (files.isEmpty()) return
        val allFav = files.all { it.absolutePath in favorites }
        val next = if (allFav) favorites - files.map { it.absolutePath }.toSet()
        else favorites + files.map { it.absolutePath }
        favorites = next
        settings.favorites = next
        selection = emptySet()
        message(if (allFav) "Removed ${files.size} from Favourites" else "Added ${files.size} to Favourites")
        val s = screen as? Screen.Media
        if (s != null && s.filter == MediaFilter.FAVORITES) {
            loadMedia(MediaFilter.FAVORITES, recent = false)
        }
    }

    fun recordRecentDestination(dir: File) {
        val path = dir.absolutePath
        val next = (listOf(path) + recentDestinations.filterNot { it == path }).take(5)
        recentDestinations = next
        settings.recentDestinations = next
    }

    fun openDestinationPicker(files: List<File>, move: Boolean) {
        if (files.isEmpty()) return
        selection = emptySet()
        if (mediaFolders.isEmpty()) refreshHome()
        stack += Screen.PickDestination(files, move)
    }

    private fun finishTransferNavigation(files: List<File>, move: Boolean) {
        if (screen is Screen.PickDestination) pop()
        if (move) {
            val viewer = screen as? Screen.PhotoViewer
            if (viewer != null) {
                val movedPaths = files.mapTo(HashSet()) { it.absolutePath }
                val remaining = viewer.photos.filterNot { it.path in movedPaths }
                if (remaining.isEmpty()) {
                    pop()
                } else {
                    val idx = viewer.photos.indexOfFirst { it.path in movedPaths }
                        .let { if (it < 0) viewer.initialIndex else it }
                        .coerceIn(0, remaining.lastIndex)
                    stack[stack.lastIndex] = Screen.PhotoViewer(remaining, idx)
                }
            }
        }
    }

    fun copyOrMoveTo(files: List<File>, destDir: File, move: Boolean) {
        if (files.isEmpty()) return
        selection = emptySet()
        recordRecentDestination(destDir)
        runOperation(if (move) "Moving to ${destDir.name}" else "Copying to ${destDir.name}") { progress ->
            val created = FileOperations.transfer(files, destDir, move, progress)
            scan(if (move) files + created else created)
            withContext(Dispatchers.Main) {
                finishTransferNavigation(files, move)
                refreshHome()
            }
            "${if (move) "Moved" else "Copied"} ${created.size} item(s) to ${destDir.name}"
        }
    }

    fun createFolderAndCopyOrMove(files: List<File>, parentDir: File, folderName: String, move: Boolean) {
        val cleanName = folderName.trim()
        if (files.isEmpty() || cleanName.isEmpty()) return
        selection = emptySet()
        runOperation(if (move) "Moving to $cleanName" else "Copying to $cleanName") { progress ->
            val parentCanonical = parentDir.canonicalPath
            files.forEach { src ->
                val srcCanonical = src.canonicalPath
                if (src.isDirectory && (parentCanonical == srcCanonical || parentCanonical.startsWith(srcCanonical + File.separator))) {
                    throw java.io.IOException("Can't ${if (move) "move" else "copy"} \"${src.name}\" into itself")
                }
            }
            val newDir = FileOperations.createFolder(parentDir, cleanName)
            val created = try {
                FileOperations.transfer(files, newDir, move, progress)
            } catch (e: Throwable) {
                if (newDir.listFiles().isNullOrEmpty()) newDir.delete()
                throw e
            }
            withContext(Dispatchers.Main) {
                recordRecentDestination(newDir)
                finishTransferNavigation(files, move)
                refreshHome()
            }
            scan(if (move) files + created + newDir else created + newDir)
            "${if (move) "Moved" else "Copied"} ${created.size} item(s) to ${newDir.name}"
        }
    }

    fun openCollage(items: List<FileItem>) {
        val images = items.filter { it.category == FileCategory.IMAGE }.take(6)
        if (images.size < 2) {
            message("Select 2–6 images to create a collage")
            return
        }
        selection = emptySet()
        stack += Screen.Collage(images)
    }

    fun saveCollage(destDir: File, render: () -> android.graphics.Bitmap) {
        runOperation("Saving collage") { _ ->
            destDir.mkdirs()
            val target = FileOperations.uniqueTarget(destDir, "Collage_${System.currentTimeMillis() % 100000}.jpg")
            val bitmap = render()
            try {
                target.outputStream().use { os ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, os)
                }
            } finally {
                bitmap.recycle()
            }
            scan(listOf(target))
            withContext(Dispatchers.Main) {
                if (screen is Screen.Collage) stack.removeAt(stack.lastIndex)
            }
            "Saved collage to ${destDir.name}/${target.name}"
        }
    }

    fun deletePhotoFromViewer(item: FileItem, permanent: Boolean = false) {
        runOperation(if (permanent) "Deleting" else "Moving to Bin") { progress ->
            if (permanent) {
                FileOperations.delete(listOf(item.file), progress)
            } else {
                trash.moveToTrash(listOf(item.file), progress)
            }
            scan(listOf(item.file))
            withContext(Dispatchers.Main) {
                val viewer = screen as? Screen.PhotoViewer
                if (viewer != null) {
                    val remaining = viewer.photos.filterNot { it.path == item.path }
                    if (remaining.isEmpty()) {
                        pop()
                    } else {
                        val idx = viewer.photos.indexOfFirst { it.path == item.path }
                            .coerceIn(0, remaining.lastIndex)
                        stack[stack.lastIndex] = Screen.PhotoViewer(remaining, idx)
                    }
                }
            }
            if (permanent) "Deleted \"${item.name}\"" else "Moved \"${item.name}\" to Bin"
        }
    }

    fun saveEditedPhoto(
        source: FileItem,
        edit: PhotoEditState,
        overwrite: Boolean,
        maxExportDim: Int = 4096,
        saveToCutoutsDir: Boolean = false,
        quality: Int = 92,
        exportFormat: dev.daryl.folio.data.ExportFormat? = null,
    ) {
        runOperation("Saving photo") { _ ->
            val saved = PhotoEditorEngine.saveEdited(
                sourceFile = source.file,
                state = edit,
                overwrite = overwrite,
                maxExportDim = maxExportDim,
                saveToCutoutsDir = saveToCutoutsDir,
                quality = quality,
                exportFormat = exportFormat,
            )
            scan(listOf(saved))
            val updatedItem = FileItem.from(saved, countChildren = false)
            withContext(Dispatchers.Main) {
                // Pop the editor and update the PhotoViewer beneath it so the new/edited photo shows immediately
                if (screen is Screen.PhotoEditor) {
                    val editor = screen as Screen.PhotoEditor
                    stack.removeAt(stack.lastIndex)
                    val viewer = screen as? Screen.PhotoViewer
                    if (viewer != null) {
                        val newPhotos = if (overwrite && !saveToCutoutsDir) {
                            viewer.photos.map { if (it.path == source.path) updatedItem else it }
                        } else {
                            val list = viewer.photos.toMutableList()
                            val insertAt = (editor.viewerIndex + 1).coerceIn(0, list.size)
                            list.add(insertAt, updatedItem)
                            list
                        }
                        val targetIdx = newPhotos.indexOfFirst { it.path == updatedItem.path }.coerceAtLeast(0)
                        stack[stack.lastIndex] = Screen.PhotoViewer(newPhotos, targetIdx)
                    }
                }
            }
            when {
                saveToCutoutsDir -> "Saved cutout to Pictures/Theka Cutouts/${saved.name}"
                overwrite -> "Saved \"${saved.name}\""
                else -> "Saved copy \"${saved.name}\""
            }
        }
    }

    fun setMediaFilter(filter: MediaFilter) {
        val s = screen as? Screen.Media ?: return
        selection = emptySet()
        stack[stack.lastIndex] = s.copy(filter = filter)
        loadMedia(filter, s.recent)
    }

    fun mediaCacheKey(filter: MediaFilter, recent: Boolean): String = "${filter.name}_$recent"

    fun cachedMediaFor(filter: MediaFilter, recent: Boolean): List<FileItem>? =
        mediaCache[mediaCacheKey(filter, recent)]

    fun preloadMedia(filter: MediaFilter, recent: Boolean) {
        if (!recent && filter == MediaFilter.AUDIO) {
            if (audioLibrary != null || audioLibraryLoading) return
            viewModelScope.launch {
                audioLibraryLoading = true
                audioLibrary = fetchAudioLibrary()
                audioLibraryLoading = false
            }
            return
        }
        val key = mediaCacheKey(filter, recent)
        if (filter != MediaFilter.FAVORITES && key in mediaCache) return
        viewModelScope.launch {
            val loaded = fetchMediaList(filter, recent)
            mediaCache = mediaCache + (key to loaded)
        }
    }

    private suspend fun fetchAudioLibrary(): AudioLibrary =
        withContext(Dispatchers.IO) {
            runCatching {
                MediaQueries.queryAudioLibrary(
                    context = context,
                    showHidden = showHidden,
                    excludedFolders = hiddenGalleryFolders,
                    includedFolders = includedGalleryFolders,
                )
            }.getOrDefault(AudioLibrary(emptyList(), emptyList()))
        }

    private suspend fun fetchMediaList(filter: MediaFilter, recent: Boolean): List<FileItem> =
        withContext(Dispatchers.IO) {
            if (filter == MediaFilter.FAVORITES) {
                favorites
                    .map { File(it) }
                    .filter { it.exists() }
                    .map { FileItem.from(it, countChildren = false) }
                    .sortedByDescending { it.lastModified }
            } else {
                runCatching {
                    MediaQueries.query(
                        context = context,
                        filter = filter,
                        recentDays = if (recent) 30 else null,
                        showHidden = showHidden,
                        excludedFolders = hiddenGalleryFolders,
                        includedFolders = includedGalleryFolders,
                    )
                }.getOrDefault(emptyList())
            }
        }

    private fun loadMedia(filter: MediaFilter, recent: Boolean) {
        if (!recent && filter == MediaFilter.AUDIO) {
            mediaItems = audioLibrary?.looseTracks ?: emptyList()
            refreshSavedPlaylists()
            viewModelScope.launch {
                audioLibraryLoading = true
                mediaLoading = true
                val loaded = fetchAudioLibrary()
                audioLibrary = loaded
                mediaItems = loaded.looseTracks
                audioLibraryLoading = false
                mediaLoading = false
            }
            return
        }
        val key = mediaCacheKey(filter, recent)
        mediaItems = mediaCache[key] ?: emptyList()
        viewModelScope.launch {
            mediaLoading = true
            val loaded = fetchMediaList(filter, recent)
            mediaItems = loaded
            mediaCache = mediaCache + (key to loaded)
            mediaLoading = false
        }
    }

    /** Navigates to [dir] within the browser, recording it on the back stack. */
    fun navigateTo(dir: File) {
        val current = screen as? Screen.Browser
        if (current != null) {
            val next = current.copy(dir = dir)
            if (next != current) stack += next
        } else {
            openFolder(dir)
            return
        }
        loadFolderState(dir)
    }

    private fun loadFolderState(dir: File) {
        currentDir = dir
        selection = emptySet()
        query = ""
        searchActive = false
        load(dir)
    }

    fun saveScroll(dir: File, index: Int) {
        scrollPositions[dir.absolutePath] = index
    }

    fun scrollFor(dir: File): Int = scrollPositions[dir.absolutePath] ?: 0

    /** Handles system back: returns to the previous screen in history. Returns false when the app should close. */
    fun back(): Boolean {
        when {
            selection.isNotEmpty() -> selection = emptySet()
            searchActive -> {
                searchActive = false
                query = ""
            }
            stack.size > 1 -> pop()
            else -> return false
        }
        return true
    }

    fun goHome() {
        val root = rootScreenFor(homeTab)
        stack.clear()
        stack += root
        selection = emptySet()
        searchActive = false
        query = ""
        when (root) {
            Screen.Gallery -> refreshHome()
            is Screen.Media -> loadMedia(root.filter, root.recent)
            else -> Unit
        }
    }

    private fun pop() {
        stack.removeAt(stack.lastIndex)
        selection = emptySet()
        searchActive = false
        query = ""
        when (val s = screen) {
            is Screen.Gallery -> refreshHome()
            is Screen.Media -> loadMedia(s.filter, s.recent)
            is Screen.Browser -> loadFolderState(s.dir)
            Screen.Trash -> refreshTrash()
            else -> Unit
        }
    }

    // ---- loading --------------------------------------------------------------------------

    private fun load(dir: File, silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) loading = true
            error = null
            try {
                rawItems = withContext(Dispatchers.IO) { FileOperations.list(dir, showHidden) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                rawItems = emptyList()
                error = e.message ?: "Can't open this folder"
            } finally {
                loading = false
            }
        }
    }

    fun refresh() {
        currentDir?.let { load(it) }
    }

    private fun reloadCurrent() {
        when (val s = screen) {
            is Screen.Browser -> currentDir?.let { load(it, silent = true) }
            is Screen.Media -> loadMedia(s.filter, s.recent)
            Screen.Gallery -> refreshHome()
            Screen.Vault -> if (vaultUnlocked) refreshVaultEntries()
            Screen.Trash -> refreshTrash()
            else -> Unit
        }
    }

    // ---- preferences ----------------------------------------------------------------------

    private fun defaultSortOrder(galleryMode: Boolean): SortOrder =
        if (galleryMode) SortOrder(SortBy.DATE, ascending = false)
        else SortOrder(SortBy.NAME, ascending = true)

    fun sortOrderFor(dir: File, galleryMode: Boolean = false): SortOrder =
        folderSortOverrides[dir.absolutePath] ?: settings.folderSortOrder(dir.absolutePath, defaultSortOrder(galleryMode))

    fun updateFolderSort(dir: File, order: SortOrder) {
        settings.setFolderSortOrder(dir.absolutePath, order)
        folderSortOverrides = folderSortOverrides + (dir.absolutePath to order)
    }

    fun updateHomeSort(order: HomeSortOrder) {
        homeSortOrder = order
        settings.homeSortOrder = order
    }

    fun toggleGalleryMediaOnly() {
        galleryMediaOnly = !galleryMediaOnly
        settings.galleryMediaOnly = galleryMediaOnly
    }

    fun toggleShowAudioFolders() {
        showAudioFolders = !showAudioFolders
        settings.showAudioFolders = showAudioFolders
        refreshHome()
    }

    fun toggleViewMode() {
        viewMode = if (viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        settings.viewMode = viewMode
    }

    fun toggleGalleryViewMode() {
        galleryViewMode = if (galleryViewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        settings.galleryViewMode = galleryViewMode
    }

    fun toggleRecentViewMode() {
        recentViewMode = if (recentViewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        settings.recentViewMode = recentViewMode
    }

    fun toggleHidden() {
        showHidden = !showHidden
        settings.showHidden = showHidden
        mediaCache = emptyMap()
        audioLibrary = null
        reloadCurrent()
    }

    // ---- selection ------------------------------------------------------------------------

    private fun currentSelectableFiles(): Set<File> = when (val s = screen) {
        is Screen.Media -> {
            if (!s.recent && s.filter == MediaFilter.AUDIO) {
                val lib = audioLibrary
                if (lib != null) {
                    (lib.albums.map { it.folder } + lib.looseTracks.map { it.file }).toSet()
                } else {
                    mediaItems.map { it.file }.toSet()
                }
            } else {
                mediaItems.map { it.file }.toSet()
            }
        }
        else -> items.map { it.file }.toSet()
    }

    fun toggleSelection(file: File) {
        selection = if (file in selection) selection - file else selection + file
    }

    fun selectAll() {
        selection = currentSelectableFiles()
    }

    fun toggleSelectAll() {
        val all = currentSelectableFiles()
        selection = if (all.isNotEmpty() && selection.containsAll(all)) emptySet() else all
    }

    fun clearSelection() {
        selection = emptySet()
    }

    // ---- file operations ------------------------------------------------------------------

    fun createFolder(name: String) {
        val dir = currentDir ?: return
        runOperation("Creating folder") {
            FileOperations.createFolder(dir, name.trim())
            null
        }
    }

    fun createDocument(name: String, ext: String, targetDir: File? = null) {
        val dir = targetDir ?: currentDir ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        runOperation("Creating document") { _ ->
            val created = DocumentParser.createDocument(dir, name, ext)
            scan(listOf(created))
            val item = FileItem.from(created, countChildren = false)
            withContext(Dispatchers.Main) {
                if (DocumentParser.isSupported(created)) {
                    stack.add(Screen.DocumentViewer(item, startEditing = true))
                } else {
                    stack.add(Screen.TextViewer(item, startEditing = true))
                }
            }
            "Created \"${created.name}\""
        }
    }

    fun rename(file: File, newName: String) {
        runOperation("Renaming") {
            val target = FileOperations.rename(file, newName.trim())
            scan(listOf(file, target))
            null
        }
        selection = emptySet()
    }

    fun delete(files: List<File>) {
        selection = emptySet()
        runOperation("Deleting") { progress ->
            FileOperations.delete(files, progress)
            scan(files)
            if (files.size == 1) "Deleted \"${files[0].name}\"" else "Deleted ${files.size} items"
        }
    }

    fun extract(archive: File, toFolder: Boolean, password: String? = null) {
        passwordPrompt = null
        val parent = archive.parentFile ?: return
        val dest = if (toFolder && !Archives.isSingleFile(archive)) {
            FileOperations.uniqueTarget(parent, Archives.baseName(archive))
        } else parent
        val createdDest = !dest.exists()

        runOperation("Extracting ${archive.name}") { progress ->
            try {
                Archives.extract(archive, dest, password, progress)
                scanTree(dest)
                if (createdDest) "Extracted to \"${dest.name}\"" else "Extracted \"${archive.name}\""
            } catch (e: Throwable) {
                if (createdDest) dest.deleteRecursively()
                when (e) {
                    is PasswordRequiredException -> {
                        passwordPrompt = PasswordPrompt(archive, toFolder, wrongPassword = false); null
                    }
                    is WrongPasswordException -> {
                        passwordPrompt = PasswordPrompt(archive, toFolder, wrongPassword = true); null
                    }
                    else -> throw e
                }
            }
        }
    }

    fun dismissPasswordPrompt() {
        passwordPrompt = null
    }

    fun compress(files: List<File>, zipName: String) {
        val parent = files.firstOrNull()?.parentFile ?: return
        selection = emptySet()
        val name = zipName.trim().let { if (it.endsWith(".zip", true)) it else "$it.zip" }
        val target = FileOperations.uniqueTarget(parent, name)
        runOperation("Compressing") { progress ->
            Archives.compressToZip(files, target, progress)
            scan(listOf(target))
            "Created \"${target.name}\""
        }
    }

    fun cancelOperation() {
        operationJob?.cancel()
    }

    private fun runOperation(title: String, block: suspend (progress: (String, Float?) -> Unit) -> String?) {
        if (operationJob?.isActive == true) {
            message("Please wait for the current operation to finish")
            return
        }
        operationJob = viewModelScope.launch {
            // Only show the progress dialog for operations that take a noticeable time.
            val showJob = launch {
                kotlinx.coroutines.delay(250)
                if (_operation.value == null) _operation.value = OperationState(title)
            }
            var lastUpdate = 0L
            try {
                val result = withContext(Dispatchers.IO) {
                    block { current, fraction ->
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 80 || fraction == 1f) {
                            lastUpdate = now
                            if (showJob.isCompleted) _operation.value = OperationState(title, current, fraction)
                        }
                    }
                }
                result?.let { message(it) }
            } catch (e: CancellationException) {
                message("Cancelled")
            } catch (e: Throwable) {
                message(e.message ?: "Something went wrong")
            } finally {
                showJob.cancel()
                _operation.value = null
                reloadCurrent()
            }
        }
    }

    // ---- helpers --------------------------------------------------------------------------

    fun message(text: String) {
        _messages.trySend(text)
    }

    /** On Android 11+ the storage layer keeps MediaStore in sync for us; older versions need a scan. */
    private fun scan(files: List<File>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
        val paths = files.flatMap { f ->
            if (f.isDirectory) f.walkTopDown().take(2000).map { it.absolutePath }.toList() else listOf(f.absolutePath)
        }
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }

    private fun scanTree(dir: File) = scan(listOf(dir))
}
