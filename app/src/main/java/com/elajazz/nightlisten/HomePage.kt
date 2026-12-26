package com.elajazz.nightlisten

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a page can ask of the screen around it. */
class Ways(
    /** Plays something and opens the full-screen player. */
    val start: (Playable) -> Unit,
    /** Plays a video that may be new to the app, and opens the player. */
    val watch: (Hit) -> Unit,
    /** Finds a video without opening the player. */
    val find: (String) -> Unit,
    /** Opens a pasted link: a video, a playlist or both. */
    val link: (String) -> Unit,
    val playlist: (String) -> Unit,
    val sheet: (Sheet) -> Unit,
    val arrange: Arrange
)

/** The buttons and the place of something, the same for a song, a video and a book. */
class Moves(
    val playing: Boolean,
    val part: () -> Float,
    /** "1:18 of 4:05" */
    val text: () -> String,
    /** "3 min left" */
    val left: () -> String,
    val toggle: () -> Unit,
    val skip: (forward: Boolean) -> Unit
)

/** The words of a book, once they have been read from the disk. */
@Composable
fun wordsOf(book: Book): BookText? {
    val text by produceState(BookShelf.ready(book.id), book.id) {
        value = BookShelf.ready(book.id) ?: withContext(Dispatchers.IO) {
            try {
                BookShelf.text(book.id)
            } catch (_: IOException) {
                null
            }
        }
    }
    return text
}

/** [thing] must be the one that [Remote] has ready of its kind: its song, clip, coming video or book. */
@Composable
fun movesOf(thing: Playable, remote: Remote, find: (String) -> Unit): Moves {
    if (thing is Book) {
        val words = wordsOf(thing)
        val piece = remote.piece(thing)
        return Moves(
            remote.isIn(thing) && remote.now.playing,
            { piece / (thing.pieces - 1).coerceAtLeast(1).toFloat() },
            { placeText(thing, piece) },
            { words?.let { leftText(it.millisecondsLeft(piece, thing.speed)) } ?: readText(thing, piece) },
            { remote.toggle(thing) },
            { forward -> remote.skip(thing, forward) }
        )
    }
    val shown = when {
        thing is Song -> remote.music
        remote.coming != null -> Shown(thing.key, false, true, 0, (thing as Video).duration)
        else -> remote.video
    } ?: Shown(thing.key, false, false, 0, 0)
    return Moves(
        shown.playing,
        { if (shown.duration > 0) remote.position(shown) / shown.duration.toFloat() else 0f },
        {
            when {
                shown.live -> "Live"
                remote.coming?.url == shown.id && shown.duration <= 0 -> "One moment…"
                shown.duration <= 0 -> clock(remote.position(shown))
                else -> "${clock(remote.position(shown))} of ${clock(shown.duration)}"
            }
        },
        { if (shown.duration > 0) minutesLeft(shown.duration - remote.position(shown)) else thing.by },
        { remote.toggle(shown, find) },
        { forward -> remote.skip(shown, if (forward) Playback.SKIP_MS else -Playback.SKIP_MS) }
    )
}

/** "1 h 5 min left" */
internal fun minutesLeft(milliseconds: Long): String {
    val minutes = ((milliseconds + 30_000) / 60_000).coerceAtLeast(1)
    val rest = if (minutes % 60 > 0) "${minutes % 60} min " else ""
    return if (minutes >= 60) "${minutes / 60} h ${rest}left" else "${rest}left"
}

internal fun greeting(hour: Int) = when (hour) {
    in 0..4 -> "Good night"
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

private fun kindName(thing: Playable) = when (thing) {
    is Song -> "Song"
    is Video -> "Video"
    is Book -> "Book"
}

/** Songs, videos and books for the small tiles: what was played before, then what is new here. */
internal fun tiles(saved: Saved, songs: List<Song>, shown: List<Playable>, find: (String) -> Playable?): List<Playable> {
    val newest = songs.sortedByDescending { it.since }
    val others = (0 until MOST_TILES).flatMap {
        listOfNotNull(newest.getOrNull(it), saved.videos.getOrNull(it), saved.books.getOrNull(it))
    }
    val keys = shown.map { it.key }
    val all = (saved.recent.mapNotNull(find) + others).distinctBy { it.key }.filter { it.key !in keys }
    return all.take(MOST_TILES).let { it.take(it.size / 2 * 2) }
}

private const val MOST_TILES = 6

@Composable
fun HomePage(
    remote: Remote,
    list: LazyListState,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onAddBook: () -> Unit,
    ways: Ways
) = LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 28.dp)) {
    val saved = Store.data
    val all = Library.songs
    val songs = visible(all, saved.hidden)
    val big = remote.unfinished
    item { PageTop(greeting(LocalTime.now().hour)) }
    if (big.isEmpty()) {
        item { Start(remote, mayRead, onAllow, onAddBook) }
        return@LazyColumn
    }
    remote.asleep?.let { (mark, thing) ->
        item { MorningCard(mark, thing, remote, ways) }
    }
    item {
        Text(
            "Continue listening", Modifier.edges().padding(bottom = 14.dp),
            color = Night.Muted,
            style = MaterialTheme.typography.bodyLarge
        )
        Shelf { items(big, key = { it.key }) { BigCard(it, remote, ways) } }
    }
    item {
        val small = remember(saved.recent, saved.videos, saved.books, songs, big.map { it.key }) {
            tiles(saved, songs, big, remote::find)
        }
        Column(Modifier.edges().padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            small.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { Tile(it, Modifier.weight(1f)) { ways.start(it) } }
                }
            }
        }
    }
    val parts = savedParts(all, saved)
    if (parts.isNotEmpty()) {
        item {
            Heading("Parts you repeat")
            Shelf {
                items(parts) { (song, part) ->
                    PartCard(song, part, Modifier.width(226.dp)) {
                        remote.playPart(song, part)
                        remote.open = true
                    }
                }
            }
        }
    }
    if (saved.playlists.isNotEmpty()) {
        item {
            Heading("Your playlists")
            Shelf {
                items(saved.playlistNames) { name ->
                    PlaylistTile(name, Modifier.width(158.dp)) { ways.playlist(name) }
                }
            }
        }
    }
    if (all.isEmpty() && !mayRead) {
        item { FindSongs(onAllow, Modifier.edges().padding(top = 28.dp)) }
    }
    if (saved.videos.isNotEmpty()) {
        item {
            Heading("Videos")
            Shelf { items(saved.videos.take(10), key = { it.url }) { VideoCard(it) { ways.start(it) } } }
        }
    }
    if (saved.books.isNotEmpty()) {
        item {
            Heading("Books")
            Shelf {
                items(saved.books, key = { it.id }) { book ->
                    Column(
                        Modifier.width(128.dp).clickable(role = Role.Button, onClickLabel = "Open ${book.title}") {
                            ways.start(book)
                        }
                    ) {
                        BookFront(book, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(9.dp))
                        Name(readText(book, remote.piece(book)))
                    }
                }
            }
        }
    }
}

/** After a night with [Lamp]: back to the last thing heard, in one tap. */
@Composable
private fun MorningCard(mark: Mark, thing: Playable, remote: Remote, ways: Ways) =
    FrontCard(Modifier.edges().padding(bottom = 24.dp)) {
        val time = Instant.ofEpochMilli(mark.at).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("H:mm"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_lamp_on), null, Modifier.size(26.dp), Night.Gold)
            Text(
                "You fell asleep at about $time", Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium
            )
            IconTap(R.drawable.ic_close, "Close", tint = Night.Muted, onClick = remote::forgetMark)
        }
        val words = if (thing is Book) wordsOf(thing)?.pieces?.getOrNull(Playback.pieceOf(mark.id)) else null
        Row(
            Modifier.padding(top = 10.dp, bottom = 14.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically
        ) {
            Cover(thing, 52.dp, 9.dp)
            Column {
                Name(thing.title)
                Note(
                    when {
                        words != null -> "“$words”"
                        thing is Book -> placeText(thing, Playback.pieceOf(mark.id))
                        else -> "The last you heard was at ${clock(mark.position)}"
                    },
                    lines = 2
                )
            }
        }
        Pill("Continue from there", R.drawable.ic_play, gold = true) { remote.wake(mark, thing, ways.watch) }
    }

/** The first time, when there is nothing to play yet. */
@Composable
private fun Start(remote: Remote, mayRead: Boolean, onAllow: () -> Unit, onAddBook: () -> Unit) =
    Column(Modifier.edges(), Arrangement.spacedBy(12.dp)) {
        if (!mayRead) FindSongs(onAllow)
        FrontCard {
            Text("Watch or just listen", style = MaterialTheme.typography.headlineMedium)
            Note(
                "Search YouTube, or press Share in YouTube and choose NightListen. " +
                    "The sound carries on when you lock the phone.",
                Modifier.padding(top = 6.dp, bottom = 14.dp)
            )
            Pill("Search YouTube", R.drawable.ic_search, gold = true) { remote.tab = Tab.Video }
        }
        FrontCard {
            Text("Listen to a book", style = MaterialTheme.typography.headlineMedium)
            Note(
                "Add a PDF or EPUB in English, and your phone's voice reads it aloud.",
                Modifier.padding(top = 6.dp, bottom = 14.dp)
            )
            Pill("Add a book", R.drawable.ic_plus, gold = true, onClick = onAddBook)
        }
    }

@Composable
fun FindSongs(onAllow: () -> Unit, modifier: Modifier = Modifier) = FrontCard(modifier) {
    Text("Your music goes here", style = MaterialTheme.typography.headlineMedium)
    Note(
        "NightListen can play the songs on this phone. Android asks you to allow that first.",
        Modifier.padding(top = 6.dp, bottom = 14.dp)
    )
    Pill("Find my songs", R.drawable.ic_music, gold = true, onClick = onAllow)
}

/** One line of text in the weight of a title. */
@Composable
fun Name(text: String, modifier: Modifier = Modifier, color: Color = Night.Ivory, lines: Int = 1) = Text(
    text, modifier,
    color = color,
    fontWeight = FontWeight.SemiBold,
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp)
)

@Composable
private fun BigCard(thing: Playable, remote: Remote, ways: Ways) {
    val moves = movesOf(thing, remote, ways.find)
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .width(280.dp)
            .aspectRatio(0.94f)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = "Open ${thing.title}") { ways.start(thing) }
    ) {
        Picture(artOf(thing, 300.dp), Modifier.fillMaxSize())
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(0f to Color(0x0005080E), 0.62f to Color(0xE005080E), 1f to Color(0xE005080E))
                )
                .padding(16.dp, 58.dp, 16.dp, 16.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.Bottom
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    thing.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 27.sp)
                )
                Note("${kindName(thing)}, ${moves.left().replaceFirstChar(Char::lowercase)}", Modifier.padding(top = 3.dp), Night.Ivory, 1)
                ProgressLine(Modifier.padding(top = 11.dp), to = moves.part)
            }
            PlayButton(moves.playing, 52.dp, title = thing.title, onClick = moves.toggle)
        }
    }
}

@Composable
private fun Tile(thing: Playable, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier
        .height(62.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(Night.Card)
        .clickable(role = Role.Button, onClick = onClick),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically
) {
    Cover(thing, 62.dp, 0.dp)
    Column(Modifier.padding(end = 8.dp)) {
        Text(
            thing.title,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 16.sp)
        )
        Note(kindName(thing), lines = 1)
    }
}

@Composable
private fun VideoCard(video: Video, onClick: () -> Unit) =
    Column(Modifier.width(262.dp).clickable(role = Role.Button, onClick = onClick)) {
        Picture(videoArt(video.url, 262.dp), Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(PictureShape))
        Spacer(Modifier.height(9.dp))
        Name(video.title)
        Note(listOfNotNull(video.author, clock(video.duration).takeIf { video.duration > 0 }).joinToString(), lines = 1)
    }

/** The saved parts of all songs. */
internal fun savedParts(songs: List<Song>, saved: Saved) =
    songs.flatMap { song -> saved.notes(song.id).parts.map { song to it } }

/** A saved part, with its place in the song. */
@Composable
fun PartCard(song: Song, part: Part, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(
    modifier
        .clip(PictureShape)
        .background(Night.Card)
        .clickable(role = Role.Button, onClickLabel = "Repeat ${part.name}", onClick = onClick)
        .padding(12.dp)
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song, 52.dp, 9.dp)
        Column {
            Name(part.name)
            Note(song.title, lines = 1)
        }
    }
    val length = song.duration.coerceAtLeast(1).toFloat()
    ProgressLine(Modifier.padding(top = 12.dp, bottom = 6.dp), { part.a / length }) { part.b / length }
    Note("${clock(part.a)} to ${clock(part.b)}", color = Night.Gold, lines = 1)
}

/** A playlist of songs, with the covers of the first three. */
@Composable
fun PlaylistTile(name: String, modifier: Modifier, onClick: () -> Unit) {
    val songs = Store.data.playlists[name].orEmpty().mapNotNull(Library::song)
    Column(modifier.clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onClick)) {
        Collage(songs, Modifier.fillMaxWidth().aspectRatio(1f).clip(PictureShape))
        Spacer(Modifier.height(9.dp))
        Name(name)
        Note(countText(songs.size), lines = 1)
    }
}

internal fun countText(songs: Int) = if (songs == 1) "1 song" else "$songs songs"

/** The covers of the first songs together. */
@Composable
fun Collage(songs: List<Song>, modifier: Modifier) {
    @Composable
    fun One(song: Song, width: Dp, at: Modifier) = Picture(artOf(song, width), at)
    when (songs.size) {
        0 -> Box(modifier.background(Night.Card), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_music), null, Modifier.size(34.dp), Night.Muted)
        }
        1, 2 -> One(songs[0], 160.dp, modifier)
        else -> Row(modifier, Arrangement.spacedBy(3.dp)) {
            One(songs[0], 160.dp, Modifier.weight(2f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                One(songs[1], 60.dp, Modifier.weight(1f).fillMaxWidth())
                One(songs[2], 60.dp, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}
