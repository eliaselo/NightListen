package com.elajazz.nightlisten

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays the sound outside the screen, so it carries on when the phone is locked. Android shows
 * the lock-screen and notification controls from the media session.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private var opening: Job? = null
    private var lastRenewal = -RENEWAL_GAP_MS

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(YouTubeData.factory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true // Pause for calls and other apps
            )
            .setHandleAudioBecomingNoisy(true) // Pause when headphones come out
            .setWakeMode(C.WAKE_MODE_NETWORK) // Keep going while the phone sleeps
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(15_000)
            .build()
        // Live streams carry pictures too. Never download or decode them.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = renewExpiredLink(error)
        })
        session = MediaSession.Builder(this, player)
            .setCallback(Callback())
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    /** YouTube's addresses stop working after some hours, for example after a long pause. */
    private fun renewExpiredLink(error: PlaybackException) {
        val code = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode
        val url = player.currentMediaItem?.mediaId
        val now = SystemClock.elapsedRealtime()
        if (code !in EXPIRED_CODES || url == null || now - lastRenewal < RENEWAL_GAP_MS) return
        lastRenewal = now
        opening?.cancel()
        opening = scope.launch {
            try {
                val item = withContext(Dispatchers.IO) { AudioFinder.find(url) }
                player.setMediaItem(item, player.currentPosition)
                player.prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not renew the link", e)
            }
        }
    }

    private suspend fun open(url: String): SessionResult = try {
        opening?.cancel()
        val item = withContext(Dispatchers.IO) { AudioFinder.find(url) }
        player.setMediaItem(item)
        player.prepare()
        player.play()
        SessionResult(SessionResult.RESULT_SUCCESS)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not open the link", e)
        SessionResult(
            SessionError.ERROR_IO,
            Bundle().apply { putString(EXTRA_MESSAGE, e.message) }
        )
    }

    private inner class Callback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            // Only NightListen's own screen may open new links.
            if (controller.packageName == packageName) commands.add(OPEN)
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands.build())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> = scope.future {
            val url = args.getString(EXTRA_URL)
            if (customCommand != OPEN || url == null) {
                SessionResult(SessionError.ERROR_NOT_SUPPORTED)
            } else {
                open(url)
            }
        }
    }

    companion object {
        val OPEN = SessionCommand("com.elajazz.nightlisten.OPEN", Bundle.EMPTY)
        const val EXTRA_URL = "url"
        const val EXTRA_MESSAGE = "message"
        private const val TAG = "NightListen"
        private const val RENEWAL_GAP_MS = 30_000L
        private val EXPIRED_CODES = setOf(403, 404, 410)
    }
}
