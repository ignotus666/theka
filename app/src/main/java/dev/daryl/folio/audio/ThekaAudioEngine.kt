package dev.daryl.folio.audio

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

enum class AudioRepeatMode { OFF, ALL, ONE }
enum class SleepTimerMode { OFF, TIMED, END_OF_TRACK, END_OF_PLAYLIST }

data class AudioQueueTrack(
    val file: File,
    val title: String,
    val album: String = "",
    val artist: String? = null,
    val durationMs: Long = 0L,
    val coverThumb: LocalThumb? = null,
    val techInfo: AudioTechnicalInfo? = null,
)

data class AudioPlayerState(
    val tracks: List<AudioQueueTrack> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isStopped: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val crossfadeSec: Int = 0,
    val replayGainEnabled: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqBandGainsDb: List<Float> = List(ThekaDspAudioProcessor.BAND_COUNT) { 0f },
    val eqPreampDb: Float = 0f,
    val eqPresetName: String = "Flat",
    val eqCustomPresets: List<EqPreset> = emptyList(),
    val limiterEnabled: Boolean = true,
    val balance: Float = 0f,
    val mono: Boolean = false,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val currentLyrics: TrackLyrics? = null,
    val lyricsLoading: Boolean = false,
) {
    val activeTrack: AudioQueueTrack? get() = tracks.getOrNull(currentIndex)
    val hasQueue: Boolean get() = tracks.isNotEmpty()
}

/**
 * Application-scoped Media3 ExoPlayer audio engine shared directly by the UI and
 * [ThekaPlaybackService]. Owns the custom 12-band DSP [ThekaDspAudioProcessor],
 * gapless queue, ReplayGain, crossfade/sleep-timer volume envelope, lyrics loading,
 * and session persistence.
 */
@OptIn(UnstableApi::class)
class ThekaAudioEngine private constructor(private val app: Application) {

    companion object {
        @Volatile
        private var instance: ThekaAudioEngine? = null

        fun get(context: Context): ThekaAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: ThekaAudioEngine(context.applicationContext as Application).also { instance = it }
            }
        }
    }

    private val settings = Settings(app)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val dspProcessor = ThekaDspAudioProcessor()

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    val player: ExoPlayer

    private var tickerJob: Job? = null
    private var lyricsJob: Job? = null
    private var enrichJob: Job? = null
    private var artworkJob: Job? = null
    private var sleepEndAtMs: Long = 0L
    private var lastLoadedLyricsPath: String? = null
    private var lastArtworkKey: String? = null
    private var cachedArtworkBytes: ByteArray? = null

    init {
        val renderersFactory = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink {
                // Keep float output & AudioTrack playback params OFF so Media3 ALWAYS routes all
                // formats (including 24-bit FLAC / float PCM) through our audioProcessorChain:
                // ToInt16PcmAudioProcessor -> ThekaDspAudioProcessor -> SonicAudioProcessor (speed).
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(dspProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(false)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(app, renderersFactory)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        // Apply persisted playback & DSP preferences
        val s = _state.value
        player.shuffleModeEnabled = s.shuffleEnabled
        player.repeatMode = toExoRepeat(s.repeatMode)
        player.playbackParameters = PlaybackParameters(s.playbackSpeed)
        pushDspConfig(s)

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update {
                    it.copy(
                        isPlaying = isPlaying,
                        isStopped = if (isPlaying) false else it.isStopped,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveDurationMs(it.activeTrack),
                    )
                }
                if (isPlaying) {
                    ThekaPlaybackService.ensureStarted(app)
                    startTicker()
                } else {
                    stopTicker()
                    persistSession()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val cur = _state.value
                // Handle "End of track" sleep timer cleanly when natural track transition fires
                if (cur.sleepTimerMode == SleepTimerMode.END_OF_TRACK &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    player.pause()
                    player.volume = 1f
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            sleepTimerMode = SleepTimerMode.OFF,
                            sleepTimerRemainingMs = 0L,
                        )
                    }
                    persistSession()
                    return
                }

                val idx = player.currentMediaItemIndex.coerceIn(0, (cur.tracks.size - 1).coerceAtLeast(0))
                val active = cur.tracks.getOrNull(idx)
                _state.update {
                    it.copy(
                        currentIndex = idx,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveDurationMs(active),
                    )
                }
                if (active != null) {
                    applyReplayGainFor(active)
                    loadLyricsFor(active)
                    updateNotificationArtwork(idx, active)
                }
                persistSession()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val cur = _state.value
                if (playbackState == Player.STATE_ENDED) {
                    player.volume = 1f
                    val clearedSleep = if (cur.sleepTimerMode == SleepTimerMode.END_OF_TRACK ||
                        cur.sleepTimerMode == SleepTimerMode.END_OF_PLAYLIST
                    ) SleepTimerMode.OFF else cur.sleepTimerMode
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = it.durationMs,
                            sleepTimerMode = clearedSleep,
                            sleepTimerRemainingMs = if (clearedSleep == SleepTimerMode.OFF) 0L else it.sleepTimerRemainingMs,
                        )
                    }
                    persistSession()
                } else if (playbackState == Player.STATE_READY) {
                    _state.update {
                        it.copy(
                            durationMs = resolveDurationMs(it.activeTrack),
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                        )
                    }
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                settings.audioShuffle = shuffleModeEnabled
                _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val mapped = fromExoRepeat(repeatMode)
                settings.audioRepeatMode = mapped.name
                _state.update { it.copy(repeatMode = mapped) }
            }
        })
    }

    private fun loadInitialState(): AudioPlayerState {
        val repeat = runCatching { AudioRepeatMode.valueOf(settings.audioRepeatMode) }
            .getOrDefault(AudioRepeatMode.OFF)
        val customPresets = EqPresets.deserializeCustomPresets(settings.eqCustomPresets)
        return AudioPlayerState(
            shuffleEnabled = settings.audioShuffle,
            repeatMode = repeat,
            playbackSpeed = settings.audioPlaybackSpeed,
            crossfadeSec = settings.audioCrossfadeSec,
            replayGainEnabled = settings.audioReplayGain,
            eqEnabled = settings.eqEnabled,
            eqBandGainsDb = settings.eqBandGainsDb,
            eqPreampDb = settings.eqPreampDb,
            eqPresetName = settings.eqPresetName,
            eqCustomPresets = customPresets,
            limiterEnabled = settings.eqLimiterEnabled,
            balance = settings.audioBalance,
            mono = settings.audioMono,
        )
    }

    private fun toExoRepeat(mode: AudioRepeatMode): Int = when (mode) {
        AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
        AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun fromExoRepeat(mode: Int): AudioRepeatMode = when (mode) {
        Player.REPEAT_MODE_ONE -> AudioRepeatMode.ONE
        Player.REPEAT_MODE_ALL -> AudioRepeatMode.ALL
        else -> AudioRepeatMode.OFF
    }

    private fun resolveDurationMs(active: AudioQueueTrack?): Long {
        val exoDur = player.duration
        if (exoDur != C.TIME_UNSET && exoDur > 0L) return exoDur
        return active?.durationMs?.takeIf { it > 0L } ?: active?.techInfo?.durationMs ?: 0L
    }

    private fun buildMediaItem(track: AudioQueueTrack, artworkBytes: ByteArray? = null): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album.takeIf { it.isNotBlank() })
            .apply {
                if (artworkBytes != null) {
                    setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(track.file.absolutePath)
            .setUri(Uri.fromFile(track.file))
            .setMediaMetadata(meta)
            .build()
    }

    // ---- Queue & Transport ----------------------------------------------------------------

    fun playTracks(
        tracks: List<AudioQueueTrack>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        if (tracks.isEmpty()) return
        mainHandler.post {
            val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
            player.volume = 1f
            player.setMediaItems(tracks.map { buildMediaItem(it) }, safeIdx, startPositionMs.coerceAtLeast(0L))
            player.prepare()
            if (autoPlay) {
                ThekaPlaybackService.ensureStarted(app)
                player.play()
            } else {
                player.pause()
            }
            val active = tracks[safeIdx]
            _state.update {
                it.copy(
                    tracks = tracks,
                    currentIndex = safeIdx,
                    isPlaying = autoPlay,
                    isStopped = false,
                    positionMs = startPositionMs.coerceAtLeast(0L),
                    durationMs = active.durationMs,
                    currentLyrics = null,
                )
            }
            lastLoadedLyricsPath = null
            applyReplayGainFor(active)
            loadLyricsFor(active)
            updateNotificationArtwork(safeIdx, active)
            enrichTracksAsync(tracks)
            persistSession()
        }
    }

    fun addToQueueEnd(newTracks: List<AudioQueueTrack>) {
        if (newTracks.isEmpty()) return
        mainHandler.post {
            val cur = _state.value
            if (cur.tracks.isEmpty()) {
                playTracks(newTracks, startIndex = 0, startPositionMs = 0L, autoPlay = false)
                return@post
            }
            player.addMediaItems(newTracks.map { buildMediaItem(it) })
            val merged = cur.tracks + newTracks
            _state.update { it.copy(tracks = merged) }
            enrichTracksAsync(newTracks)
            persistSession()
        }
    }

    fun playNext(newTracks: List<AudioQueueTrack>) {
        if (newTracks.isEmpty()) return
        mainHandler.post {
            val cur = _state.value
            if (cur.tracks.isEmpty()) {
                playTracks(newTracks, startIndex = 0, startPositionMs = 0L, autoPlay = true)
                return@post
            }
            val insertAt = (cur.currentIndex + 1).coerceIn(0, cur.tracks.size)
            player.addMediaItems(insertAt, newTracks.map { buildMediaItem(it) })
            val merged = cur.tracks.toMutableList().apply { addAll(insertAt, newTracks) }
            _state.update { it.copy(tracks = merged) }
            enrichTracksAsync(newTracks)
            persistSession()
        }
    }

    fun togglePlayPause() {
        mainHandler.post {
            if (_state.value.tracks.isEmpty()) return@post
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0, 0L)
                } else if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.volume = 1f
                ThekaPlaybackService.ensureStarted(app)
                player.play()
            }
        }
    }

    fun stopPlayback() {
        mainHandler.post {
            player.pause()
            player.seekTo(0L)
            player.volume = 1f
            stopTicker()
            cancelSleepTimer()
            _state.update { it.copy(isPlaying = false, isStopped = true, positionMs = 0L) }
            persistSession()
            ThekaPlaybackService.stopForegroundIfIdle(app)
        }
    }

    fun skipPrevious() {
        mainHandler.post {
            if (_state.value.tracks.isEmpty()) return@post
            player.volume = 1f
            if (player.currentPosition > 3_000L) {
                player.seekTo(0L)
                _state.update { it.copy(positionMs = 0L) }
            } else if (player.hasPreviousMediaItem()) {
                player.seekToPreviousMediaItem()
            } else {
                player.seekTo(0L)
                _state.update { it.copy(positionMs = 0L) }
            }
        }
    }

    fun skipNext() {
        mainHandler.post {
            if (_state.value.tracks.isEmpty()) return@post
            player.volume = 1f
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
            } else if (_state.value.repeatMode == AudioRepeatMode.ALL) {
                player.seekTo(0, 0L)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainHandler.post {
            val dur = resolveDurationMs(_state.value.activeTrack)
            val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            player.seekTo(clamped)
            _state.update { it.copy(positionMs = clamped) }
        }
    }

    fun seekBy(deltaMs: Long) {
        mainHandler.post {
            seekTo(player.currentPosition + deltaMs)
        }
    }

    fun jumpToTrack(index: Int) {
        mainHandler.post {
            val tracks = _state.value.tracks
            if (index !in tracks.indices) return@post
            player.volume = 1f
            player.seekTo(index, 0L)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            ThekaPlaybackService.ensureStarted(app)
            player.play()
            val target = tracks[index]
            _state.update {
                it.copy(
                    currentIndex = index,
                    positionMs = 0L,
                    durationMs = target.durationMs,
                    isPlaying = true,
                    isStopped = false,
                )
            }
            applyReplayGainFor(target)
            loadLyricsFor(target)
            updateNotificationArtwork(index, target)
            persistSession()
        }
    }

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        mainHandler.post {
            val tracks = _state.value.tracks
            if (fromIndex !in tracks.indices || toIndex !in tracks.indices || fromIndex == toIndex) return@post
            player.moveMediaItem(fromIndex, toIndex)
            val reordered = tracks.toMutableList().apply {
                val item = removeAt(fromIndex)
                add(toIndex, item)
            }
            val newCurrent = player.currentMediaItemIndex.coerceIn(0, reordered.lastIndex)
            _state.update { it.copy(tracks = reordered, currentIndex = newCurrent) }
            persistSession()
        }
    }

    fun removeTrack(index: Int) {
        mainHandler.post {
            val tracks = _state.value.tracks
            if (index !in tracks.indices) return@post
            if (tracks.size == 1) {
                clearQueue()
                return@post
            }
            player.removeMediaItem(index)
            val updated = tracks.toMutableList().apply { removeAt(index) }
            val newCurrent = player.currentMediaItemIndex.coerceIn(0, updated.lastIndex)
            val active = updated[newCurrent]
            _state.update {
                it.copy(
                    tracks = updated,
                    currentIndex = newCurrent,
                    durationMs = resolveDurationMs(active),
                )
            }
            applyReplayGainFor(active)
            loadLyricsFor(active)
            persistSession()
        }
    }

    fun clearQueue() {
        mainHandler.post {
            player.stop()
            player.clearMediaItems()
            player.volume = 1f
            stopTicker()
            cancelSleepTimer()
            lastLoadedLyricsPath = null
            _state.update {
                it.copy(
                    tracks = emptyList(),
                    currentIndex = 0,
                    isPlaying = false,
                    isStopped = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    currentLyrics = null,
                )
            }
            ThekaPlaybackService.stopForegroundIfIdle(app)
        }
    }

    // ---- Modes, Speed, Crossfade, Sleep Timer ---------------------------------------------

    fun toggleShuffle() {
        mainHandler.post {
            player.shuffleModeEnabled = !player.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() {
        mainHandler.post {
            val next = when (_state.value.repeatMode) {
                AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                AudioRepeatMode.ONE -> AudioRepeatMode.OFF
            }
            player.repeatMode = toExoRepeat(next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mainHandler.post {
            settings.audioPlaybackSpeed = clamped
            player.playbackParameters = PlaybackParameters(clamped)
            _state.update { it.copy(playbackSpeed = clamped) }
        }
    }

    fun setCrossfadeSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 5)
        settings.audioCrossfadeSec = clamped
        _state.update { it.copy(crossfadeSec = clamped) }
        if (clamped == 0) {
            mainHandler.post { player.volume = 1f }
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        val durMs = minutes * 60_000L
        sleepEndAtMs = System.currentTimeMillis() + durMs
        _state.update {
            it.copy(sleepTimerMode = SleepTimerMode.TIMED, sleepTimerRemainingMs = durMs)
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepEndAtMs = 0L
        _state.update {
            it.copy(sleepTimerMode = SleepTimerMode.END_OF_TRACK, sleepTimerRemainingMs = 0L)
        }
    }

    fun setSleepTimerEndOfPlaylist() {
        sleepEndAtMs = 0L
        _state.update {
            it.copy(sleepTimerMode = SleepTimerMode.END_OF_PLAYLIST, sleepTimerRemainingMs = 0L)
        }
    }

    fun cancelSleepTimer() {
        sleepEndAtMs = 0L
        mainHandler.post { player.volume = 1f }
        _state.update {
            it.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerRemainingMs = 0L)
        }
    }

    // ---- 12-Band EQ & DSP Controls --------------------------------------------------------

    fun setEqEnabled(enabled: Boolean) {
        settings.eqEnabled = enabled
        _state.update { it.copy(eqEnabled = enabled) }
        pushDspConfig(_state.value)
    }

    fun setEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until ThekaDspAudioProcessor.BAND_COUNT) return
        val clamped = (kotlin.math.round(gainDb.coerceIn(-12f, 12f) * 2f) / 2f)
        val updated = _state.value.eqBandGainsDb.toMutableList().apply { this[bandIndex] = clamped }
        settings.eqBandGainsDb = updated
        settings.eqPresetName = "Custom"
        _state.update { it.copy(eqBandGainsDb = updated, eqPresetName = "Custom", eqEnabled = true) }
        settings.eqEnabled = true
        pushDspConfig(_state.value)
    }

    fun setEqPreamp(db: Float) {
        val clamped = (kotlin.math.round(db.coerceIn(-12f, 12f) * 2f) / 2f)
        settings.eqPreampDb = clamped
        _state.update { it.copy(eqPreampDb = clamped) }
        pushDspConfig(_state.value)
    }

    fun applyEqPreset(preset: EqPreset) {
        val bands = preset.bandsDb.take(ThekaDspAudioProcessor.BAND_COUNT)
        if (bands.size != ThekaDspAudioProcessor.BAND_COUNT) return
        settings.eqBandGainsDb = bands
        settings.eqPreampDb = preset.preampDb
        settings.eqPresetName = preset.name
        settings.eqEnabled = true
        _state.update {
            it.copy(
                eqBandGainsDb = bands,
                eqPreampDb = preset.preampDb,
                eqPresetName = preset.name,
                eqEnabled = true,
            )
        }
        pushDspConfig(_state.value)
    }

    fun resetEqFlat() {
        applyEqPreset(EqPresets.BUILT_IN.first())
    }

    fun saveCustomEqPreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val cur = _state.value
        val preset = EqPreset(
            name = clean,
            bandsDb = cur.eqBandGainsDb.toList(),
            preampDb = cur.eqPreampDb,
            builtIn = false,
        )
        val updated = cur.eqCustomPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + preset
        settings.eqCustomPresets = EqPresets.serializeCustomPresets(updated)
        settings.eqPresetName = clean
        _state.update { it.copy(eqCustomPresets = updated, eqPresetName = clean) }
    }

    fun deleteCustomEqPreset(name: String) {
        val cur = _state.value
        val updated = cur.eqCustomPresets.filterNot { it.name.equals(name, ignoreCase = true) }
        settings.eqCustomPresets = EqPresets.serializeCustomPresets(updated)
        val nextName = if (cur.eqPresetName.equals(name, ignoreCase = true)) "Custom" else cur.eqPresetName
        settings.eqPresetName = nextName
        _state.update { it.copy(eqCustomPresets = updated, eqPresetName = nextName) }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        settings.eqLimiterEnabled = enabled
        _state.update { it.copy(limiterEnabled = enabled) }
        pushDspConfig(_state.value)
    }

    fun setBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f).let { if (kotlin.math.abs(it) < 0.04f) 0f else it }
        settings.audioBalance = clamped
        _state.update { it.copy(balance = clamped) }
        pushDspConfig(_state.value)
    }

    fun setMono(mono: Boolean) {
        settings.audioMono = mono
        _state.update { it.copy(mono = mono) }
        pushDspConfig(_state.value)
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        settings.audioReplayGain = enabled
        _state.update { it.copy(replayGainEnabled = enabled) }
        pushDspConfig(_state.value)
    }

    private fun pushDspConfig(s: AudioPlayerState) {
        val activeInfo = s.activeTrack?.techInfo
        val rgDb = if (s.replayGainEnabled) {
            activeInfo?.replayGainTrackDb ?: activeInfo?.replayGainAlbumDb ?: 0f
        } else 0f
        dspProcessor.updateConfig(
            ThekaDspAudioProcessor.DspConfig(
                eqEnabled = s.eqEnabled,
                bandGainsDb = s.eqBandGainsDb.toFloatArray(),
                preampDb = s.eqPreampDb,
                replayGainDb = rgDb,
                balance = s.balance,
                mono = s.mono,
                limiterEnabled = s.limiterEnabled,
            ),
        )
    }

    private fun applyReplayGainFor(track: AudioQueueTrack) {
        pushDspConfig(_state.value)
        if (track.techInfo == null) {
            scope.launch {
                val info = withContext(Dispatchers.IO) { AudioMetadataReader.readInfo(track.file) }
                _state.update { st ->
                    val updated = st.tracks.map { t ->
                        if (t.file.absolutePath == track.file.absolutePath) {
                            t.copy(
                                title = info.title ?: t.title,
                                artist = info.artist ?: t.artist,
                                album = info.album ?: t.album,
                                durationMs = info.durationMs.takeIf { it > 0L } ?: t.durationMs,
                                techInfo = info,
                            )
                        } else t
                    }
                    st.copy(tracks = updated)
                }
                pushDspConfig(_state.value)
            }
        }
    }

    // ---- Background Metadata, Lyrics, Artwork & Session Persistence -----------------------

    private fun enrichTracksAsync(targets: List<AudioQueueTrack>) {
        if (targets.isEmpty()) return
        enrichJob?.cancel()
        enrichJob = scope.launch {
            val infoByPath = withContext(Dispatchers.IO) {
                val map = HashMap<String, AudioTechnicalInfo>(targets.size)
                for (t in targets) {
                    map[t.file.absolutePath] = AudioMetadataReader.readInfo(t.file)
                }
                map
            }
            _state.update { st ->
                val updated = st.tracks.map { t ->
                    val info = infoByPath[t.file.absolutePath] ?: return@map t
                    t.copy(
                        title = info.title ?: t.title,
                        artist = info.artist ?: t.artist,
                        album = info.album ?: t.album,
                        durationMs = info.durationMs.takeIf { it > 0L } ?: t.durationMs,
                        techInfo = info,
                    )
                }
                val active = updated.getOrNull(st.currentIndex)
                st.copy(
                    tracks = updated,
                    durationMs = resolveDurationMs(active),
                )
            }
            pushDspConfig(_state.value)
            // Update active MediaItem metadata so system notification gets ID3 title/artist
            val cur = _state.value
            cur.activeTrack?.let { updateNotificationArtwork(cur.currentIndex, it) }
        }
    }

    private fun loadLyricsFor(track: AudioQueueTrack) {
        val path = track.file.absolutePath
        if (path == lastLoadedLyricsPath) return
        lastLoadedLyricsPath = path
        lyricsJob?.cancel()
        _state.update { it.copy(lyricsLoading = true, currentLyrics = null) }
        lyricsJob = scope.launch {
            val lyrics = withContext(Dispatchers.IO) { AudioMetadataReader.readLyrics(track.file) }
            if (_state.value.activeTrack?.file?.absolutePath == path) {
                _state.update { it.copy(lyricsLoading = false, currentLyrics = lyrics) }
            }
        }
    }

    private fun updateNotificationArtwork(index: Int, track: AudioQueueTrack) {
        val thumb = track.coverThumb ?: return
        val key = "${thumb.file.absolutePath}:${thumb.isAudioArt}"
        artworkJob?.cancel()
        artworkJob = scope.launch {
            val bytes = if (key == lastArtworkKey && cachedArtworkBytes != null) {
                cachedArtworkBytes
            } else {
                withContext(Dispatchers.IO) { decodeThumbJpegBytes(thumb) }.also {
                    lastArtworkKey = key
                    cachedArtworkBytes = it
                }
            }
            val cur = _state.value
            if (index in 0 until player.mediaItemCount && cur.currentIndex == index) {
                val updated = buildMediaItem(track, bytes)
                // Replace metadata cleanly without interrupting current playback
                runCatching {
                    val existing = player.getMediaItemAt(index)
                    if (existing.mediaId == updated.mediaId) {
                        player.replaceMediaItem(index, updated)
                    }
                }
            }
        }
    }

    private fun decodeThumbJpegBytes(thumb: LocalThumb): ByteArray? = runCatching {
        val bmp: Bitmap? = if (thumb.isAudioArt) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(thumb.file.absolutePath)
                val raw = mmr.embeddedPicture ?: return@runCatching null
                decodeScaledBitmap(raw, maxSize = 512)
            } finally {
                runCatching { mmr.release() }
            }
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(thumb.file.absolutePath, opts)
            val maxDim = maxOf(opts.outWidth, opts.outHeight)
            var sample = 1
            while (maxDim / sample > 1024) sample *= 2
            BitmapFactory.decodeFile(thumb.file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        bmp?.let { bitmap ->
            try {
                val scaled = if (maxOf(bitmap.width, bitmap.height) > 512) {
                    val scale = 512f / maxOf(bitmap.width, bitmap.height)
                    Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
                } else bitmap
                try {
                    ByteArrayOutputStream().use { os ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, os)
                        os.toByteArray()
                    }
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                }
            } finally {
                bitmap.recycle()
            }
        }
    }.getOrNull()

    private fun decodeScaledBitmap(raw: ByteArray, maxSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        var sample = 1
        while (maxDim / sample > maxSize * 2) sample *= 2
        return BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun persistSession() {
        val cur = _state.value
        if (cur.tracks.isEmpty()) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        settings.saveAudioSession(
            paths = cur.tracks.map { it.file.absolutePath },
            index = cur.currentIndex,
            positionMs = pos,
        )
    }

    fun hasSavedSession(): Boolean = settings.savedAudioQueuePaths.isNotEmpty()

    fun savedSessionSnapshot(): Triple<List<File>, Int, Long>? {
        val paths = settings.savedAudioQueuePaths
        if (paths.isEmpty()) return null
        val files = paths.map { File(it) }.filter { it.isFile }
        if (files.isEmpty()) return null
        return Triple(files, settings.savedAudioIndex.coerceIn(0, files.lastIndex), settings.savedAudioPositionMs)
    }

    // ---- Ticker: Position updates, Sleep Timer fade-out & Crossfade envelope --------------

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val cur = _state.value
                val dur = resolveDurationMs(cur.activeTrack)

                var vol = 1f
                // 1. Crossfade volume envelope (smooth fade-out/in across track boundaries)
                if (cur.crossfadeSec > 0 && dur > cur.crossfadeSec * 2_000L && cur.repeatMode != AudioRepeatMode.ONE) {
                    val halfFadeMs = cur.crossfadeSec * 500f
                    val remainingMs = (dur - pos).coerceAtLeast(0L)
                    if (remainingMs < halfFadeMs && player.hasNextMediaItem()) {
                        vol = min(vol, (remainingMs / halfFadeMs).coerceIn(0.05f, 1f))
                    } else if (pos < halfFadeMs && cur.currentIndex > 0) {
                        vol = min(vol, (pos / halfFadeMs).coerceIn(0.05f, 1f))
                    }
                }

                // 2. Sleep timer countdown & gentle 8-second fade-out
                var timerRemaining = cur.sleepTimerRemainingMs
                if (cur.sleepTimerMode == SleepTimerMode.TIMED && sleepEndAtMs > 0L) {
                    timerRemaining = (sleepEndAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    if (timerRemaining == 0L) {
                        player.pause()
                        player.volume = 1f
                        sleepEndAtMs = 0L
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                sleepTimerMode = SleepTimerMode.OFF,
                                sleepTimerRemainingMs = 0L,
                                positionMs = pos,
                                durationMs = dur,
                            )
                        }
                        persistSession()
                        break
                    } else if (timerRemaining < 8_000L) {
                        vol = min(vol, (timerRemaining / 8_000f).coerceIn(0.02f, 1f))
                    }
                }

                if (kotlin.math.abs(player.volume - vol) > 0.01f) {
                    player.volume = vol
                }

                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = dur,
                        sleepTimerRemainingMs = timerRemaining,
                    )
                }
                delay(200L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
