package com.elajazz.nightlisten

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Books that the phone's voice reads aloud. */
@Composable
fun BooksPage(
    remote: Remote,
    list: LazyListState,
    adding: Boolean,
    problem: String?,
    onAdd: () -> Unit,
    onAddVoice: () -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) = LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 10.dp, bottom = 20.dp)) {
    val books = Store.data.books
    item {
        val book = remote.book
        if (book == null) {
            FrontCard {
                Text("Listen to a book", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Note(
                    "Add a PDF or EPUB in English. Your phone's voice reads it aloud, " +
                        "also when the phone is locked, and it remembers where you stopped."
                )
            }
        } else {
            BookCard(book, remote, onAddVoice, open, controls)
        }
    }
    item {
        Row(
            Modifier.fillMaxWidth().padding(2.dp, 18.dp, 2.dp, 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "My books", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium
            )
            QuietButton(if (adding) "Reading it…" else "Add a book", R.drawable.ic_plus) { if (!adding) onAdd() }
        }
        if (adding) Note("A long book can take a minute.", Modifier.padding(horizontal = 2.dp))
        if (problem != null) {
            Note(
                problem,
                Modifier.padding(horizontal = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
                Night.Error
            )
        }
    }
    items(books, key = { it.id }) { book ->
        val current = book.id == remote.book?.id
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Button) { remote.play(book, remote.piece(book)) }
                    .padding(vertical = 9.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically
            ) {
                BookCover(book, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        book.title,
                        color = if (current) Night.Gold else Night.Ivory,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    val read = percent(book, remote.piece(book))
                    Note(
                        listOfNotNull(book.author.ifBlank { null }, if (read > 0) "$read% read" else "Not started")
                            .joinToString(" · "),
                        lines = 1
                    )
                }
            }
            IconTap(R.drawable.ic_close, "Remove ${book.title}", size = 18.dp) { remote.remove(book) }
        }
        HorizontalDivider(color = Night.Line)
    }
}

private fun percent(book: Book, piece: Int) = piece * 100 / (book.pieces - 1).coerceAtLeast(1)

/** "Chapter 3, 34%" */
internal fun placeText(book: Book, piece: Int): String {
    val chapter = BookShelf.ready(book.id)?.chapterAt(piece)?.title
    return listOfNotNull(chapter, "${percent(book, piece)}%").joinToString(", ")
}

@Composable
private fun BookCard(
    book: Book,
    remote: Remote,
    onAddVoice: () -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) = FrontCard {
    val text by produceState(BookShelf.ready(book.id), book.id) {
        value = BookShelf.ready(book.id) ?: withContext(Dispatchers.IO) {
            try {
                BookShelf.text(book.id)
            } catch (_: IOException) {
                null
            }
        }
    }
    val piece = remote.piece(book)
    val here = remote.isIn(book)
    val playing = here && remote.now.playing
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book, 72.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(
                book.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge
            )
            if (book.author.isNotBlank()) Note(book.author, lines = 1)
            text?.chapterAt(piece)?.let { Note(it.title, color = Night.Gold, lines = 1) }
        }
    }
    val missing by Speaker.missing.collectAsState()
    text?.let { words ->
        if (words.speech == Speech.Amharic && !Speaker.AMHARIC_VOICE) {
            Note(
                "Amharic books cannot be read aloud yet. The Amharic voice will come in a later update.",
                Modifier.padding(top = 14.dp), Night.Ivory, 3
            )
        } else if (missing && words.speech == Speech.English) {
            NoVoiceNote(onAddVoice)
        } else {
            words.pieces.getOrNull(piece)?.let {
                Text(
                    it,
                    Modifier.padding(top = 14.dp),
                    color = if (playing) Night.Ivory else Night.Muted,
                    maxLines = 9,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 27.sp)
                )
            }
            if (here && remote.now.error) {
                Note("The voice stopped. Press Play to try again.", Modifier.padding(top = 8.dp), Night.Error)
            }
        }
    }
    val last = (book.pieces - 1).coerceAtLeast(1)
    SeekBar("Place in the book", { piece.toLong() }, 0L..last, text = { "${percent(book, it.toInt())}%" }) {
        remote.move(book, it.toInt())
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Note("${percent(book, piece)}%", lines = 1)
        text?.let { Note(leftText(it.millisecondsLeft(piece, book.speed)), lines = 1) }
    }
    Row(
        controls.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        IconTap(R.drawable.ic_previous, "Back a few sentences") { remote.move(book, piece - 1) }
        PlayButton(playing) { remote.toggle(book) }
        IconTap(R.drawable.ic_next, "Forward a few sentences") { remote.move(book, piece + 1) }
    }
    ToolRow("Speed", R.drawable.ic_speed) {
        Stepper(
            "speed", speedText(book.speed),
            { remote.setSpeed(book, book.speed + it * 0.05f) },
            { open(Sheet.BookSpeed(book)) }
        )
    }
    HorizontalDivider(color = Night.Line)
    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
        val sleep by Playback.sleep.collectAsState()
        Extra(if (text?.pages == true) "Pages" else "Chapters", R.drawable.ic_queue, false, Modifier.weight(1f)) {
            open(Sheet.Chapters(book))
        }
        Extra(sleepText(sleep), R.drawable.ic_sleep, sleep != Sleep.Off, Modifier.weight(1f)) {
            open(Sheet.SleepTimer)
        }
    }
}

@Composable
private fun NoVoiceNote(onAddVoice: () -> Unit) = Column(
    Modifier.padding(top = 14.dp),
    Arrangement.spacedBy(10.dp)
) {
    Note(
        "This phone has no English voice yet. Google's free app “Speech Recognition & Synthesis” " +
            "has one. Install or open it, choose English, then come back here.",
        color = Night.Ivory,
        lines = 6
    )
    QuietButton("Get the English voice", onClick = onAddVoice)
}

/** "About 3 h 10 min left" */
internal fun leftText(milliseconds: Long): String {
    val minutes = milliseconds / 60_000
    return when {
        minutes < 1 -> "Less than a minute left"
        minutes < 60 -> "About $minutes min left"
        minutes < 600 -> "About ${minutes / 60} h ${minutes % 60 / 10 * 10} min left"
        else -> "About ${minutes / 60} h left"
    }
}
