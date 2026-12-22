package com.elajazz.nightlisten

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

@UnstableApi
class MainActivity : ComponentActivity() {
    private var connection: ListenableFuture<MediaController>? = null
    private var controller by mutableStateOf<MediaController?>(null)
    private var link by mutableStateOf("")
    private var loading by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)
    private var waitingLink: String? = null
    private var openCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) readShared(intent)
        setContent {
            NightListenTheme {
                PlayerScreen(
                    player = controller,
                    link = link,
                    onLinkChange = { link = it },
                    loading = loading,
                    message = message,
                    onOpen = { open(link) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readShared(intent)
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        connection = future
        future.addListener({
            if (connection === future && !future.isCancelled) {
                controller = runCatching { future.get() }.getOrNull()
                waitingLink?.let(::open)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        controller = null
        connection?.let(MediaController::releaseFuture)
        connection = null
        // A link still being opened carries on in the service.
        openCount++
        loading = false
        super.onStop()
    }

    private fun readShared(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        link = YouTubeLink.find(text) ?: text
        open(link)
    }

    private fun open(text: String) {
        val url = YouTubeLink.find(text)
        if (url == null) {
            waitingLink = null
            message = "That is not a YouTube video link."
            return
        }
        message = null
        loading = true
        val current = controller
        if (current == null) {
            waitingLink = url
            return
        }
        waitingLink = null
        val request = ++openCount
        val args = Bundle().apply { putString(PlaybackService.EXTRA_URL, url) }
        val future = current.sendCustomCommand(PlaybackService.OPEN, args)
        future.addListener({
            if (request == openCount) {
                loading = false
                val result = runCatching { future.get() }.getOrNull()
                if (result?.resultCode != SessionResult.RESULT_SUCCESS) {
                    val reason = result?.extras?.getString(PlaybackService.EXTRA_MESSAGE)
                    message = "Could not play this video." + (reason?.let { "\n$it" } ?: "")
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }
}
