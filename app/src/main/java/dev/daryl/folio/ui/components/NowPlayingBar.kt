package dev.daryl.folio.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.daryl.folio.audio.AudioPlayerState
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.ui.NowPlayingState
import dev.daryl.folio.ui.t
import kotlinx.coroutines.delay

/**
 * Movable mini Now Playing bar backed by Theka's built-in Media3 audio engine.
 * Supports drag-anywhere positioning, scrub-to-seek directly on the progress bar,
 * inline transport controls, and 1-tap maximise into [AudioPlayerScreen].
 */
@Composable
fun BuiltInNowPlayingBar(
    state: AudioPlayerState,
    onMaximise: () -> Unit,
    onOpenQueue: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
    onDragBy: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeTrack = state.activeTrack ?: return
    var isDragging by remember { mutableStateOf(false) }
    var barWidthPx by remember { mutableIntStateOf(1) }

    val durationMs = state.durationMs.takeIf { it > 0L } ?: activeTrack.durationMs
    val rawFraction = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 160),
        label = "builtInTrackProgress",
    )

    val subtitle = when {
        state.isPlaying -> activeTrack.artist?.takeIf { it.isNotBlank() }
            ?: activeTrack.album.takeIf { it.isNotBlank() }
            ?: t("Playing")
        state.positionMs == 0L && !state.isStopped -> {
            val countLabel = t(if (state.tracks.size == 1) "1 track" else "${state.tracks.size} tracks")
            val alb = activeTrack.album.takeIf { it.isNotBlank() }
            if (alb != null) "${t("Queued")} • $alb" else "${t("Queued")} • $countLabel"
        }
        else -> {
            val alb = activeTrack.album.takeIf { it.isNotBlank() } ?: activeTrack.artist?.takeIf { it.isNotBlank() }
            if (alb != null) "${t("Paused")} • $alb" else t("Paused")
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (isDragging) 10.dp else 6.dp,
        shadowElevation = if (isDragging) 16.dp else 8.dp,
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        onDragEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragEnd()
                    },
                ) { change, dragAmount ->
                    change.consume()
                    onDragBy(dragAmount.x, dragAmount.y)
                }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 7.dp),
        ) {
            // Subtle drag handle indicating the bar can be moved anywhere on screen
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, bottom = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                        ),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tap artwork/title area to maximise into full AudioPlayerScreen
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onMaximise)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        CategoryBadge(FileCategory.AUDIO, size = 42.dp)
                        if (activeTrack.coverThumb != null) {
                            AsyncImage(
                                model = activeTrack.coverThumb,
                                contentDescription = activeTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeTrack.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EqualizerBars(playing = state.isPlaying)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isPlaying) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (state.tracks.size > 1) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = t("Previous"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = t(if (state.isPlaying) "Pause" else "Play"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (state.tracks.size > 1) {
                    IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = t("Next"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = t("Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            // Scrubbable track progress bar + timestamps + tappable playlist pill
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 6.dp, top = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    formatTrackTime(state.positionMs),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(16.dp)
                        .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
                        .pointerInput(durationMs) {
                            detectTapGestures { offset ->
                                if (durationMs > 0L) {
                                    val frac = (offset.x / barWidthPx.toFloat()).coerceIn(0f, 1f)
                                    onSeekTo((frac * durationMs).toLong())
                                }
                            }
                        }
                        .pointerInput(durationMs) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (durationMs > 0L) {
                                    val frac = (change.position.x / barWidthPx.toFloat()).coerceIn(0f, 1f)
                                    onSeekTo((frac * durationMs).toLong())
                                }
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    ) {
                        if (animatedFraction > 0f) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedFraction)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isPlaying) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    ),
                            )
                        }
                    }
                }
                Text(
                    if (durationMs > 0L) formatTrackTime(durationMs) else "--:--",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                val posLabel = if (state.tracks.size > 1) {
                    "${(state.currentIndex + 1).coerceIn(1, state.tracks.size)}/${state.tracks.size}"
                } else "1"
                Surface(
                    onClick = onOpenQueue,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = t("Playlist"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            posLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingBar(
    state: NowPlayingState,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlayTrackIndex: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onDismiss: () -> Unit,
    onDragBy: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    val activeTrack = state.tracks.getOrNull(state.currentTrackIndex)
    val durationMs = state.trackDurationMs.takeIf { it > 0L } ?: activeTrack?.durationMs ?: 0L
    var displayPositionMs by remember(
        state.currentTrackIndex,
        state.trackPositionMs,
        state.positionAnchorElapsedMs,
        state.isPlaying,
        durationMs,
    ) {
        val initial = if (state.isPlaying && state.positionAnchorElapsedMs > 0L) {
            state.trackPositionMs + (SystemClock.uptimeMillis() - state.positionAnchorElapsedMs).coerceAtLeast(0L)
        } else {
            state.trackPositionMs
        }
        mutableLongStateOf(if (durationMs > 0L) initial.coerceIn(0L, durationMs) else initial.coerceAtLeast(0L))
    }

    LaunchedEffect(
        state.isPlaying,
        state.hasLaunchedPlayer,
        state.trackPositionMs,
        state.positionAnchorElapsedMs,
        durationMs,
        state.currentTrackIndex,
    ) {
        if (!state.isPlaying || !state.hasLaunchedPlayer) {
            displayPositionMs = if (durationMs > 0L) state.trackPositionMs.coerceIn(0L, durationMs)
            else state.trackPositionMs.coerceAtLeast(0L)
            return@LaunchedEffect
        }
        while (true) {
            val now = SystemClock.uptimeMillis()
            val elapsed = state.trackPositionMs + (now - state.positionAnchorElapsedMs).coerceAtLeast(0L)
            displayPositionMs = if (durationMs > 0L) elapsed.coerceIn(0L, durationMs) else elapsed.coerceAtLeast(0L)
            delay(250L)
        }
    }

    val rawFraction = if (durationMs > 0L) {
        (displayPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 220),
        label = "trackProgress",
    )

    val primaryTitle = state.currentTrackTitle?.takeIf { it.isNotBlank() } ?: state.title
    val albumLabel = state.currentAlbum?.takeIf { it.isNotBlank() } ?: state.title
    val subtitle = when {
        !state.hasLaunchedPlayer -> {
            val countLabel = t(if (state.trackCount == 1) "1 track" else "${state.trackCount} tracks")
            "${t("Queued")} • $albumLabel • $countLabel"
        }
        state.trackCount > 1 -> {
            if (state.isPlaying) albumLabel
            else "${t("Paused")} • $albumLabel"
        }
        else -> {
            val artist = state.currentArtist?.takeIf { it.isNotBlank() }
            when {
                state.isPlaying && artist != null -> artist
                state.isPlaying -> t("Playing")
                artist != null -> "${t("Paused")} • $artist"
                else -> t("Paused")
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (isDragging) 10.dp else 6.dp,
        shadowElevation = if (isDragging) 16.dp else 8.dp,
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        onDragEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragEnd()
                    },
                ) { change, dragAmount ->
                    change.consume()
                    onDragBy(dragAmount.x, dragAmount.y)
                }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 7.dp),
        ) {
            // Subtle drag handle indicating the bar can be moved anywhere on screen
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, bottom = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                        ),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tappable artwork + track/album area opens the external player (or starts queued playlist)
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenPlayer)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        CategoryBadge(FileCategory.AUDIO, size = 42.dp)
                        if (state.coverThumb != null) {
                            AsyncImage(
                                model = state.coverThumb,
                                contentDescription = primaryTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            primaryTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EqualizerBars(playing = state.isPlaying && state.hasLaunchedPlayer)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isPlaying && state.hasLaunchedPlayer) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (state.trackCount > 1) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = t("Previous"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (state.isPlaying && state.hasLaunchedPlayer) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = t(if (state.isPlaying && state.hasLaunchedPlayer) "Pause" else "Play"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (state.trackCount > 1) {
                    IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = t("Next"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = t("Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            // Track progress bar + elapsed/duration timestamps + compact tappable playlist queue pill
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 6.dp, top = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    formatTrackTime(displayPositionMs),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                ) {
                    if (animatedFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedFraction)
                                .clip(CircleShape)
                                .background(
                                    if (state.isPlaying && state.hasLaunchedPlayer) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                ),
                        )
                    }
                }
                Text(
                    if (durationMs > 0L) formatTrackTime(durationMs) else "--:--",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                val posLabel = if (state.trackCount > 1) {
                    "${(state.currentTrackIndex + 1).coerceIn(1, state.trackCount)}/${state.trackCount}"
                } else "1"
                val hasPendingQueue = state.hasLaunchedPlayer && state.launchedBatchEnd < state.tracks.size
                Surface(
                    onClick = { showPlaylistSheet = true },
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasPendingQueue || !state.hasLaunchedPlayer) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ) {
                    Row(
                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = t("Playlist"),
                            tint = if (hasPendingQueue || !state.hasLaunchedPlayer) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            posLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (hasPendingQueue || !state.hasLaunchedPlayer) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (showPlaylistSheet) {
        PlaylistSheet(
            state = state,
            onPlayIndex = { idx ->
                onPlayTrackIndex(idx)
                showPlaylistSheet = false
            },
            onRemoveIndex = onRemoveTrack,
            onOpenPlayer = {
                showPlaylistSheet = false
                onOpenPlayer()
            },
            onClear = {
                showPlaylistSheet = false
                onDismiss()
            },
            onDismiss = { showPlaylistSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistSheet(
    state: NowPlayingState,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val totalDurMs = remember(state.tracks) { state.tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val countLabel = t(if (state.tracks.size == 1) "1 track" else "${state.tracks.size} tracks")
    val headerSub = if (totalDurMs > 0L) "$countLabel • ${formatTrackTime(totalDurMs)}" else countLabel
    val showQueuedDivider = state.hasLaunchedPlayer &&
        state.launchedBatchEnd in 1 until state.tracks.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.navigationBarsPadding().fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t("Playlist"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        headerSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = if (state.hasLaunchedPlayer) onOpenPlayer else ({ onPlayIndex(state.currentTrackIndex) }),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        if (state.hasLaunchedPlayer) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        t(if (state.hasLaunchedPlayer) "Open player" else "Play"),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onClear) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = t("Clear playlist"),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            HorizontalDivider(Modifier.padding(top = 6.dp))

            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                itemsIndexed(state.tracks, key = { idx, track -> "${idx}_${track.file.absolutePath}" }) { idx, track ->
                    if (showQueuedDivider && idx == state.launchedBatchEnd) {
                        Text(
                            t("Queued next"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                        )
                    }
                    val isCurrent = idx == state.currentTrackIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface,
                            )
                            .clickable { onPlayIndex(idx) }
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            CategoryBadge(FileCategory.AUDIO, size = 38.dp)
                            if (track.coverThumb != null) {
                                AsyncImage(
                                    model = track.coverThumb,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCurrent && state.hasLaunchedPlayer) {
                                    EqualizerBars(playing = state.isPlaying)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val sub = listOfNotNull(
                                track.album.takeIf { it.isNotBlank() },
                                track.artist?.takeIf { it.isNotBlank() },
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
                        if (track.durationMs > 0L) {
                            Text(
                                formatTrackTime(track.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(30.dp)) {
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
    }
}

fun formatTrackTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}

@Composable
private fun EqualizerBars(playing: Boolean) {
    val color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    if (!playing) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.height(10.dp),
        ) {
            listOf(4.dp, 7.dp, 5.dp).forEach { h ->
                Box(
                    Modifier
                        .width(2.5.dp)
                        .height(h)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(color),
                )
            }
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "eqBars")
    val b1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq1",
    )
    val b2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "eq2",
    )
    val b3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "eq3",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(11.dp),
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .height((11f * frac).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color),
            )
        }
    }
}
