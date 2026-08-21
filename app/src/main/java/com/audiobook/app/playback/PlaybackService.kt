package com.audiobook.app.playback

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.audiobook.app.AudiobookApplication
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Media3 session service: keeps audio playing in the background with a media
 * notification, and persists the playback position and speed to the database
 * so every book resumes exactly where the listener left off.
 */
// Media3 1.5 marks these builder/session APIs unstable; keep the opt-in local so
// the marker does not leak onto every caller of this Android service.
@SuppressLint("UnsafeOptInUsageError")
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepTimerJob: Job? = null
    private var sleepTimerEndAt: Long = 0L

    private val app get() = application as AudiobookApplication
    private val dao get() = app.audiobookDao

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_BACK_MS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MS)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                savePosition()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) savePosition(ended = true)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Apply the stored per-book speed when a new book is loaded.
                val speed = mediaItem?.mediaMetadata?.extras?.getFloat(EXTRA_SPEED, 1f) ?: 1f
                if (player.playbackParameters.speed != speed) {
                    player.playbackParameters = PlaybackParameters(speed)
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                val id = player.currentMediaItem?.mediaId ?: return
                app.applicationScope.launch {
                    dao.updateSpeed(id, playbackParameters.speed)
                }
            }
        })

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .build()

        // Periodically checkpoint the position while playing.
        serviceScope.launch {
            while (isActive) {
                delay(SAVE_INTERVAL_MS)
                if (player.isPlaying) savePosition()
            }
        }
    }

    private fun savePosition(ended: Boolean = false) {
        val player = mediaSession?.player ?: return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        val position = if (ended) duration else player.currentPosition
        val finished = ended || (duration > 0 && duration - position < FINISHED_THRESHOLD_MS)
        val now = System.currentTimeMillis()
        // Written on the app scope so the final save still completes after the
        // service (and its own scope) is torn down.
        app.applicationScope.launch {
            dao.updateProgress(
                id = mediaId,
                positionMs = position.coerceAtLeast(0L),
                durationMs = duration,
                isFinished = finished,
                lastPlayedAt = now,
            )
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_GET_SLEEP_TIMER, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                COMMAND_SET_SLEEP_TIMER -> {
                    setSleepTimer(args.getLong(KEY_SLEEP_TIMER_MS, 0L))
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                COMMAND_GET_SLEEP_TIMER -> {
                    val result = SessionResult(
                        SessionResult.RESULT_SUCCESS,
                        Bundle().apply { putLong(KEY_SLEEP_TIMER_END_AT, sleepTimerEndAt) }
                    )
                    Futures.immediateFuture(result)
                }
                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }
    }

    private fun setSleepTimer(durationMs: Long) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEndAt = 0L
        if (durationMs <= 0) return

        sleepTimerEndAt = System.currentTimeMillis() + durationMs
        sleepTimerJob = serviceScope.launch {
            delay(durationMs)
            mediaSession?.player?.pause()
            sleepTimerEndAt = 0L
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        // Keep playing when the app is swiped away; stop only if paused/idle.
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        savePosition()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val COMMAND_SET_SLEEP_TIMER = "com.audiobook.app.SET_SLEEP_TIMER"
        const val COMMAND_GET_SLEEP_TIMER = "com.audiobook.app.GET_SLEEP_TIMER"
        const val KEY_SLEEP_TIMER_MS = "sleep_timer_ms"
        const val KEY_SLEEP_TIMER_END_AT = "sleep_timer_end_at"
        const val EXTRA_SPEED = "playback_speed"
        const val SEEK_BACK_MS = 10_000L
        const val SEEK_FORWARD_MS = 30_000L
        private const val SAVE_INTERVAL_MS = 5_000L
        private const val FINISHED_THRESHOLD_MS = 5_000L
    }
}
