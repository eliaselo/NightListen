package com.elajazz.nightlisten

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

enum class View { Songs, Favourites, Artists, Albums, Folders, Playlists }

/** Songs under one heading. The list without headings is one group with no name. */
data class Group(val name: String?, val songs: List<Song>)

internal fun groups(songs: List<Song>, view: View, search: String, saved: Saved): List<Group> {
    val words = search.trim().lowercase()
    val found = songs.filter { "${it.title} ${it.artist} ${it.album}".lowercase().contains(words) }
    fun by(key: (Song) -> String) =
        found.groupBy(key).toSortedMap(String.CASE_INSENSITIVE_ORDER).map { Group(it.key, it.value) }
    return when (view) {
        View.Songs -> listOf(Group(null, found))
        View.Favourites -> listOf(Group(null, found.filter { saved.notes(it.id).favourite }))
        View.Artists -> by { it.artist }
        View.Albums -> by { it.album }
        View.Folders -> by { it.folder }
        View.Playlists -> {
            val byId = found.associateBy { it.id }
            saved.playlists.map { (name, ids) -> Group(name, ids.mapNotNull(byId::get)) }
        }
    }
}

@Composable
fun MusicPage(
    remote: Remote,
    list: LazyListState,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onAdd: () -> Unit,
    adding: Boolean,
    open: (Sheet) -> Unit,
    controls: Modifier
) {
    var search by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf(View.Songs) }
    val songs = Library.songs
    val saved = Store.data
    val groups = remember(songs, view, search, saved.songs, saved.playlists) {
        groups(songs, view, search, saved)
    }
    val currentId = remote.song?.id
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 10.dp, bottom = 20.dp)) {
        item {
            val song = remote.song
            val shown = remote.music
            if (song != null && shown != null) MusicCard(song, shown, remote, open, controls)
            else Welcome(mayRead, onAllow)
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(2.dp, 18.dp, 2.dp, 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "My music", Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium
                )
                QuietButton(if (adding) "Adding…" else "Add songs", R.drawable.ic_plus) {
                    if (!adding) onAdd()
                }
            }
            if (songs.isNotEmpty() && !mayRead) AllowRow(onAllow)
            if (songs.isNotEmpty()) {
                val focus = LocalFocusManager.current
                Field(
                    search, { search = it }, "Search my music", Modifier.fillMaxWidth(),
                    onDone = { focus.clearFocus() }
                )
                Row(
                    Modifier.padding(vertical = 10.dp).horizontalScroll(rememberScrollState()),
                    Arrangement.spacedBy(6.dp)
                ) {
                    View.entries.forEach { Chip(it.name, it == view) { view = it } }
                }
            }
        }
        for (group in groups) {
            if (group.name != null) {
                item { GroupHeading(group.name, view == View.Playlists, remote) }
            }
            items(group.songs.chunked(2)) { pair ->
                Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
                    for (song in pair) {
                        SongTile(song, song.id == currentId, Modifier.weight(1f), { remote.play(group.songs, song) }) {
                            open(Sheet.SongMenu(song, group.name.takeIf { view == View.Playlists }))
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (songs.isNotEmpty() && groups.all { it.songs.isEmpty() }) {
            item {
                Note(
                    when {
                        search.isNotBlank() -> "No songs found."
                        view == View.Favourites -> "Press the heart on a song to keep it here."
                        view == View.Playlists ->
                            "To make a playlist, press the three dots on a song."
                        else -> "No songs found."
                    },
                    Modifier.padding(2.dp, 10.dp)
                )
            }
        }
    }
}

@Composable
private fun Welcome(mayRead: Boolean, onAllow: () -> Unit) = FrontCard {
    Text("Your music goes here", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    if (!Library.loaded) {
        Note("Looking for songs…")
    } else if (mayRead) {
        Note("No songs were found on this phone. Press Add songs to choose them, also from Google Drive.")
    } else {
        Note("NightListen can play the songs on this phone. Android asks you to allow that first.")
        Spacer(Modifier.height(12.dp))
        QuietButton("Find my songs", R.drawable.ic_music, onClick = onAllow)
    }
}

@Composable
private fun AllowRow(onAllow: () -> Unit) = Row(
    Modifier.padding(bottom = 10.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically
) {
    Note("Only added songs are shown.", Modifier.weight(1f))
    QuietButton("Find my songs", onClick = onAllow)
}

@Composable
private fun GroupHeading(name: String, playlist: Boolean, remote: Remote) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        name, Modifier.weight(1f).padding(horizontal = 2.dp).semantics { heading() },
        color = Night.Gold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleSmall
    )
    if (playlist) {
        IconTap(R.drawable.ic_close, "Delete playlist $name", size = 18.dp) {
            val before = Store.data.playlists
            Store.edit { it.copy(playlists = it.playlists - name) }
            remote.say("Deleted the playlist $name.") { Store.edit { it.copy(playlists = before) } }
        }
    }
}

@Composable
private fun SongTile(song: Song, current: Boolean, modifier: Modifier, onPlay: () -> Unit, onMenu: () -> Unit) {
    val notes = Store.data.notes(song.id)
    Column(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClickLabel = "Play ${song.title}", onClick = onPlay)
                .padding(6.dp),
            Alignment.Center
        ) {
            val width = maxWidth
            if (current) Box(Modifier.size(width).border(3.dp, Night.Bright, CircleShape))
            Cover(song, width - 12.dp)
            Box(Modifier.align(Alignment.BottomEnd), Alignment.Center) {
                Box(Modifier.size(38.dp).background(Night.Canvas, CircleShape))
                Heart(notes.favourite, song.title) { toggleFavourite(song) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onPlay).padding(start = 8.dp)
            ) {
                Text(
                    song.title,
                    color = if (current) Night.Gold else Night.Ivory,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall
                )
                Note("${clock(song.duration)} · ${song.artist}", lines = 1)
                val stopped = "Stopped at ${clock(notes.position)}".takeIf { notes.position > 0 && !current }
                val more = listOfNotNull(changesText(notes).ifEmpty { null }, stopped).joinToString(" · ")
                if (more.isNotEmpty()) Note(more, color = Night.Gold, lines = 1)
            }
            IconTap(R.drawable.ic_more, "More for ${song.title}", Modifier.width(40.dp), onClick = onMenu)
        }
    }
}

private fun toggleFavourite(song: Song) =
    Store.edit { saved -> saved.withNotes(song.id) { it.copy(favourite = !it.favourite) } }

@Composable
private fun MusicCard(
    song: Song,
    shown: Shown,
    remote: Remote,
    open: (Sheet) -> Unit,
    controls: Modifier
) = Column {
    val notes = Store.data.notes(song.id)
    val loop = Playback.loop.collectAsState().value?.takeIf { it.id == song.id }
    var preview by remember { mutableStateOf<Long?>(null) }
    val length = shown.duration.coerceAtLeast(1)
    fun at(part: Float) = (part * length).toLong()
    val position = { preview ?: remote.position(shown) }
    SoundRing(
        song.id, songArt(song, 220.dp), shown.playing,
        place = { (position() / length.toFloat()).coerceIn(0f, 1f) },
        label = "Position",
        placeText = { clock(at(it)) },
        onPreview = { preview = it?.let(::at) },
        onSeek = { remote.seek(shown, at(it)) },
        section = loop?.let {
            val end = it.b ?: position().coerceAtLeast(it.a)
            (it.a / length.toFloat()).coerceIn(0f, 1f)..(end / length.toFloat()).coerceIn(0f, 1f)
        }
    ) { modifier, picture ->
        SwipeZone(shown, remote, modifier, CircleShape, { preview = it }, picture)
    }
    Titles(song.title, song.artist, changesText(notes)) {
        Heart(notes.favourite, song.title) { toggleFavourite(song) }
    }
    SeekBar("Position bar", { remote.position(shown) }, 0..shown.duration, loop, preview, onDrag = { preview = it }) {
        remote.seek(shown, it)
    }
    Ends(clock(position()), clock(shown.duration))
    if (shown.error) {
        Note("This file cannot be played.", Modifier.align(Alignment.CenterHorizontally), Night.Error, 1)
    }
    Row(
        controls.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
        Arrangement.SpaceEvenly,
        Alignment.CenterVertically
    ) {
        IconTap(R.drawable.ic_previous, "Previous song") { remote.previous() }
        Skip(forward = false) { remote.skip(shown, -Playback.SKIP_MS) }
        PlayButton(shown.playing, 72.dp) { remote.toggle(shown) {} }
        Skip(forward = true) { remote.skip(shown, Playback.SKIP_MS) }
        IconTap(R.drawable.ic_next, "Next song") { remote.next() }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val b = loop?.b
        val equal = Modifier.weight(1f)
        BoxButton(
            loop?.let { "A  ${clock(it.a)}" } ?: "Set A", equal, R.drawable.ic_repeat,
            color = if (loop != null) Color.White else Night.Icon,
            edge = if (loop != null) Color.White else Night.Line
        ) { remote.setA(shown) }
        BoxButton(
            b?.let { "B  ${clock(it)}" } ?: "Set B", equal, R.drawable.ic_repeat,
            color = if (b != null) Color.White else Night.Icon,
            edge = if (b != null) Color.White else Night.Line
        ) { remote.setB(shown) }
        if (loop != null) {
            IconTap(R.drawable.ic_close, "Clear A and B", tint = Night.Muted, size = 18.dp) { remote.clearLoop() }
        }
    }
    if (notes.parts.isNotEmpty()) {
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            Arrangement.spacedBy(6.dp)
        ) {
            notes.parts.forEach { part ->
                Chip(part.name, loop?.a == part.a && loop.b == part.b) { remote.playPart(shown, part) }
            }
        }
    }
    if (loop != null) CloseUp(loop, shown, notes, remote)
    if (Playback.PITCH_CHANGER) {
        ToolRow("Pitch", R.drawable.ic_pitch) {
            Stepper("pitch", pitchText(notes.pitch), { open(Sheet.PitchChoice(song)) }) {
                remote.setPitch(song, notes.pitch + it)
            }
        }
    }
    val equalizer by Playback.equalizer.collectAsState()
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        SpeedButton(notes.speed, Modifier.weight(1f)) { open(Sheet.SongSpeed(song)) }
        SleepButton(Modifier.weight(1f), open)
    }
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        Extra("Equalizer", R.drawable.ic_equalizer, equalizer.any { it != 0 }, Modifier.weight(1f)) {
            open(Sheet.Equalizer)
        }
        Extra("Queue", R.drawable.ic_queue, false, Modifier.weight(1f)) { open(Sheet.SongQueue) }
    }
}

@Composable
fun SpeedButton(speed: Float, modifier: Modifier, onClick: () -> Unit) =
    Extra(if (speed == 1f) "Speed" else "Speed ${speedText(speed)}", R.drawable.ic_speed, speed != 1f, modifier, onClick)

@Composable
fun SleepButton(modifier: Modifier, open: (Sheet) -> Unit) {
    val sleep by Playback.sleep.collectAsState()
    Extra(sleepText(sleep), R.drawable.ic_sleep, sleep != Sleep.Off, modifier) { open(Sheet.SleepTimer) }
}

internal fun sleepText(sleep: Sleep) = when (sleep) {
    Sleep.Off -> "Sleep"
    Sleep.EndOfSong -> "At end"
    is Sleep.At -> {
        val left = (sleep.end - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        "${ceil(left / 60_000.0).toInt()} min"
    }
}

@Composable
fun Extra(text: String, icon: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
    BoxButton(
        text, modifier, icon,
        color = if (on) Night.Gold else Night.Icon,
        edge = if (on) Night.LitEdge else Night.Line,
        fill = if (on) Night.Lit else Night.Input,
        onClick = onClick
    )

/** The part around A and B, stretched out, because one finger cannot hit a second in a sermon. */
@Composable
private fun CloseUp(loop: Loop, shown: Shown, notes: SongNotes, remote: Remote) {
    val shape = RoundedCornerShape(14.dp)
    val range by remember(loop, shown) {
        derivedStateOf { closeUp(loop, remote.position(shown), shown.duration) }
    }
    Column(
        Modifier
            .padding(top = 4.dp, bottom = 8.dp)
            .fillMaxWidth()
            .background(Night.Panel, shape)
            .border(1.dp, Night.Line, shape)
            .padding(10.dp, 8.dp, 10.dp, 10.dp)
    ) {
        Note("Close-up: ${clock(range.first)} to ${clock(range.last)}")
        SeekBar("Close-up position", { remote.position(shown) }, range, loop) { remote.seek(shown, it) }
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
            Nudge("A", Modifier.weight(1f)) { remote.nudgeA(shown, it) }
            if (loop.b != null) Nudge("B", Modifier.weight(1f)) { remote.nudgeB(shown, it) }
            else Spacer(Modifier.weight(1f))
        }
        if (loop.b == null) return@Column
        val saved = notes.parts.find { it.a == loop.a && it.b == loop.b }
        if (saved != null) {
            Row(
                Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Note("Saved as ${saved.name}.", Modifier.weight(1f), lines = 1)
                QuietButton("Delete") { remote.deletePart(shown.id, saved) }
            }
            return@Column
        }
        var name by rememberSaveable(shown.id, notes.parts.size) {
            mutableStateOf("Part ${notes.parts.size + 1}")
        }
        val focus = LocalFocusManager.current
        val save = {
            remote.savePart(shown, name.trim().ifEmpty { "Part" })
            focus.clearFocus()
        }
        Row(
            Modifier.padding(top = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically
        ) {
            Field(name, { name = it.take(24) }, "Name of this section", Modifier.weight(1f), onDone = save)
            QuietButton("Save", onClick = save)
        }
    }
}

internal fun closeUp(loop: Loop, position: Long, duration: Long): LongRange {
    if (loop.b == null) {
        val end = maxOf(loop.a + 25_000, position + 5_000)
        return (loop.a - 5_000).coerceAtLeast(0)..end.coerceAtMost(duration)
    }
    val margin = maxOf(3_000, (loop.b - loop.a) / 4)
    return (loop.a - margin).coerceAtLeast(0)..(loop.b + margin).coerceAtMost(duration)
}

@Composable
private fun Nudge(name: String, modifier: Modifier, onNudge: (Long) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.background(Night.Input, shape).border(1.dp, Night.Line, shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NudgeButton("−1 s", "$name 1 second earlier") { onNudge(-1000) }
        Text(
            name, Modifier.weight(1f),
            color = Night.Blue,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        NudgeButton("+1 s", "$name 1 second later") { onNudge(1000) }
    }
}

@Composable
private fun NudgeButton(text: String, label: String, onClick: () -> Unit) = BoxButton(
    text, Modifier.width(54.dp),
    color = Night.Ivory,
    edge = Night.Input,
    label = label,
    onClick = onClick
)
