package dev.daryl.folio.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.daryl.folio.MainActivity

/**
 * Background foreground-enabled [MediaSessionService] for Theka's built-in audio player.
 * Provides standard Android lock-screen / notification shade media controls, Bluetooth headset
 * & car stereo metadata/AVRCP transport keys, and uninterrupted screen-off playback.
 */
@OptIn(UnstableApi::class)
class ThekaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val engine = ThekaAudioEngine.get(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_OPEN_AUDIO_PLAYER, true)
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, engine.player)
            .setSessionActivity(pendingOpen)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        fun ensureStarted(context: Context) {
            runCatching {
                context.startService(Intent(context, ThekaPlaybackService::class.java))
            }
        }

        fun stopForegroundIfIdle(context: Context) {
            runCatching {
                context.stopService(Intent(context, ThekaPlaybackService::class.java))
            }
        }
    }
}
