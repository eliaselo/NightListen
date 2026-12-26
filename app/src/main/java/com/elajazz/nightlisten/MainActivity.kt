package com.elajazz.nightlisten

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentResolver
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
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {
    private val remote = Remote()
    private var connection: ListenableFuture<MediaController>? = null
    private var link by mutableStateOf(LinkState())
    private val videoLists = VideoLists(lifecycleScope)
    private var waitingLink: String? = null

    /** The last video asked for. */
    private var wanted: String? = null
    private var openCount = 0
    private var addingBook by mutableStateOf(false)
    private var bookProblem by mutableStateOf<String?>(null)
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

    private val chooseBook = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addBook(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) readShared(intent)
        setContent {
            NightListenTheme {
                LaunchedEffect(remote.watching) { Playback.videoVisible.value = remote.watching }
                NightScreen(
                    remote,
                    mayRead,
                    onAllow = { askToRead.launch(Library.permission) },
                    onAdd = { chooseSongs.launch(arrayOf("audio/*", "application/ogg")) },
                    adding,
                    link,
                    videoLists,
                    onOpen = ::open,
                    addingBook = addingBook,
                    bookProblem = bookProblem,
                    // Some apps do not know that an EPUB is a book, so allow unnamed files too.
                    onAddBook = {
                        chooseBook.launch(arrayOf("application/pdf", "application/epub+zip", "application/octet-stream"))
                    },
                    onAddVoice = ::addVoice,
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
        Levels.watched = true
        showMark()
        // A voice may have been added while the app was away
        if (Speaker.missing.value) lookForVoice()
        findSongs() // Songs may have been added while the app was away
        Playback.videoVisible.value = remote.watching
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

    /** The first look at the phone in the morning shows where the night began. */
    private fun showMark() {
        val mark = Store.data.mark ?: return
        if (mark.shown || remote.coming != null) return
        Store.edit { it.copy(mark = mark.copy(shown = true)) }
        remote.open = false
        remote.tab = Tab.Home
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        Playback.touched.tryEmit(Unit)
    }

    override fun onStop() {
        Levels.watched = false
        Playback.videoVisible.value = false
        // The player must let go of this picture's surface: it is dead when the screen comes back.
        remote.player?.clearVideoSurface()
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
            // Or the new songs would not be seen.
            if (count > 0) Store.edit { it.copy(hidden = it.hidden - ADDED_SONGS) }
            val songs = if (count == 1) "1 song" else "$count songs"
            remote.say(
                if (count == uris.size) "Added $songs."
                else "Added $songs. ${uris.size - count} could not be read."
            )
        }
    }

    private fun readShared(intent: Intent) {
        val file = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> return
        }
        // Other apps may only hand over files that are theirs to give.
        if (file != null && file.scheme == ContentResolver.SCHEME_CONTENT && file.authority?.startsWith(packageName) != true) {
            remote.tab = Tab.Books
            remote.open = false
            addBook(file)
            return
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        remote.tab = Tab.Video
        remote.open = YouTubeLink.find(text) != null
        open(text)
    }

    private fun addBook(uri: Uri) {
        if (addingBook) return
        addingBook = true
        bookProblem = null
        lifecycleScope.launch {
            try {
                val book = BookShelf.add(applicationContext, uri)
                Store.edit { it.copy(books = listOf(book) + it.books) }
                remote.say("Added ${book.title}.")
                if (BookShelf.text(book.id).speech == Speech.English) lookForVoice()
            } catch (e: BookProblem) {
                bookProblem = e.message
            } finally {
                addingBook = false
            }
        }
    }

    private fun lookForVoice() {
        lifecycleScope.launch(Dispatchers.IO) { Speaker.check() }
    }

    private fun addVoice() {
        for (way in Speaker.waysToAddVoice()) {
            try {
                startActivity(way)
                return
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        remote.say("Open the phone settings and look for Text-to-speech.")
    }

    /** A link to a video inside a playlist: the video plays now, and the playlist becomes the queue. */
    private fun follow(url: String, list: String) {
        lifecycleScope.launch {
            VideoLists.read(list) { about, hits ->
                if (wanted == url && hits.any { it.url == url }) {
                    if (Store.data.videoQueue.source == list) remote.extendQueue(list, hits)
                    else remote.setQueue(VideoQueue(about.name, list, hits))
                    Store.edit { saved -> saved.copy(lists = listOf(about) + saved.lists.filter { it.url != list }) }
                }
            }
        }
    }

    /** What the app already knows about a video. */
    private fun known(url: String) = Store.data.videoQueue.videos.find { it.url == url }
        ?: Store.data.videos.find { it.url == url }?.let { Hit(url, it.title, it.author, it.duration) }
        ?: Hit(url, "Finding the video…", "", 0)

    private fun open(text: String) {
        val url = YouTubeLink.find(text)
        val list = YouTubeLink.findList(text)
        if (url == null && list != null) {
            waitingLink = null
            link = LinkState()
            remote.tab = Tab.Video
            remote.open = false
            videoLists.show(VideoList(list, "", "", 0)) { remote.extendQueue(list, it) }
            return
        }
        wanted = url
        if (url != null && list != null) follow(url, list)
        if (url == null) {
            waitingLink = null
            remote.open = false
            link = link.copy(loading = false, problem = "That is not a YouTube video link.")
            return
        }
        link = link.copy(loading = true, problem = null)
        if (remote.coming?.url != url) remote.expect(known(url))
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
