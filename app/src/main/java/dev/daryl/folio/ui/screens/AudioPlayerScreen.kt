package dev.daryl.folio.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.daryl.folio.audio.AudioPlayerState
import dev.daryl.folio.audio.AudioRepeatMode
import dev.daryl.folio.audio.EqPresets
import dev.daryl.folio.audio.SavedPlaylist
import dev.daryl.folio.audio.SleepTimerMode
import dev.daryl.folio.audio.ThekaDspAudioProcessor
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.CategoryBadge
import dev.daryl.folio.ui.components.TextInputDialog
import dev.daryl.folio.ui.components.formatTrackTime
import dev.daryl.folio.ui.t
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    vm: MainViewModel,
    screen: Screen.AudioPlayer,
    snackbar: SnackbarHostState,
) {
    val state by vm.audioPlayerState.collectAsStateWithLifecycle()
    val engine = vm.audioEngine
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = screen.initialTab.coerceIn(0, 2), pageCount = { 3 })
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showTrackInfoDialog by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<SavedPlaylist?>(null) }

    LaunchedEffect(screen.initialTab) {
        val target = screen.initialTab.coerceIn(0, 2)
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(Unit) {
        vm.refreshSavedPlaylists()
    }

    BackHandler { vm.back() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = t("Minimise"))
                    }
                },
                title = {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val tabs = listOf(t("Player"), t("Playlist"), t("Equaliser"))
                        tabs.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = pagerState.currentPage == idx,
                                onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                                icon = {},
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                },
                actions = {
                    if (state.hasQueue) {
                        IconButton(onClick = { showSavePlaylistDialog = true }) {
                            Icon(Icons.Rounded.Save, contentDescription = t("Save playlist"))
                        }
                    }
                },
            )
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
        ) { page ->
            when (page) {
                0 -> NowPlayingTab(
                    vm = vm,
                    state = state,
                    onOpenSpeed = { showSpeedDialog = true },
                    onOpenSleep = { showSleepDialog = true },
                    onOpenEq = { scope.launch { pagerState.animateScrollToPage(2) } },
                    onOpenQueue = { scope.launch { pagerState.animateScrollToPage(1) } },
                    onOpenTrackInfo = { showTrackInfoDialog = true },
                    onSavePlaylist = { showSavePlaylistDialog = true },
                )
                1 -> PlaylistTab(
                    vm = vm,
                    state = state,
                    savedPlaylists = vm.savedPlaylists,
                    onSavePlaylist = { showSavePlaylistDialog = true },
                    onRenamePlaylist = { renamePlaylistTarget = it },
                    onDeletePlaylist = vm::deleteSavedPlaylist,
                    onPlaySaved = { pl -> vm.loadSavedPlaylist(context, pl, autoPlay = true) },
                    onQueueSaved = { pl -> vm.loadSavedPlaylist(context, pl, autoPlay = false) },
                )
                else -> EqualiserTab(
                    state = state,
                    onToggleEq = engine::setEqEnabled,
                    onBandChange = engine::setEqBand,
                    onPreampChange = engine::setEqPreamp,
                    onSelectPreset = engine::applyEqPreset,
                    onDeleteCustomPreset = engine::deleteCustomEqPreset,
                    onSavePreset = { showSavePresetDialog = true },
                    onResetFlat = engine::resetEqFlat,
                    onToggleLimiter = engine::setLimiterEnabled,
                    onBalanceChange = engine::setBalance,
                    onToggleMono = engine::setMono,
                    onToggleReplayGain = engine::setReplayGainEnabled,
                    onCrossfadeChange = engine::setCrossfadeSec,
                )
            }
        }
    }

    if (showSavePlaylistDialog) {
        val suggested = state.activeTrack?.album?.takeIf { it.isNotBlank() } ?: "My Playlist"
        TextInputDialog(
            title = t("Save playlist"),
            initial = suggested,
            confirmLabel = t("Save"),
            icon = Icons.Rounded.Save,
            message = t("Saved as a portable .m3u8 playlist in Music/Playlists."),
            onConfirm = { name ->
                showSavePlaylistDialog = false
                vm.saveCurrentPlaylist(name)
            },
            onDismiss = { showSavePlaylistDialog = false },
        )
    }

    if (showSavePresetDialog) {
        TextInputDialog(
            title = t("Save EQ preset"),
            initial = "",
            confirmLabel = t("Save"),
            icon = Icons.Rounded.GraphicEq,
            onConfirm = { name ->
                showSavePresetDialog = false
                engine.saveCustomEqPreset(name)
                vm.message("Saved EQ preset \"$name\"")
            },
            onDismiss = { showSavePresetDialog = false },
        )
    }

    renamePlaylistTarget?.let { target ->
        TextInputDialog(
            title = t("Rename playlist"),
            initial = target.name,
            confirmLabel = t("Rename"),
            icon = Icons.Rounded.DriveFileRenameOutline,
            onConfirm = { newName ->
                renamePlaylistTarget = null
                vm.renameSavedPlaylist(target, newName)
            },
            onDismiss = { renamePlaylistTarget = null },
        )
    }

    if (showSpeedDialog) {
        SpeedPickerDialog(
            currentSpeed = state.playbackSpeed,
            onPick = { spd ->
                engine.setPlaybackSpeed(spd)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            currentMode = state.sleepTimerMode,
            remainingMs = state.sleepTimerRemainingMs,
            onPickMinutes = { mins ->
                engine.setSleepTimerMinutes(mins)
                showSleepDialog = false
            },
            onEndOfTrack = {
                engine.setSleepTimerEndOfTrack()
                showSleepDialog = false
            },
            onEndOfPlaylist = {
                engine.setSleepTimerEndOfPlaylist()
                showSleepDialog = false
            },
            onCancelTimer = {
                engine.cancelSleepTimer()
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showTrackInfoDialog) {
        state.activeTrack?.let { track ->
            TrackDetailsDialog(track = track, onDismiss = { showTrackInfoDialog = false })
        }
    }
}

@Composable
private fun NowPlayingTab(
    vm: MainViewModel,
    state: AudioPlayerState,
    onOpenSpeed: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    onSavePlaylist: () -> Unit,
) {
    val context = LocalContext.current
    val engine = vm.audioEngine
    val track = state.activeTrack
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showLyrics by remember(track?.file?.absolutePath) { mutableStateOf(false) }

    if (track == null) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(t("Nothing playing"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                t("Play an album, audio file, or saved playlist to start listening."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (vm.hasSavedAudioSession) {
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(onClick = vm::resumeSavedAudioSession) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Resume last session"))
                }
            }
        }
        return
    }

    val isFav = vm.isFavorite(track.file)
    val badge = track.techInfo?.formatBadge().orEmpty()

    val artworkBlock: @Composable (Modifier) -> Unit = { mod ->
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = mod.aspectRatio(1f),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CategoryBadge(FileCategory.AUDIO, size = 96.dp)
                }
                if (track.coverThumb != null) {
                    AsyncImage(
                        model = track.coverThumb,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Lyrics overlay when toggled on
                AnimatedVisibility(
                    visible = showLyrics,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LyricsOverlay(
                        state = state,
                        onSeek = engine::seekTo,
                    )
                }

                // Top-left format badge (FLAC 24-bit 96 kHz / MP3 320 kbps)
                if (badge.isNotEmpty() && !showLyrics) {
                    Surface(
                        onClick = onOpenTrackInfo,
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Top-right Lyrics & Info overlay chips
                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        onClick = { showLyrics = !showLyrics },
                        shape = CircleShape,
                        color = if (showLyrics) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.62f),
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = t("Lyrics"),
                            tint = if (showLyrics) MaterialTheme.colorScheme.onPrimary else Color.White,
                            modifier = Modifier.padding(7.dp).size(18.dp),
                        )
                    }
                    Surface(
                        onClick = onOpenTrackInfo,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = t("Track info"),
                            tint = Color.White,
                            modifier = Modifier.padding(7.dp).size(18.dp),
                        )
                    }
                }
            }
        }
    }

    val controlsBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Title, Artist/Album, Favourite button
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOfNotNull(
                        track.artist?.takeIf { it.isNotBlank() },
                        track.album.takeIf { it.isNotBlank() },
                    ).joinToString(" • ")
                    if (sub.isNotEmpty()) {
                        Text(
                            sub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { vm.toggleFavorite(track.file) }) {
                    Icon(
                        if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = t(if (isFav) "Remove from Favourites" else "Add to Favourites"),
                        tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Scrubbable seek bar
            val dur = state.durationMs.coerceAtLeast(1L)
            var scrubbing by remember { mutableStateOf(false) }
            var scrubPos by remember { mutableFloatStateOf(0f) }
            val sliderVal = if (scrubbing) scrubPos else state.positionMs.coerceIn(0L, dur).toFloat()

            Slider(
                value = sliderVal,
                onValueChange = { v ->
                    scrubbing = true
                    scrubPos = v
                },
                onValueChangeFinished = {
                    engine.seekTo(scrubPos.toLong())
                    scrubbing = false
                },
                valueRange = 0f..dur.toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    formatTrackTime(sliderVal.toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${state.currentIndex + 1} / ${state.tracks.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onOpenQueue),
                )
                Text(
                    if (state.durationMs > 0L) formatTrackTime(state.durationMs) else "--:--",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Primary transport row: Shuffle, Prev, Play/Pause, Next, Repeat
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = engine::toggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = t("Shuffle"),
                        tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = engine::skipPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = t("Previous"),
                        modifier = Modifier.size(32.dp),
                    )
                }
                FilledIconButton(
                    onClick = engine::togglePlayPause,
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = t(if (state.isPlaying) "Pause" else "Play"),
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(onClick = engine::skipNext, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = t("Next"),
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = engine::cycleRepeatMode) {
                    val repIcon = if (state.repeatMode == AudioRepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else Icons.Rounded.Repeat
                    Icon(
                        repIcon,
                        contentDescription = t("Loop"),
                        tint = if (state.repeatMode != AudioRepeatMode.OFF) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Secondary transport strip: Stop, -15s, +15s
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = { engine.seekBy(-15_000L) }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "-15s")
                }
                FilledTonalButton(
                    onClick = engine::stopPlayback,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Stop"))
                }
                FilledTonalIconButton(onClick = { engine.seekBy(15_000L) }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "+15s")
                }
            }

            Spacer(Modifier.height(14.dp))

            // Feature pills row: Equaliser, Speed, Sleep timer, Save playlist, Open with…
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.eqEnabled,
                        onClick = onOpenEq,
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(16.dp)) },
                        label = { Text(if (state.eqEnabled) state.eqPresetName else t("Equaliser")) },
                    )
                }
                item {
                    val speedStr = if (state.playbackSpeed == 1f) "1×"
                    else "${"%.2f".format(java.util.Locale.US, state.playbackSpeed).trimEnd('0').trimEnd('.')}×"
                    FilterChip(
                        selected = abs(state.playbackSpeed - 1f) > 0.01f,
                        onClick = onOpenSpeed,
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, Modifier.size(16.dp)) },
                        label = { Text(speedStr) },
                    )
                }
                item {
                    val sleepActive = state.sleepTimerMode != SleepTimerMode.OFF
                    val sleepLabel = when (state.sleepTimerMode) {
                        SleepTimerMode.OFF -> t("Sleep timer")
                        SleepTimerMode.TIMED -> formatTrackTime(state.sleepTimerRemainingMs)
                        SleepTimerMode.END_OF_TRACK -> t("End of track")
                        SleepTimerMode.END_OF_PLAYLIST -> t("End of playlist")
                    }
                    FilterChip(
                        selected = sleepActive,
                        onClick = onOpenSleep,
                        leadingIcon = { Icon(Icons.Rounded.Bedtime, null, Modifier.size(16.dp)) },
                        label = { Text(sleepLabel) },
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = onSavePlaylist,
                        leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(16.dp)) },
                        label = { Text(t("Save playlist")) },
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { FileIntents.open(context, track.file, chooser = true) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp)) },
                        label = { Text(t("Open with…")) },
                    )
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            artworkBlock(Modifier.fillMaxHeight(0.88f))
            controlsBlock(Modifier.weight(1f).verticalScroll(rememberScrollState()))
        }
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            artworkBlock(Modifier.fillMaxWidth(0.86f).widthIn(max = 340.dp))
            Spacer(Modifier.height(18.dp))
            controlsBlock(Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LyricsOverlay(
    state: AudioPlayerState,
    onSeek: (Long) -> Unit,
) {
    val lyrics = state.currentLyrics
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(top = 48.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            state.lyricsLoading -> {
                Text(t("Loading lyrics…"), color = Color.White.copy(alpha = 0.75f))
            }
            lyrics == null || lyrics.isEmpty -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Lyrics, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        t("No lyrics found"),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        t("Supports embedded lyrics tags and matching .lrc files."),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            lyrics.syncedLines.isNotEmpty() -> {
                val activeIdx = remember(state.positionMs, lyrics.syncedLines) {
                    var idx = 0
                    for (i in lyrics.syncedLines.indices) {
                        if (lyrics.syncedLines[i].timeMs <= state.positionMs + 150L) idx = i else break
                    }
                    idx
                }
                val listState = rememberLazyListState()
                LaunchedEffect(activeIdx) {
                    listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(lyrics.syncedLines) { idx, line ->
                        val active = idx == activeIdx
                        Text(
                            line.text,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.52f),
                            fontSize = if (active) 17.sp else 14.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeek(line.timeMs) }
                                .padding(vertical = 3.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
            else -> {
                Text(
                    lyrics.plainText.orEmpty(),
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
private fun PlaylistTab(
    vm: MainViewModel,
    state: AudioPlayerState,
    savedPlaylists: List<SavedPlaylist>,
    onSavePlaylist: () -> Unit,
    onRenamePlaylist: (SavedPlaylist) -> Unit,
    onDeletePlaylist: (SavedPlaylist) -> Unit,
    onPlaySaved: (SavedPlaylist) -> Unit,
    onQueueSaved: (SavedPlaylist) -> Unit,
) {
    val engine = vm.audioEngine
    val totalDurMs = remember(state.tracks) { state.tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "queue_header") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t("Current playlist"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val countLabel = t(if (state.tracks.size == 1) "1 track" else "${state.tracks.size} tracks")
                    Text(
                        if (totalDurMs > 0L) "$countLabel • ${formatTrackTime(totalDurMs)}" else countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.hasQueue) {
                    TextButton(onClick = onSavePlaylist) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("Save"))
                    }
                    IconButton(onClick = engine::clearQueue) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = t("Clear playlist"), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (state.tracks.isEmpty()) {
            item(key = "queue_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    Text(
                        t("Queue is empty. Use Play or Add to playlist on any album or track."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            itemsIndexed(state.tracks, key = { idx, tr -> "q_${idx}_${tr.file.absolutePath}" }) { idx, track ->
                val isCurrent = idx == state.currentIndex
                Surface(
                    onClick = { engine.jumpToTrack(idx) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            CategoryBadge(FileCategory.AUDIO, size = 40.dp)
                            if (track.coverThumb != null) {
                                AsyncImage(
                                    model = track.coverThumb,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                track.artist?.takeIf { it.isNotBlank() },
                                track.album.takeIf { it.isNotBlank() },
                                track.durationMs.takeIf { it > 0L }?.let { formatTrackTime(it) },
                            ).joinToString(" • ")
                            if (sub.isNotEmpty()) {
                                Text(
                                    sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (state.tracks.size > 1) {
                            IconButton(
                                onClick = { if (idx > 0) engine.moveTrack(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, t("Move up"), modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { if (idx < state.tracks.lastIndex) engine.moveTrack(idx, idx + 1) },
                                enabled = idx < state.tracks.lastIndex,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, t("Move down"), modifier = Modifier.size(16.dp))
                            }
                        }
                        IconButton(onClick = { engine.removeTrack(idx) }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = t("Remove"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Saved playlists section
        item(key = "saved_header") {
            Spacer(Modifier.height(14.dp))
            Text(
                t("Saved playlists"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        if (savedPlaylists.isEmpty()) {
            item(key = "saved_empty") {
                Text(
                    t("No saved playlists yet. Tap Save above to save the current queue as a portable .m3u8 file."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        } else {
            items(savedPlaylists, key = { "sp_${it.file.absolutePath}" }) { pl ->
                var menu by remember { mutableStateOf(false) }
                Surface(
                    onClick = { onPlaySaved(pl) },
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MaterialTheme.colorScheme.primary)
                            if (pl.coverThumb != null) {
                                AsyncImage(
                                    model = pl.coverThumb,
                                    contentDescription = pl.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                pl.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                t(if (pl.trackCount == 1) "1 track" else "${pl.trackCount} tracks"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onPlaySaved(pl) }) {
                            Icon(Icons.Rounded.PlayArrow, t("Play"), tint = MaterialTheme.colorScheme.primary)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreVert, t("More"))
                            }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(t("Add to playlist")) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                    onClick = { menu = false; onQueueSaved(pl) },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Rename")) },
                                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                    onClick = { menu = false; onRenamePlaylist(pl) },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Delete"), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; onDeletePlaylist(pl) },
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "pl_bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun EqualiserTab(
    state: AudioPlayerState,
    onToggleEq: (Boolean) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onPreampChange: (Float) -> Unit,
    onSelectPreset: (dev.daryl.folio.audio.EqPreset) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onSavePreset: () -> Unit,
    onResetFlat: () -> Unit,
    onToggleLimiter: (Boolean) -> Unit,
    onBalanceChange: (Float) -> Unit,
    onToggleMono: (Boolean) -> Unit,
    onToggleReplayGain: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
) {
    val allPresets = remember(state.eqCustomPresets) {
        EqPresets.BUILT_IN + state.eqCustomPresets
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Master EQ toggle + presets card
        Surface(
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            t("12-band graphic equaliser"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (state.eqEnabled) state.eqPresetName else t("Off"),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.eqEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.eqEnabled, onCheckedChange = onToggleEq)
                }

                // Preset chips row (built-in + custom saved presets)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allPresets, key = { "${it.builtIn}_${it.name}" }) { preset ->
                        val selected = state.eqPresetName.equals(preset.name, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(if (preset.builtIn) t(preset.name) else preset.name) },
                            trailingIcon = if (!preset.builtIn) {
                                {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = t("Delete"),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onDeleteCustomPreset(preset.name) },
                                    )
                                }
                            } else null,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onSavePreset,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Save preset"), style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = onResetFlat) {
                        Icon(Icons.Rounded.RestartAlt, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("Reset flat"))
                    }
                }
            }
        }

        // 12-band vertical graphic equaliser faders + live frequency response curve
        Surface(
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp,
            border = BorderStroke(
                1.dp,
                if (state.eqEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                val primary = MaterialTheme.colorScheme.primary
                val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                val trackBg = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                val activeColor = if (state.eqEnabled) primary else muted
                val gains = state.eqBandGainsDb

                // Top dB gain readouts
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0 until ThekaDspAudioProcessor.BAND_COUNT) {
                        val g = gains.getOrElse(i) { 0f }
                        val label = when {
                            g > 0.05f -> "+${if (g % 1f == 0f) g.toInt() else "%.1f".format(java.util.Locale.US, g)}"
                            g < -0.05f -> "${if (g % 1f == 0f) g.toInt() else "%.1f".format(java.util.Locale.US, g)}"
                            else -> "0"
                        }
                        Text(
                            label,
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center,
                            color = if (state.eqEnabled && abs(g) > 0.05f) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // 12 vertical faders with smooth response curve behind them
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(186.dp),
                ) {
                    // Background grid (+12 / 0 / -12 lines) + smooth frequency response curve
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val padV = 10.dp.toPx()
                        val usableH = (h - padV * 2f).coerceAtLeast(1f)
                        val midY = padV + usableH * 0.5f

                        // 0 dB centre reference line
                        drawLine(
                            color = trackBg,
                            start = Offset(0f, midY),
                            end = Offset(w, midY),
                            strokeWidth = 1.dp.toPx(),
                        )

                        // Smooth curve through all 12 band positions
                        val bandW = w / ThekaDspAudioProcessor.BAND_COUNT
                        val pts = List(ThekaDspAudioProcessor.BAND_COUNT) { idx ->
                            val norm = ((12f - gains.getOrElse(idx) { 0f }) / 24f).coerceIn(0f, 1f)
                            Offset(bandW * (idx + 0.5f), padV + norm * usableH)
                        }
                        val curvePath = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 0 until pts.lastIndex) {
                                val cX = (pts[i].x + pts[i + 1].x) * 0.5f
                                cubicTo(cX, pts[i].y, cX, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
                            }
                        }
                        drawPath(
                            path = curvePath,
                            color = activeColor.copy(alpha = 0.45f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // 12 interactive touch-draggable vertical sliders
                    Row(Modifier.fillMaxSize()) {
                        for (i in 0 until ThekaDspAudioProcessor.BAND_COUNT) {
                            val gain = gains.getOrElse(i) { 0f }
                            EqBandFader(
                                gainDb = gain,
                                activeColor = activeColor,
                                trackColor = trackBg,
                                onGainChange = { onBandChange(i, it) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Frequency labels
                Row(Modifier.fillMaxWidth()) {
                    ThekaDspAudioProcessor.BAND_LABELS.forEach { freq ->
                        Text(
                            freq,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    t("Drag any band (-12 to +12 dB) • Double-tap a band to reset to 0 dB"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }

        // Pre-amp & Anti-clipping Limiter card
        Surface(
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("Pre-amp"),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    val preStr = if (state.eqPreampDb > 0f) "+${"%.1f".format(java.util.Locale.US, state.eqPreampDb)} dB"
                    else "${"%.1f".format(java.util.Locale.US, state.eqPreampDb)} dB"
                    Text(
                        preStr,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onPreampChange(0f) },
                    )
                }
                Slider(
                    value = state.eqPreampDb,
                    onValueChange = onPreampChange,
                    valueRange = -12f..12f,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Anti-clipping limiter"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            t("Prevents distortion when boosting bass or treble"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.limiterEnabled, onCheckedChange = onToggleLimiter)
                }
            }
        }

        // Sound & Transitions: ReplayGain, Crossfade, Stereo Balance, Mono
        Surface(
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("ReplayGain normalisation"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            t("Balances loudness across tracks using ReplayGain tags"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.replayGainEnabled, onCheckedChange = onToggleReplayGain)
                }

                HorizontalDivider()

                Text(t("Crossfade"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0, 1, 2, 3, 5)) { sec ->
                        FilterChip(
                            selected = state.crossfadeSec == sec,
                            onClick = { onCrossfadeChange(sec) },
                            label = { Text(if (sec == 0) t("Gapless (0s)") else "${sec}s") },
                        )
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("Stereo balance"),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    val balText = when {
                        state.balance < -0.04f -> "L ${(abs(state.balance) * 100).toInt()}%"
                        state.balance > 0.04f -> "R ${(state.balance * 100).toInt()}%"
                        else -> t("Centre")
                    }
                    Text(
                        balText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onBalanceChange(0f) },
                    )
                }
                Slider(
                    value = state.balance,
                    onValueChange = onBalanceChange,
                    valueRange = -1f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Mono audio"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            t("Combine left and right channels (handy for a single earbud)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.mono, onCheckedChange = onToggleMono)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun EqBandFader(
    gainDb: Float,
    activeColor: Color,
    trackColor: Color,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableIntStateOf(1) }

    fun yToGain(y: Float): Float {
        val pad = heightPx * 0.06f
        val usable = (heightPx - pad * 2f).coerceAtLeast(1f)
        val norm = ((y - pad) / usable).coerceIn(0f, 1f)
        return (12f - norm * 24f).coerceIn(-12f, 12f)
    }

    Box(
        modifier
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onGainChange(0f) },
                    onTap = { pos -> onGainChange(yToGain(pos.y)) },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    onGainChange(yToGain(change.position.y))
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val padV = 10.dp.toPx()
            val usableH = (size.height - padV * 2f).coerceAtLeast(1f)
            val cx = size.width * 0.5f
            val midY = padV + usableH * 0.5f
            val trackW = 3.dp.toPx()
            val norm = ((12f - gainDb) / 24f).coerceIn(0f, 1f)
            val thumbY = padV + norm * usableH

            // Background vertical track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(cx - trackW * 0.5f, padV),
                size = Size(trackW, usableH),
                cornerRadius = CornerRadius(trackW, trackW),
            )
            // Filled portion between 0 dB and current value
            val topFill = minOf(midY, thumbY)
            val botFill = maxOf(midY, thumbY)
            if (botFill - topFill > 0.5f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(cx - trackW * 0.5f, topFill),
                    size = Size(trackW, botFill - topFill),
                    cornerRadius = CornerRadius(trackW, trackW),
                )
            }
            // Thumb dot
            drawCircle(
                color = activeColor,
                radius = 6.dp.toPx(),
                center = Offset(cx, thumbY),
            )
        }
    }
}

@Composable
private fun SpeedPickerDialog(
    currentSpeed: Float,
    onPick: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Speed, null) },
        title = { Text(t("Playback speed")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                speeds.forEach { spd ->
                    val selected = abs(spd - currentSpeed) < 0.02f
                    Surface(
                        onClick = { onPick(spd) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "${"%.2f".format(java.util.Locale.US, spd).trimEnd('0').trimEnd('.')}×" +
                                if (spd == 1.0f) " (${t("Normal")})" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Close")) } },
    )
}

@Composable
private fun SleepTimerDialog(
    currentMode: SleepTimerMode,
    remainingMs: Long,
    onPickMinutes: (Int) -> Unit,
    onEndOfTrack: () -> Unit,
    onEndOfPlaylist: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, null) },
        title = { Text(t("Sleep timer")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentMode == SleepTimerMode.TIMED && remainingMs > 0L) {
                    Text(
                        "${t("Remaining")}: ${formatTrackTime(remainingMs)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                listOf(15, 30, 45, 60).forEach { mins ->
                    Surface(
                        onClick = { onPickMinutes(mins) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "$mins ${t("minutes")}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Surface(
                    onClick = onEndOfTrack,
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentMode == SleepTimerMode.END_OF_TRACK) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        t("End of current track"),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                Surface(
                    onClick = onEndOfPlaylist,
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentMode == SleepTimerMode.END_OF_PLAYLIST) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        t("End of playlist"),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (currentMode != SleepTimerMode.OFF) {
                TextButton(onClick = onCancelTimer) {
                    Text(t("Turn off"), color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) { Text(t("Close")) }
        },
    )
}

@Composable
private fun TrackDetailsDialog(
    track: dev.daryl.folio.audio.AudioQueueTrack,
    onDismiss: () -> Unit,
) {
    val info = track.techInfo
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, null) },
        title = { Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            ) {
                @Composable
                fun row(label: String, value: String) {
                    Column {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                track.artist?.takeIf { it.isNotBlank() }?.let { row(t("Artist"), it) }
                track.album.takeIf { it.isNotBlank() }?.let { row(t("Album"), it) }
                info?.formatBadge()?.takeIf { it.isNotBlank() }?.let { row(t("Format"), it) }
                info?.channels?.takeIf { it > 0 }?.let { ch ->
                    row(t("Channels"), if (ch == 1) "Mono" else if (ch == 2) "Stereo" else "$ch ch")
                }
                val rg = info?.replayGainTrackDb ?: info?.replayGainAlbumDb
                if (rg != null) {
                    row("ReplayGain", "${if (rg > 0f) "+" else ""}${"%.2f".format(java.util.Locale.US, rg)} dB")
                }
                row(t("File"), track.file.name)
                row(t("Location"), track.file.parent ?: "/")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Close")) } },
    )
}
