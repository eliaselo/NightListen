package com.elajazz.nightlisten

import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tab { Home, Music, Video, Books }

/** A short message at the bottom, with an optional way back. */
data class Toast(val text: String, val undo: (() -> Unit)? = null, val shownAt: Long = SystemClock.uptimeMillis())

data class Now(
    val id: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val duration: Long = 0,
    val live: Boolean = false,
    val error: Boolean = false
)

/**
 * What a player on the screen shows and moves: a song or a video. [left] is where it stopped, when
 * it is not in the player. [Remote.position] gives the place now.
 */
data class Shown(
    val id: String,
    val playing: Boolean,
    val buffering: Boolean,
    val left: Long,
    val duration: Long,
    val live: Boolean = false,
    val error: Boolean = false
)

/**
 * Everything the screen can ask for. There is one player for both tabs. While a video is in it,
 * Music shows the queue as it was left, and Play there brings it back.
 */
class Remote {
    private var connected by mutableStateOf<Player?>(null)

    /** A new one each time the screen comes back. */
    var player: Player?
        get() = connected
        set(value) {
            connected?.removeListener(listener)
            connected = value
            value?.addListener(listener)
            refresh()
        }
    var now by mutableStateOf(Now())
        private set

    /** Kept apart from [now], so that a moving slider does not redraw the whole screen. */
    private var place by mutableLongStateOf(0)
    var tab by mutableStateOf(Tab.Home)
    var toast by mutableStateOf<Toast?>(null)
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    /** The full-screen player covers the page. */
    var open by mutableStateOf(false)

    /** The video asked for, until the player has it. */
    var coming by mutableStateOf<Hit?>(null)
        private set

    /** What the person has just chosen. The player can take a moment to follow. */
    private var chosen by mutableStateOf<Tab?>(null)
    private var chosenBook by mutableStateOf<String?>(null)

    fun refresh() {
        val p = player
        val before = now.id
        now = if (p == null) Now() else Now(
            id = p.currentMediaItem?.mediaId,
            playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED &&
                p.playbackState != Player.STATE_IDLE,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            duration = if (p.duration == C.TIME_UNSET) 0 else p.duration,
            live = p.isCurrentMediaItemLive,
            error = p.playerError != null
        )
        place = p?.currentPosition?.coerceAtLeast(0) ?: 0
        val id = now.id ?: return
        if (id == coming?.url) coming = null
        if (id != before && coming == null) {
            chosen = null
            chosenBook = null
        }
    }

    /** For the screen. Reading it redraws the reader as time passes. */
    fun position(shown: Shown) = if (shown.id == now.id) place else shown.left

    fun say(text: String, undo: (() -> Unit)? = null) {
        toast = Toast(text, undo)
    }

    // What the cards show

    val videoIsIn get() = Playback.isVideo(now.id)
    val bookIsIn get() = Playback.isBook(now.id)
    private val songIsIn get() = Playback.isSong(now.id)

    /** The kind of thing that is in the player. */
    val sounding get() = if (videoIsIn) Tab.Video else if (bookIsIn) Tab.Books else Tab.Music

    /** What the small and the full-screen player show. Without any sound it is what was played last. */
    val thing: Playable?
        get() = chosen?.let(::latest) ?: (if (now.id != null) latest(sounding) else null)
            ?: Store.data.recent.firstNotNullOfOrNull { key -> find(key)?.let { latest(kindOf(it)) } }
            ?: song ?: clip ?: book

    private fun latest(kind: Tab): Playable? = when (kind) {
        Tab.Video -> coming?.let { Video(it.url, it.title, it.author, it.duration) } ?: clip
        Tab.Books -> book
        else -> song
    }

    fun kindOf(thing: Playable) = when (thing) {
        is Song -> Tab.Music
        is Video -> Tab.Video
        is Book -> Tab.Books
    }

    /** The picture of the video is on the screen. */
    val watching get() = open && videoIsIn && thing is Video

    fun find(key: String): Playable? = when {
        Playback.isVideo(key) -> Store.data.videos.find { it.url == key }
        Playback.isBook(key) -> Store.data.books.find { it.id == Playback.bookOf(key) }
        else -> Library.song(key)
    }

    /** One song, one book and one video to carry on with. The last one played is first. */
    val unfinished: List<Playable>
        get() {
            val recent = Store.data.recent
            return listOfNotNull(song, book, clip)
                .sortedBy { recent.indexOf(it.key).let { at -> if (at < 0) recent.size else at } }
        }

    /** Shows the video that is being looked for. */
    fun expect(video: Hit) {
        coming = video.takeIf { it.url != now.id }
        chosen = Tab.Video
    }

    /** Stops waiting for a video that did not come. */
    fun giveUp() {
        coming = null
        chosen = null
    }

    /** The song in the player, else the one that was left, else the first there is. */
    val song: Song?
        get() = Library.song(now.id)
            ?: Store.data.queue.let { Library.song(it.ids.getOrNull(it.index)) }
            ?: visible(Library.songs, Store.data.hidden).firstOrNull()
            ?: Library.songs.firstOrNull()

    val music: Shown?
        get() {
            val song = song ?: return null
            if (now.id == song.id) return shown(song.id, song.duration)
            val queue = Store.data.queue
            val left = queue.ids.getOrNull(queue.index) == song.id
            return Shown(song.id, false, false, if (left) queue.position else 0, song.duration)
        }

    val clip: Video? get() = Store.data.videos.run { find { it.url == now.id } ?: firstOrNull() }

    val video: Shown?
        get() {
            val clip = clip ?: return null
            if (now.id == clip.url) return shown(clip.url, clip.duration)
            return Shown(clip.url, false, false, clip.position, clip.duration)
        }

    private fun shown(id: String, duration: Long) = Shown(
        id, now.playing, now.buffering, 0,
        if (now.live) 0 else duration.takeIf { it > 0 } ?: now.duration, now.live, now.error
    )

    // Books

    /** The book in the player, else the last one used. */
    val book: Book?
        get() = Store.data.books.run {
            find { it.id == chosenBook } ?: find { it.id == Playback.bookOf(now.id) } ?: firstOrNull()
        }

    fun isIn(book: Book) = Playback.bookOf(now.id) == book.id

    fun piece(book: Book) = if (isIn(book)) Playback.pieceOf(now.id) else book.piece

    fun toggle(book: Book) {
        val p = player ?: return
        when {
            !isIn(book) -> {
                play(book, book.piece)
                if (!Store.data.bookTipShown) {
                    Store.edit { it.copy(bookTipShown = true) }
                    say("Tip: double-tap left or right of the book cover to skip 10 seconds.")
                }
            }
            now.playing -> p.pause()
            p.playbackState == Player.STATE_ENDED -> play(book, 0)
            else -> {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                p.play()
            }
        }
    }

    /** Reads aloud from [piece] on. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun play(book: Book, piece: Int) {
        coming = null
        chosen = Tab.Books
        chosenBook = book.id
        val args = Bundle().apply {
            putString(PlaybackService.EXTRA_BOOK, book.id)
            putInt(PlaybackService.EXTRA_PIECE, piece)
        }
        (player as? MediaController)?.sendCustomCommand(PlaybackService.OPEN_BOOK, args)
    }

    /** Moves without starting a book that is silent. */
    fun move(book: Book, piece: Int) {
        val to = piece.coerceIn(0, book.pieces - 1)
        if (isIn(book) && now.playing) play(book, to)
        else {
            if (isIn(book)) player?.clearMediaItems()
            Store.edit { saved -> saved.withBook(book.id) { it.copy(piece = to) } }
        }
    }

    /** Ten seconds, also into the next piece or the one before. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun skip(book: Book, forward: Boolean) {
        if (isIn(book)) send(if (forward) PlaybackService.FORWARD else PlaybackService.BACK)
        else move(book, piece(book) + if (forward) 1 else -1)
    }

    /** Sliding over the cover: any time forward or back. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun slide(book: Book, text: BookText, by: Long) {
        if (isIn(book)) {
            val forward = if (by < 0) PlaybackService.BACK else PlaybackService.FORWARD
            send(forward, Bundle().apply { putLong(PlaybackService.EXTRA_BY, abs(by)) })
        } else {
            move(book, text.pieceAt(text.millisecondsBefore(piece(book)) + by))
        }
    }

    /** All books get this voice. One that is being read carries on with it. */
    fun setVoice(id: String) {
        if (Store.data.voice == id) return
        Store.edit { it.copy(voice = id) }
        readAgain()
    }

    /** Starts the piece again, in the voice that is chosen now. */
    fun readAgain() {
        book?.let { if (isIn(it)) move(it, piece(it)) }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun send(command: SessionCommand, with: Bundle = Bundle.EMPTY) {
        (player as? MediaController)?.sendCustomCommand(command, with)
    }

    // The queue of videos

    /** Plays [from], with [videos] as the queue. */
    fun playList(list: VideoList, videos: List<Hit>, from: Hit, openVideo: (String) -> Unit) {
        Store.edit { saved ->
            saved.copy(
                videoQueue = VideoQueue(list.name, list.url, videos),
                lists = listOf(list) + saved.lists.filter { it.url != list.url }
            )
        }
        openVideo(from.url)
    }

    /** More of a long playlist has been read. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun extendQueue(source: String, videos: List<Hit>) {
        val queue = Store.data.videoQueue
        if (queue.source != source) return
        val more = videos.filter { it.url !in queue }
        if (more.isEmpty()) return
        Store.edit { it.copy(videoQueue = queue.copy(videos = queue.videos + more)) }
        send(PlaybackService.LINE_UP)
    }

    fun queueUp(video: Hit, openVideo: (String) -> Unit) {
        val clip = clip ?: return openVideo(video.url)
        val queue = Store.data.videoQueue
        if (video.url in queue || video.url == clip.url) {
            say("Already in the queue: ${video.title}.")
            return
        }
        val before = if (clip.url in queue) queue
        else VideoQueue(videos = listOf(Hit(clip.url, clip.title, clip.author, clip.duration)))
        setQueue(before.copy(videos = before.videos + video))
        say("Added to the queue: ${video.title}.")
    }

    fun unqueue(video: Hit) {
        val before = Store.data.videoQueue
        setQueue(before.copy(videos = before.videos.filter { it.url != video.url }))
        say("Removed ${video.title}.") { setQueue(before) }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun setQueue(queue: VideoQueue) {
        Store.edit { it.copy(videoQueue = queue) }
        send(PlaybackService.LINE_UP)
    }

    /** To the video [by] places further in the queue. */
    fun step(by: Int, openVideo: (String) -> Unit) {
        val queue = Store.data.videoQueue
        // Counts from the video on the screen, also while it is still being looked for.
        val here = queue.indexOf(coming?.url ?: clip?.url)
        val to = queue.videos.getOrNull(here + by) ?: return
        if (here < 0) return
        val p = player
        // The one that is ready starts at once.
        val ready = p != null && videoIsIn && coming == null && p.currentMediaItemIndex + by in 0 until p.mediaItemCount &&
            p.getMediaItemAt(p.currentMediaItemIndex + by).mediaId == to.url
        if (p != null && ready) {
            p.seekToDefaultPosition(p.currentMediaItemIndex + by)
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        } else {
            expect(to)
            openVideo(to.url)
        }
    }

    fun setSpeed(book: Book, speed: Float) {
        Store.edit { saved -> saved.withBook(book.id) { it.copy(speed = tidy(speed)) } }
        if (isIn(book)) player?.playbackParameters = PlaybackParameters(tidy(speed))
    }

    fun remove(book: Book) {
        if (isIn(book)) player?.clearMediaItems()
        val before = Store.data.books
        Store.edit { saved -> saved.copy(books = saved.books.filter { it.id != book.id }) }
        say("Removed ${book.title}.") { Store.edit { it.copy(books = before) } }
    }

    // Moving about

    fun toggle(shown: Shown, openVideo: (String) -> Unit) {
        val p = player ?: return
        if (!Playback.isVideo(shown.id)) choseMusic()
        when {
            shown.id == now.id && now.playing -> p.pause()
            shown.id == now.id -> {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition()
                p.play()
                showTip()
            }
            Playback.isVideo(shown.id) -> openVideo(shown.id)
            else -> bringMusic(play = true)
        }
    }

    private fun choseMusic() {
        coming = null
        chosen = Tab.Music
    }

    private fun showTip() {
        if (Store.data.tipShown) return
        Store.edit { it.copy(tipShown = true) }
        val what = if (videoIsIn) "picture" else "cover"
        say("Tip: double-tap left or right of the $what to skip 10 seconds.")
    }

    fun seek(shown: Shown, position: Long) {
        val to = position.coerceIn(0, shown.duration.coerceAtLeast(0))
        when {
            shown.id == now.id -> player?.seekTo(to)
            Playback.isVideo(shown.id) ->
                Store.edit { saved -> saved.withVideo(shown.id) { it.copy(position = to) } }
            else -> {
                rememberShownSong()
                Store.edit { it.copy(queue = it.queue.copy(position = to)) }
            }
        }
        refresh()
    }

    fun skip(shown: Shown, by: Long) = seek(shown, livePosition(shown) + by)

    fun livePosition(shown: Shown) =
        if (shown.id == now.id) player?.currentPosition ?: 0 else shown.left

    /** Makes sure there is a queue, for the very first song. */
    private fun rememberShownSong() {
        val song = song ?: return
        val queue = Store.data.queue
        if (queue.ids.getOrNull(queue.index) == song.id) return
        val ids = songsAround(song).map { it.id }
        Store.edit { it.copy(queue = it.queue.copy(ids = ids, index = ids.indexOf(song.id), position = 0)) }
    }

    /** Puts the queue back into the player, after a video or when the app has just opened. */
    private fun bringMusic(play: Boolean) {
        val p = player ?: return
        if (!songIsIn) {
            rememberShownSong()
            val queue = Store.data.queue
            val current = queue.ids.getOrNull(queue.index)
            val ids = queue.ids.filter { Library.song(it) != null }
            start(ids, ids.indexOf(current).coerceAtLeast(0), queue.position)
        }
        if (play) {
            p.play()
            showTip()
        }
        refresh()
    }

    private fun start(ids: List<String>, index: Int, position: Long) {
        val p = player ?: return
        if (ids.isEmpty()) return
        val queue = Store.data.queue
        p.repeatMode = queue.repeatMode
        p.shuffleModeEnabled = queue.shuffle
        p.setMediaItems(ids.map { MediaItem.Builder().setMediaId(it).build() }, index, position)
        p.prepare()
    }

    /** Plays a song, with the list it was chosen from as the queue. */
    fun play(songs: List<Song>, song: Song) {
        val p = player ?: return
        choseMusic()
        start(songs.map { it.id }, songs.indexOf(song), C.TIME_UNSET)
        p.play()
        showTip()
        val resume = Store.data.notes(song.id).position
        if (resume > 0) say("Carrying on from ${clock(resume)}.")
        refresh()
    }

    /** All of [songs], one after the other. */
    fun playAll(songs: List<Song>) {
        val first = songs.firstOrNull() ?: return
        Store.edit { it.copy(queue = it.queue.copy(shuffle = false)) }
        play(songs, first)
    }

    fun next() = move { it.seekToNext() }
    fun previous() = move { it.seekToPrevious() }

    private fun move(action: (Player) -> Unit) {
        bringMusic(play = true)
        player?.let(action)
        refresh()
    }

    // Queue

    fun jumpTo(index: Int) {
        bringMusic(play = true)
        player?.seekToDefaultPosition(index)
    }

    fun moveInQueue(from: Int, to: Int) {
        if (songIsIn) {
            player?.moveMediaItem(from, to)
            return
        }
        Store.edit { saved ->
            val queue = saved.queue
            val current = queue.ids.getOrNull(queue.index)
            val ids = queue.ids.toMutableList().apply { add(to, removeAt(from)) }
            saved.copy(queue = queue.copy(ids = ids, index = ids.indexOf(current).coerceAtLeast(0)))
        }
    }

    fun addToQueue(song: Song, next: Boolean) {
        rememberShownSong()
        if (songIsIn) {
            val p = player ?: return
            val at = if (next) p.currentMediaItemIndex + 1 else p.mediaItemCount
            p.addMediaItem(at, MediaItem.Builder().setMediaId(song.id).build())
        } else {
            Store.edit {
                val at = if (next) it.queue.index + 1 else it.queue.ids.size
                val ids = it.queue.ids.toMutableList().apply { add(at, song.id) }
                it.copy(queue = it.queue.copy(ids = ids))
            }
        }
        say(if (next) "Plays next: ${song.title}." else "Added to the queue: ${song.title}.")
    }

    fun setShuffle(on: Boolean) = changeOrder { it.copy(shuffle = on) }
    fun setRepeatSong(on: Boolean) = changeOrder { it.copy(repeatSong = on) }

    private fun changeOrder(change: (Queue) -> Queue) {
        Store.edit { it.copy(queue = change(it.queue)) }
        if (videoIsIn || bookIsIn) return
        player?.shuffleModeEnabled = Store.data.queue.shuffle
        player?.repeatMode = Store.data.queue.repeatMode
    }

    // Sound

    fun setPitch(song: Song, semitones: Int) =
        tune(song) { it.copy(pitch = semitones.coerceIn(-6, 6)) }

    fun setSpeed(song: Song, speed: Float) = tune(song) { it.copy(speed = tidy(speed)) }

    private fun tune(song: Song, change: (SongNotes) -> SongNotes) {
        Store.edit { it.withNotes(song.id, change) }
        val notes = Store.data.notes(song.id)
        if (now.id == song.id) {
            player?.playbackParameters =
                PlaybackParameters(notes.speed, Playback.pitchFactor(notes.pitch))
        }
    }

    fun setSpeed(video: Video, speed: Float) {
        Store.edit { saved -> saved.withVideo(video.url) { it.copy(speed = tidy(speed)) } }
        if (now.id == video.url) player?.playbackParameters = PlaybackParameters(tidy(speed))
    }

    private fun tidy(speed: Float) = ((speed * 20).roundToInt() / 20f).coerceIn(0.5f, 2f)

    fun setEqualizer(gains: List<Int>) {
        Playback.equalizer.value = gains
        Store.edit { it.copy(equalizer = gains) }
    }

    // The Lamp

    fun setLamp(on: Boolean) {
        Store.edit { it.copy(lamp = on) }
        Playback.lamp.value = on
        say(
            if (on) "The Lamp is on. When your phone lies still for 5 minutes, the sound slowly walks away. Move it and the sound comes back."
            else "The Lamp is off. The sound keeps playing while you sleep."
        )
    }

    /** What was playing when the listener fell asleep, for the rest of the day. */
    val asleep: Pair<Mark, Playable>?
        get() {
            val mark = Store.data.mark?.takeIf { System.currentTimeMillis() - it.at in 0..MARK_LASTS_MS } ?: return null
            return find(mark.id)?.let { mark to it }
        }

    fun forgetMark() = Store.edit { it.copy(mark = null) }

    /** Plays from a little before the place where the listener fell asleep. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun wake(mark: Mark, thing: Playable, watch: (Hit) -> Unit) {
        val from = (mark.position - Lamp.BEFORE_MS).coerceAtLeast(0)
        when (thing) {
            is Book -> play(thing, (Playback.pieceOf(mark.id) - 1).coerceAtLeast(0))
            is Video -> {
                Store.edit { saved -> saved.withVideo(thing.url) { it.copy(position = from) } }
                if (now.id == thing.url) player?.seekTo(from)
                watch(Hit(thing.url, thing.title, thing.author, thing.duration))
            }
            is Song -> {
                val queue = Store.data.queue.ids.filter { Library.song(it) != null }
                val ids = if (thing.id in queue) queue else songsAround(thing).map { it.id }
                // Or it would jump to where the sound stopped.
                Store.edit { saved -> saved.withNotes(thing.id) { it.copy(position = 0) } }
                choseMusic()
                start(ids, ids.indexOf(thing.id), from)
                player?.play()
            }
        }
        open = true
        forgetMark()
        refresh()
    }

    // A to B

    fun setA(shown: Shown) {
        bringMusic(play = false)
        val a = livePosition(shown)
        val b = loop(shown.id)?.b?.takeIf { it > a + SHORTEST_LOOP }
        Playback.loop.value = Loop(shown.id, a, b)
        if (b == null) say("Now press Set B where the part ends.")
    }

    fun setB(shown: Shown) {
        bringMusic(play = false)
        val a = loop(shown.id)?.a ?: 0
        // The very end is not a place the player passes, so stop just before it.
        val b = livePosition(shown).coerceAtMost(shown.duration - 200)
        if (b < a + SHORTEST_LOOP) {
            say("B must come after A.")
            return
        }
        repeat(shown, a, b)
    }

    private fun repeat(shown: Shown, a: Long, b: Long, name: String = "") {
        Playback.loop.value = Loop(shown.id, a, b)
        seek(shown, a)
        say("Repeating $name${if (name.isEmpty()) "" else ", "}${clock(a)} to ${clock(b)}.")
    }

    fun playPart(song: Song, part: Part) {
        val p = player ?: return
        choseMusic()
        if (now.id != song.id) {
            val songs = songsAround(song)
            start(songs.map { it.id }, songs.indexOf(song), part.a)
            p.play()
            refresh()
        }
        music?.let { playPart(it, part) }
    }

    fun playPart(shown: Shown, part: Part) {
        bringMusic(play = true)
        if (!now.playing) player?.play()
        repeat(shown, part.a, part.b, part.name)
    }

    fun clearLoop() {
        val old = Playback.loop.value
        Playback.loop.value = null
        say("A to B is off.") { if (old?.id == now.id) Playback.loop.value = old }
    }

    fun nudgeA(shown: Shown, by: Long) {
        val loop = loop(shown.id) ?: return
        val a = (loop.a + by).coerceIn(0, (loop.b ?: shown.duration) - SHORTEST_LOOP)
        Playback.loop.value = loop.copy(a = a)
        seek(shown, a)
    }

    fun nudgeB(shown: Shown, by: Long) {
        val loop = loop(shown.id) ?: return
        val b = ((loop.b ?: return) + by).coerceIn(loop.a + SHORTEST_LOOP, shown.duration - 200)
        Playback.loop.value = loop.copy(b = b)
        seek(shown, maxOf(loop.a, b - 3000)) // Hear the new ending
    }

    fun savePart(shown: Shown, name: String) {
        val loop = loop(shown.id) ?: return
        val part = Part(name, loop.a, loop.b ?: return)
        Store.edit { saved ->
            saved.withNotes(shown.id) { n -> n.copy(parts = n.parts.filter { it.name != name } + part) }
        }
        say("Saved $name with this song.")
    }

    fun deletePart(id: String, part: Part) {
        val before = Store.data.notes(id).parts
        Store.edit { saved -> saved.withNotes(id) { it.copy(parts = it.parts - part) } }
        say("Deleted ${part.name}.") {
            Store.edit { saved -> saved.withNotes(id) { it.copy(parts = before) } }
        }
    }

    private fun loop(id: String) = Playback.loop.value?.takeIf { it.id == id }

    private companion object {
        const val SHORTEST_LOOP = 1000L
        const val MARK_LASTS_MS = 18 * 3_600_000L
    }
}

internal fun clock(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
}

internal fun pitchText(semitones: Int) = when {
    semitones == 0 -> "Normal"
    semitones > 0 -> "+$semitones"
    else -> "−${-semitones}"
}

internal fun speedText(speed: Float) =
    if (speed == 1f) "Normal" else "%.2f".format(speed).trimEnd('0').trimEnd('.', ',') + "×"

/** "Pitch +2, 1.25×", or nothing when the song plays as it was made. */
internal fun changesText(notes: SongNotes) = listOfNotNull(
    "Pitch ${pitchText(notes.pitch)}".takeIf { notes.pitch != 0 },
    speedText(notes.speed).takeIf { notes.speed != 1f }
).joinToString()
