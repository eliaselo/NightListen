package com.elajazz.nightlisten

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {
    private val remote = Remote()
    private var connection: ListenableFuture<MediaController>? = null
    private var link by mutableStateOf(LinkState())
    private var waitingLink: String? = null
    private var openCount = 0
    private var mayRead by mutableStateOf(false)
    private var adding by mutableStateOf(false)

    private val askToRead = registerForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        findSongs()
        // After two refusals Android no longer asks. Then only its settings can change it.
        if (!yes && !shouldShowRequestPermissionRationale(Library.permission)) {
            remote.say("Allow music in the phone settings for NightListen.")
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
            )
        }
    }
    private val chooseSongs =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), ::add)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) readShared(intent)
        setContent {
            NightListenTheme {
                LaunchedEffect(remote.tab) { Playback.videoVisible.value = remote.tab == Tab.Video }
                NightScreen(
                    remote,
                    mayRead,
                    onAllow = { askToRead.launch(Library.permission) },
                    onAdd = { chooseSongs.launch(arrayOf("audio/*", "application/ogg")) },
                    adding,
                    link,
                    onLink = { link = LinkState(it) },
                    onOpen = ::open,
                    onRemove = { lifecycleScope.launch { Library.remove(this@MainActivity, it) } }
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
        findSongs() // Songs may have been added while the app was away
        Playback.videoVisible.value = remote.tab == Tab.Video
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        connection = future
        future.addListener({
            if (connection === future && !future.isCancelled) {
                remote.player = runCatching { future.get() }.getOrNull()
                waitingLink?.let(::open)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        Playback.videoVisible.value = false
        remote.player = null
        connection?.let(MediaController::releaseFuture)
        connection = null
        // A link still being opened carries on in the service.
        openCount++
        link = link.copy(loading = false)
        super.onStop()
    }

    private fun findSongs() {
        mayRead = Library.mayRead(this)
        lifecycleScope.launch { Library.load(applicationContext) }
    }

    private fun add(uris: List<Uri>) {
        if (uris.isEmpty()) return
        adding = true
        lifecycleScope.launch {
            val count = Library.add(applicationContext, uris)
            adding = false
            val songs = if (count == 1) "1 song" else "$count songs"
            remote.say(
                if (count == uris.size) "Added $songs."
                else "Added $songs. ${uris.size - count} could not be read."
            )
        }
    }

    private fun readShared(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        link = LinkState(YouTubeLink.find(text) ?: text)
        remote.tab = Tab.Video
        open(link.text)
    }

    private fun open(text: String) {
        val url = YouTubeLink.find(text)
        if (url == null) {
            waitingLink = null
            link = link.copy(loading = false, problem = "That is not a YouTube video link.")
            return
        }
        link = link.copy(loading = true, problem = null)
        val current = remote.player as? MediaController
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
                val result = runCatching { future.get() }.getOrNull()
                link = if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                    LinkState()
                } else {
                    val reason = result?.extras?.getString(PlaybackService.EXTRA_MESSAGE)
                    val problem = "Could not play this video." + (reason?.let { "\n$it" } ?: "")
                    link.copy(loading = false, problem = problem)
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }
}
