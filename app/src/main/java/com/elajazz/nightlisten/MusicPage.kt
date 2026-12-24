package com.elajazz.nightlisten

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class View(val label: String) {
    Songs("Songs"), Favourites("Favourites"), Playlists("Playlists"), Parts("A-B"),
    Artists("Artists"), Albums("Albums"), Folders("Folders")
}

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
        View.Parts -> listOf(Group(null, found.filter { saved.notes(it.id).parts.isNotEmpty() }))
        View.Artists -> by { it.artist }
        View.Albums -> by { it.album }
        View.Folders -> by { it.folder }
        View.Playlists -> {
            val byId = found.associateBy { it.id }
            saved.playlists.map { (name, ids) -> Group(name, ids.mapNotNull(byId::get)) }
        }
    }
}

/** The songs, with everything that finds them. [playlist] is the one that is open. */
@Composable
fun MusicPage(
    remote: Remote,
    list: LazyListState,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onAdd: () -> Unit,
    adding: Boolean,
    playlist: String?,
    onPlaylist: (String?) -> Unit,
    ways: Ways
) {
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf(View.Songs) }
    val songs = Library.songs
    val saved = Store.data
    val play = { all: List<Song>, song: Song ->
        // A tap on the song that is playing only shows it.
        if (remote.now.id != song.id || !remote.now.playing) remote.play(all, song)
        remote.open = true
    }
    if (playlist != null && playlist in saved.playlists) {
        BackHandler { onPlaylist(null) }
        PlaylistPage(playlist, remote, { onPlaylist(null) }, play, ways)
        return
    }
    val groups = remember(songs, view, search, saved.songs, saved.playlists) {
        groups(songs, view, search.orEmpty(), saved)
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 28.dp)) {
        item {
            PageTop("Music") { Pill(if (adding) "Adding…" else "Add songs", R.drawable.ic_plus) { if (!adding) onAdd() } }
        }
        if (songs.isEmpty()) {
            item { NoSongs(mayRead, onAllow) }
            return@LazyColumn
        }
        item {
            if (!mayRead) AllowRow(onAllow)
            search?.let { words -> SearchField(words, { search = it }) }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).edges(),
                Arrangement.spacedBy(8.dp)
            ) {
                View.entries.forEach { Chip(it.label, it == view) { view = it } }
                if (search == null) Pill("Search", R.drawable.ic_search) { search = "" }
            }
        }
        when (view) {
            View.Playlists -> playlists(groups.mapNotNull { it.name }) { onPlaylist(it) }
            View.Parts -> items(savedParts(groups.flatMap { it.songs }, saved)) { (song, part) ->
                PartCard(song, part, Modifier.edges().padding(top = 12.dp).fillMaxWidth()) {
                    remote.playPart(song, part)
                    remote.open = true
                }
            }
            else -> {
                if (view == View.Songs && search.isNullOrBlank() && songs.size > 3) {
                    item { JustAdded(songs, play) }
                }
                for (group in groups) {
                    if (group.name != null) item { Heading(group.name, 24.dp) }
                    else if (group.songs.isNotEmpty()) item { PlayAll(remote, group.songs) }
                    items(group.songs) { SongRow(it, remote, null, ways) { play(group.songs, it) } }
                }
            }
        }
        if (groups.all { it.songs.isEmpty() } && (view != View.Playlists || groups.isEmpty())) {
            item { Note(nothing(view, search), Modifier.edges().padding(top = 20.dp)) }
        }
    }
}

private fun nothing(view: View, search: String?) = when {
    !search.isNullOrBlank() -> "No songs found."
    view == View.Favourites -> "Press the heart on a song to keep it here."
    view == View.Playlists -> "To make a playlist, press the three dots on a song."
    view == View.Parts -> "Open a song and press Set A and Set B to repeat a part. Parts you save are kept here."
    else -> "No songs found."
}

private fun LazyListScope.playlists(names: List<String>, onOpen: (String) -> Unit) {
    items(names.chunked(2)) { pair ->
        Row(Modifier.edges().padding(top = 20.dp), Arrangement.spacedBy(14.dp)) {
            for (name in pair) PlaylistTile(name, Modifier.weight(1f)) { onOpen(name) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SearchField(words: String, onChange: (String?) -> Unit) {
    val focus = LocalFocusManager.current
    val asked = remember { FocusRequester() }
    var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!ready) asked.requestFocus()
        ready = true
    }
    BackHandler { onChange(null) }
    Field(
        words, onChange, "Search my music",
        Modifier.edges().fillMaxWidth().padding(bottom = 14.dp).focusRequester(asked),
        trailing = { IconTap(R.drawable.ic_close, "Close search", size = 18.dp) { onChange(null) } },
        onDone = { focus.clearFocus() }
    )
}

@Composable
private fun NoSongs(mayRead: Boolean, onAllow: () -> Unit) = when {
    !Library.loaded -> Note("Looking for songs…", Modifier.edges())
    mayRead -> FrontCard(Modifier.edges()) {
        Text("Your music goes here", style = MaterialTheme.typography.headlineMedium)
        Note(
            "No songs were found on this phone. Press Add songs to choose them, also from Google Drive.",
            Modifier.padding(top = 6.dp)
        )
    }
    else -> FindSongs(onAllow, Modifier.edges())
}

@Composable
private fun AllowRow(onAllow: () -> Unit) = Row(
    Modifier.edges().padding(bottom = 14.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically
) {
    Note("Only added songs are shown.", Modifier.weight(1f))
    QuietButton("Find my songs", onClick = onAllow)
}

@Composable
private fun JustAdded(songs: List<Song>, play: (List<Song>, Song) -> Unit) = Column {
    val newest = remember(songs) { songs.sortedByDescending { it.since }.take(8) }
    Heading("Just added", 24.dp)
    Shelf {
        items(newest, key = { it.id }) { song ->
            Column(Modifier.width(158.dp).clickable(role = Role.Button) { play(newest, song) }) {
                Cover(song, 158.dp, 14.dp)
                Name(song.title, Modifier.padding(top = 9.dp))
                Note(song.artist, lines = 1)
            }
        }
    }
}

@Composable
private fun PlayAll(remote: Remote, songs: List<Song>) = Row(
    Modifier.edges().padding(top = 18.dp, bottom = 10.dp),
    Arrangement.spacedBy(10.dp)
) {
    BigButton("Play all", R.drawable.ic_play, true, Modifier.weight(1f)) { remote.playAll(songs); remote.open = true }
    BigButton("Shuffle", R.drawable.ic_shuffle, false, Modifier.weight(1f)) {
        remote.playAll(songs.shuffled())
        remote.open = true
    }
}

@Composable
fun BigButton(text: String, icon: Int, gold: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (gold) Night.OnGold else Night.Ivory
    Row(
        modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (gold) Night.Gold else Night.Card)
            .clickable(role = Role.Button, onClick = onClick),
        Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), color)
        Text(text, color = color, maxLines = 1, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PlaylistPage(
    name: String,
    remote: Remote,
    onClose: () -> Unit,
    play: (List<Song>, Song) -> Unit,
    ways: Ways
) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
    val songs = Store.data.playlists[name].orEmpty().mapNotNull(Library::song)
    item {
        Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(R.drawable.ic_arrow_back, "Close the playlist", tint = Night.Ivory, onClick = onClose)
            Column(Modifier.weight(1f)) {
                Text(
                    name, Modifier.semantics { heading() },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge
                )
                Note(countText(songs.size), lines = 1)
            }
            IconTap(R.drawable.ic_close, "Delete playlist $name", tint = Night.Muted, size = 20.dp) {
                val before = Store.data.playlists
                onClose()
                Store.edit { it.copy(playlists = it.playlists - name) }
                remote.say("Deleted the playlist $name.") { Store.edit { it.copy(playlists = before) } }
            }
        }
        if (songs.isNotEmpty()) PlayAll(remote, songs)
        else Note("To add songs, press the three dots on a song.", Modifier.edges().padding(top = 20.dp))
    }
    items(songs) { SongRow(it, remote, name, ways) { play(songs, it) } }
}

/** [playlist] is the one the song is shown in. */
@Composable
private fun SongRow(song: Song, remote: Remote, playlist: String?, ways: Ways, onPlay: () -> Unit) {
    val notes = Store.data.notes(song.id)
    val current = song.id == remote.song?.id
    Row(Modifier.padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(role = Role.Button, onClick = onPlay).padding(vertical = 8.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically
        ) {
            Cover(song, 58.dp)
            Column(Modifier.weight(1f)) {
                Name(song.title, color = if (current) Night.Gold else Night.Ivory)
                Note(song.artist, lines = 1)
                val stopped = "Stopped at ${clock(notes.position)}".takeIf { notes.position > 0 && !current }
                val more = listOfNotNull(changesText(notes).ifEmpty { null }, stopped).joinToString()
                if (more.isNotEmpty()) Note(more, color = Night.Gold, lines = 1)
            }
            Note(clock(song.duration), lines = 1)
        }
        IconTap(R.drawable.ic_more, "More for ${song.title}", Modifier.width(40.dp)) {
            ways.sheet(Sheet.SongMenu(song, playlist))
        }
    }
}

fun toggleFavourite(key: String) =
    Store.edit { saved -> saved.withNotes(key) { it.copy(favourite = !it.favourite) } }
