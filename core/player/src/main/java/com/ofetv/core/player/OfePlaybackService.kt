package com.ofetv.core.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Media3 [MediaSessionService] hosting the active [OfePlayerController]'s [ExoPlayer]
 * so playback survives navigation, supports lock-screen/notification controls,
 * and cooperates cleanly with Picture-in-Picture and background audio.
 *
 * Uses [Context.startService] (never raw startForegroundService without an immediate
 * startForeground call) and registers the session via [addSession] so Media3's
 * MediaNotificationManager promotes/demotes the foreground service safely.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class OfePlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerController: OfePlayerController

    private var mediaSession: MediaSession? = null
    private var boundPlayer: ExoPlayer? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val session = ensureSession()
        if (session == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return ensureSession()
    }

    private fun ensureSession(): MediaSession? {
        val player = playerController.exoPlayer ?: return mediaSession
        val existing = mediaSession
        if (existing != null && boundPlayer === player) {
            return existing
        }
        if (existing != null) {
            runCatching { removeSession(existing) }
            runCatching { existing.release() }
            mediaSession = null
        }
        boundPlayer = player
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val sessionActivity = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val builder = MediaSession.Builder(this, player)
        if (sessionActivity != null) {
            builder.setSessionActivity(sessionActivity)
        }
        val created = builder.build()
        mediaSession = created
        addSession(created)
        return created
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.let { session ->
            runCatching { removeSession(session) }
            runCatching { session.release() }
        }
        mediaSession = null
        boundPlayer = null
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, OfePlaybackService::class.java)
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, OfePlaybackService::class.java))
            }
        }
    }
}
