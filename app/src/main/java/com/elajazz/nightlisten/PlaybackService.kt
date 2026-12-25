package com.elajazz.nightlisten

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaButtonReceiver
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays outside the screen, so it carries on when the phone is locked. Android shows the
 * lock-screen and notification controls from the media session.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sound = SoundChain()
    private lateinit var lamp: Lamp

    /** Something plays, or will as soon as it is loaded. */
    private val busy = MutableStateFlow(false)
    private lateinit var sources: MediaSource.Factory
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private var opening: Job? = null
    private var preparing: Job? = null

    /** Videos of the queue that YouTube refused, such as private ones. */
    private val refused = mutableSetOf<String>()
    private var loopEnd: PlayerMessage? = null
    private var failures = 0
    private var lastRenewal = -RENEWAL_GAP_MS

    override fun onCreate() {
        super.onCreate()
        lamp = Lamp(this, sound.distance)
        sources = DefaultMediaSourceFactory(YouTubeData.factory(this))
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context).setAudioProcessorChain(sound).build()
        }
        player = ExoPlayer.Builder(this, renderers, sources)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true // Pause for calls and other apps
            )
            .setHandleAudioBecomingNoisy(true) // Pause when headphones come out
            .setWakeMode(C.WAKE_MODE_NETWORK) // Keep going while the phone sleeps
            .setSeekBackIncrementMs(Playback.SKIP_MS)
            .setSeekForwardIncrementMs(Playback.SKIP_MS)
            .build()
        player.addListener(PlayerEvents())
        session = MediaSession.Builder(this, player)
            .setCallback(Callback())
            .setMediaButtonPreferences(
                listOf(
                    CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
                        .setDisplayName(getString(R.string.back_10))
                        .setSessionCommand(BACK)
                        .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
                        .build(),
                    CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
                        .setDisplayName(getString(R.string.forward_10))
                        .setSessionCommand(FORWARD)
                        .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
                        .build()
                )
            )
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
        scope.launch { Playback.equalizer.collect { sound.equalizer.gains = it } }
        scope.launch { Playback.loop.collect { watchLoopEnd(it) } }
        scope.launch { Playback.touched.collect { lamp.awake() } }
        scope.launch { Playback.sleep.collectLatest(::runSleepTimer) }
        scope.launch {
            combine(Playback.lamp, busy) { on, playing -> on && playing }.collectLatest { on ->
                if (on) lamp.follow(::here, { !player.isPlaying }, player::pause) else keepMark()
            }
        }
        scope.launch {
            Playback.videoVisible.collect { visible ->
                // Without this, a locked phone would keep downloading the picture.
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !visible)
                    .build()
            }
        }
        scope.launch {
            while (true) {
                delay(SAVE_EVERY_MS)
                if (player.isPlaying) save()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        save()
        scope.cancel()
        Levels.playing(false)
        session.release()
        player.release()
        Playback.loop.value = null
        Playback.sleep.value = Sleep.Off
        super.onDestroy()
    }

    private fun here() = player.currentMediaItem?.let {
        Mark(it.mediaId, player.currentPosition, System.currentTimeMillis())
    }

    /** Remembers the place where the listener fell asleep. */
    private fun keepMark() {
        val mark = lamp.ended()
        sound.distance.away = 0f
        if (mark != null && Playback.lamp.value) Store.edit { it.copy(mark = mark) }
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            busy.value = player.playWhenReady &&
                (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || mediaItem == null) return
            val loop = Playback.loop.value
            if (loop?.id == mediaItem.mediaId) watchLoopEnd(loop) else Playback.loop.value = null
            if (Playback.isVideo(mediaItem.mediaId)) {
                if (Store.data.videos.firstOrNull()?.url != mediaItem.mediaId) keep(mediaItem)
                // The list may not change while the player is still telling about it.
                scope.launch(Dispatchers.Main) { lineUp() }
            } else {
                preparing?.cancel()
            }
            val played = Playback.bookOf(mediaItem.mediaId)?.let(Playback::bookKey) ?: mediaItem.mediaId
            if (Store.data.recent.firstOrNull() != played) Store.edit { it.withRecent(played) }
            applyMemory(mediaItem.mediaId)
            stopAtEnd()
            saveQueue()
            if (Playback.isBook(mediaItem.mediaId)) {
                rememberPiece(mediaItem.mediaId)
                // The list may not change while the player is still telling about it.
                scope.launch(Dispatchers.Main) { surround() }
            }
        }

        override fun onPositionDiscontinuity(
            old: Player.PositionInfo,
            new: Player.PositionInfo,
            reason: Int
        ) {
            val left = old.mediaItem?.mediaId
            if (left != null && left != new.mediaItem?.mediaId) {
                val ended = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
                remember(left, if (ended) 0 else old.positionMs)
            }
            val loop = Playback.loop.value ?: return
            if (loop.b != null && new.positionMs > loop.b) player.seekTo(loop.a)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            Levels.playing(isPlaying)
            if (isPlaying) failures = 0
            save()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // The place in a long song is not known yet, so save only the queue.
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveQueue()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                Playback.sleep.value = Sleep.Off
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && Playback.sleep.value == Sleep.EndOfSong) {
                Playback.sleep.value = Sleep.Off
                player.pause() // Or the next video would still follow
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "The player stopped", error)
            when {
                // A busy phone was too slow to let go of the picture when it was locked.
                error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT -> player.prepare()
                Playback.isVideo(player.currentMediaItem?.mediaId) -> renewExpiredLink(error)
                Playback.isBook(player.currentMediaItem?.mediaId) -> skipUnreadable(error)
                // One broken file must not stop the music.
                ++failures < player.mediaItemCount && player.hasNextMediaItem() -> {
                    player.seekToNextMediaItem()
                    player.prepare()
                }
            }
        }
    }

    /** Every song and video keeps its own pitch, speed and, when it is long, its place. */
    private fun applyMemory(id: String) {
        val video = Store.data.videos.find { it.url == id }
        val notes = Store.data.notes(id)
        val book = Playback.bookOf(id)?.let { b -> Store.data.books.find { it.id == b } }
        val wanted = when {
            Playback.isVideo(id) -> PlaybackParameters(video?.speed ?: 1f)
            Playback.isBook(id) -> PlaybackParameters(book?.speed ?: 1f)
            else -> PlaybackParameters(notes.speed, Playback.pitchFactor(notes.pitch))
        }
        val resume = when {
            Playback.isVideo(id) -> video?.position ?: 0
            Playback.isBook(id) -> 0
            else -> notes.position
        }
        val fromStart = player.currentPosition < 1000
        val changed = player.playbackParameters != wanted
        if (changed) player.playbackParameters = wanted
        when {
            fromStart && resume > 0 -> player.seekTo(resume)
            // A jump clears sound already made with the last song's pitch.
            changed -> player.seekTo(player.currentPosition)
        }
    }

    private fun save() {
        val id = player.currentMediaItem?.mediaId ?: return
        if (Playback.isBook(id)) return rememberPiece(id)
        remember(id, if (player.playbackState == Player.STATE_ENDED) 0 else player.currentPosition)
        saveQueue()
    }

    private fun saveQueue() {
        val id = player.currentMediaItem?.mediaId
        if (id == null || !Playback.isSong(id)) return
        val ids = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        Store.edit {
            it.copy(queue = it.queue.copy(ids = ids, index = index, position = position))
        }
    }

    private fun remember(id: String, position: Long) = Store.edit { saved ->
        if (Playback.isBook(id)) {
            saved // Kept by piece, not by time
        } else if (Playback.isVideo(id)) {
            saved.withVideo(id) { it.copy(position = Playback.resumeAt(position, it.duration)) }
        } else {
            val length = Library.song(id)?.duration ?: 0
            saved.withNotes(id) { it.copy(position = Playback.resumeAt(position, length)) }
        }
    }

    private fun rememberPiece(id: String) {
        val book = Playback.bookOf(id) ?: return
        val finished = player.playbackState == Player.STATE_ENDED && !player.hasNextMediaItem()
        val piece = if (finished) 0 else Playback.pieceOf(id)
        Store.edit { saved -> saved.withBook(book) { it.copy(piece = piece) } }
    }

    private fun piece(id: String, text: BookText, number: Int): MediaItem {
        val cover = BookShelf.cover(id).takeIf { it.exists() }
        val about = MediaMetadata.Builder()
            .setTitle(text.title)
            .setArtist(text.chapterAt(number)?.title ?: text.author)
            .setArtworkUri(cover?.toUri())
            .build()
        return MediaItem.Builder()
            .setMediaId(Playback.pieceId(id, number))
            .setUri("${Playback.VOICE}://$id/$number")
            .setMediaMetadata(about)
            .build()
    }

    private suspend fun openBook(id: String, from: Int): SessionResult = try {
        opening?.cancel()
        val text = withContext(Dispatchers.IO) { BookShelf.text(id) }
        val number = from.coerceIn(0, text.pieces.lastIndex)
        save()
        // The newest book is first, like the videos.
        Store.edit { saved ->
            val (this_, others) = saved.books.partition { it.id == id }
            saved.copy(books = this_.map { it.copy(piece = number) } + others)
        }
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = false
        player.setMediaItem(piece(id, text, number))
        player.prepare()
        player.play()
        SessionResult(SessionResult.RESULT_SUCCESS)
    } catch (e: IOException) {
        Log.w(TAG, "Could not open the book", e)
        SessionResult(SessionError.ERROR_IO)
    }

    /**
     * A book has thousands of pieces. The player holds only those around the present one, so the
     * next is ready in time and the lock screen can go back and forward.
     */
    private fun surround() {
        val id = player.currentMediaItem?.mediaId ?: return
        val book = Playback.bookOf(id) ?: return
        val text = BookShelf.ready(book) ?: return
        val here = Playback.pieceOf(id)
        while (player.currentMediaItemIndex > 1) player.removeMediaItem(0)
        if (player.currentMediaItemIndex == 0 && here > 0) player.addMediaItem(0, piece(book, text, here - 1))
        var end = here + player.mediaItemCount - player.currentMediaItemIndex
        while (end <= here + PIECES_AHEAD && end < text.pieces.size) player.addMediaItem(piece(book, text, end++))
    }

    /** A few words in a language without a voice must not stop the whole book. */
    private fun skipUnreadable(error: PlaybackException) {
        val missing = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<NoVoice>().firstOrNull() ?: return
        val text = BookShelf.ready(Playback.bookOf(player.currentMediaItem?.mediaId) ?: return) ?: return
        if (missing.speech == text.speech) return
        scope.launch(Dispatchers.Main) {
            surround()
            if (!player.hasNextMediaItem()) return@launch
            player.seekToNextMediaItem()
            player.prepare()
        }
    }

    /** For a book, the end of a song is the end of its chapter. */
    private fun stopAtEnd() {
        val id = player.currentMediaItem?.mediaId
        val text = Playback.bookOf(id)?.let(BookShelf::ready)
        player.pauseAtEndOfMediaItems = Playback.sleep.value == Sleep.EndOfSong &&
            (text == null || text.endsChapter(Playback.pieceOf(id)))
    }

    /** Only in a book it can be more or less than ten seconds. */
    private fun skip(forward: Boolean, by: Long = Playback.SKIP_MS) = when {
        Playback.isBook(player.currentMediaItem?.mediaId) -> skipInBook(if (forward) by else -by)
        forward -> player.seekForward()
        else -> player.seekBack()
    }

    /** Pieces are short, so ten seconds often end in the next one or the one before. */
    private fun skipInBook(by: Long) {
        val id = player.currentMediaItem?.mediaId
        val book = Playback.bookOf(id) ?: return
        val text = BookShelf.ready(book) ?: return
        val here = Playback.pieceOf(id)
        val index = { piece: Int -> player.currentMediaItemIndex + piece - here }
        // The sound is made only when it is needed, so the length of other pieces is a guess.
        val length = { piece: Int -> knownLength(index(piece)) ?: text.guessedLength(piece) }
        var piece = here
        var to = player.currentPosition + by
        while (to < 0 && piece > 0) to += length(--piece)
        while (piece < text.pieces.lastIndex) {
            if (to < length(piece)) break
            to -= length(piece++)
        }
        to = to.coerceIn(0, length(piece))
        if (index(piece) in 0 until player.mediaItemCount) {
            player.seekTo(index(piece), to)
        } else {
            player.setMediaItem(piece(book, text, piece), to)
            player.prepare()
        }
    }

    private fun knownLength(index: Int): Long? {
        if (index !in 0 until player.mediaItemCount) return null
        return player.currentTimeline.getWindow(index, Timeline.Window()).durationMs.takeIf { it != C.TIME_UNSET }
    }

    private fun watchLoopEnd(loop: Loop?) {
        loopEnd?.cancel()
        loopEnd = null
        val b = loop?.b ?: return
        if (loop.id != player.currentMediaItem?.mediaId) return
        loopEnd = player.createMessage { _, _ ->
            if (Playback.sleep.value == Sleep.EndOfSong) {
                player.pause()
                Playback.sleep.value = Sleep.Off
            }
            sound.equalizer.softStart = true
            player.seekTo(loop.a)
        }
            .setLooper(Looper.getMainLooper())
            .setPosition(b)
            .setDeleteAfterDelivery(false)
            .send()
    }

    private suspend fun runSleepTimer(sleep: Sleep) {
        player.volume = 1f
        stopAtEnd()
        if (sleep !is Sleep.At) return
        while (true) {
            val left = sleep.end - SystemClock.elapsedRealtime()
            player.volume = Playback.volume(left)
            if (left <= 0) break
            delay(250)
        }
        player.pause()
        delay(500) // Let the last sound out before the volume goes back up
        Playback.sleep.value = Sleep.Off
    }

    /** YouTube's addresses stop working after some hours, for example after a long pause. */
    private fun renewExpiredLink(error: PlaybackException) {
        val code = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode
        val url = player.currentMediaItem?.mediaId
        val now = SystemClock.elapsedRealtime()
        if (error.errorCode in BROKEN_VIDEO && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            return
        }
        if (code !in EXPIRED_CODES || !Playback.isVideo(url)) return
        if (url == null || now - lastRenewal < RENEWAL_GAP_MS) return
        lastRenewal = now
        opening?.cancel()
        opening = scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { VideoFinder.find(url) }
                player.setMediaSource(source(found), player.currentPosition)
                player.prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not renew the link", e)
            }
        }
    }

    private fun source(found: Found): MediaSource {
        val sound = sources.createMediaSource(found.sound)
        val picture = found.picture ?: return sound
        return MergingMediaSource(true, true, sound, sources.createMediaSource(picture))
    }

    /** Puts a video first in the list of videos. */
    private fun keep(item: MediaItem) {
        val url = item.mediaId
        val about = item.mediaMetadata
        Store.edit { saved ->
            val known = saved.videos.find { it.url == url }
            val video = Video(
                url,
                about.title?.toString().orEmpty(),
                about.artist?.toString().orEmpty(),
                about.durationMs ?: 0,
                known?.position ?: 0,
                known?.speed ?: 1f
            )
            saved.copy(videos = listOf(video) + saved.videos.filter { it.url != url })
        }
    }

    /**
     * Finds the next video of the queue while this one plays. Then it follows at once, also when
     * the phone is locked. The one before stays too, so that the lock screen can go back.
     */
    private fun lineUp() {
        preparing?.cancel()
        val url = player.currentMediaItem?.mediaId
        if (!Playback.isVideo(url)) return
        while (player.currentMediaItemIndex > 1) player.removeMediaItem(0)
        val here = player.currentMediaItemIndex
        val coming = Store.data.videoQueue.after(url).filter { it.url !in refused }
        if (player.hasNextMediaItem()) {
            if (player.getMediaItemAt(here + 1).mediaId == coming.firstOrNull()?.url) return
            player.removeMediaItems(here + 1, player.mediaItemCount)
        }
        preparing = scope.launch {
            for (video in coming.take(MOST_REFUSED)) {
                val found = findPatiently(video.url) ?: continue
                player.addMediaSource(source(found))
                // This one may have ended in the meantime.
                if (player.playbackState == Player.STATE_ENDED && player.playWhenReady) player.seekToNextMediaItem()
                break
            }
        }
    }

    /** Tries again while there is no internet. Null for a video that cannot be played. */
    private suspend fun findPatiently(url: String): Found? {
        var wait = 5_000L
        while (true) {
            try {
                return withContext(Dispatchers.IO) { VideoFinder.find(url) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "No answer for the next video", e)
                delay(wait)
                wait = (wait * 2).coerceAtMost(60_000)
            } catch (e: Exception) {
                Log.w(TAG, "Leaving out a video of the queue", e)
                refused += url
                return null
            }
        }
    }

    private suspend fun open(url: String): SessionResult = try {
        opening?.cancel()
        val found = withContext(Dispatchers.IO) { VideoFinder.find(url) }
        save()
        // Another video ends the queue.
        if (url !in Store.data.videoQueue) Store.edit { it.copy(videoQueue = VideoQueue()) }
        keep(found.sound)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = false
        player.setMediaSource(source(found))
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

    private suspend fun songs(ids: List<String>): List<MediaItem> {
        if (Library.songs.isEmpty()) Library.load(this)
        return ids.mapNotNull { Library.song(it)?.toMediaItem() }
    }

    private inner class Callback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(BACK)
                .add(FORWARD)
            // Only NightListen's own screen may open new links.
            if (controller.packageName == packageName) commands.add(OPEN).add(OPEN_BOOK).add(LINE_UP)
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
            if (customCommand != LINE_UP) lamp.awake() // That one can come by itself
            val url = args.getString(EXTRA_URL)
            val book = args.getString(EXTRA_BOOK)
            when {
                customCommand == BACK -> skip(forward = false, args.getLong(EXTRA_BY, Playback.SKIP_MS))
                customCommand == FORWARD -> skip(forward = true, args.getLong(EXTRA_BY, Playback.SKIP_MS))
                customCommand == LINE_UP -> lineUp()
                customCommand == OPEN_BOOK && book != null ->
                    return@future openBook(book, args.getInt(EXTRA_PIECE))
                customCommand == OPEN && url != null -> return@future open(url)
                else -> return@future SessionResult(SessionError.ERROR_NOT_SUPPORTED)
            }
            SessionResult(SessionResult.RESULT_SUCCESS)
        }

        /** Any button, also on the lock screen and on headphones, comes from someone who is awake. */
        override fun onPlayerInteractionFinished(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            playerCommands: Player.Commands
        ) = lamp.awake()

        /** The screen sends only the names of songs. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> = scope.future { songs(mediaItems.map { it.mediaId }) }

        /** Play pressed on headphones or in the car while the app is closed. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean
        ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
            val queue = Store.data.queue
            val items = songs(queue.ids)
            if (items.isEmpty()) throw UnsupportedOperationException("Nothing was playing")
            val index = items.indexOfFirst { it.mediaId == queue.ids.getOrNull(queue.index) }
            player.repeatMode = queue.repeatMode
            player.shuffleModeEnabled = queue.shuffle
            if (index < 0) MediaItemsWithStartPosition(items, 0, 0)
            else MediaItemsWithStartPosition(items, index, queue.position)
        }
    }

    companion object {
        val OPEN = SessionCommand("com.elajazz.nightlisten.OPEN", Bundle.EMPTY)
        val BACK = SessionCommand("com.elajazz.nightlisten.BACK", Bundle.EMPTY)
        val FORWARD = SessionCommand("com.elajazz.nightlisten.FORWARD", Bundle.EMPTY)
        val OPEN_BOOK = SessionCommand("com.elajazz.nightlisten.OPEN_BOOK", Bundle.EMPTY)

        /** The queue of videos has changed. */
        val LINE_UP = SessionCommand("com.elajazz.nightlisten.LINE_UP", Bundle.EMPTY)
        const val EXTRA_URL = "url"
        const val EXTRA_BOOK = "book"
        const val EXTRA_PIECE = "piece"
        const val EXTRA_BY = "by"
        private const val PIECES_AHEAD = 2
        const val EXTRA_MESSAGE = "message"
        private const val TAG = "NightListen"
        private const val SAVE_EVERY_MS = 10_000L
        private const val RENEWAL_GAP_MS = 30_000L
        private const val MOST_REFUSED = 5

        /** Damaged, or of a kind this phone cannot play. */
        private val BROKEN_VIDEO =
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        private val EXPIRED_CODES = setOf(403, 404, 410)
    }
}

/** Lets the headphone button start the last songs again, unless there are none. */
@UnstableApi
class PlayButtonReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent) =
        Store.data.queue.ids.isNotEmpty()
}
