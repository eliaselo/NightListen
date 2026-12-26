package com.elajazz.nightlisten

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What [MusicPage] shows. [open] is the key of the folder, artist, album or playlist that is open. */
data class Place(val view: View = View.Songs, val open: String? = null)

/** The songs, with everything that finds them. */
@Composable
fun MusicPage(
    remote: Remote,
    list: LazyListState,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onAdd: () -> Unit,
    adding: Boolean,
    place: Place,
    onPlace: (Place) -> Unit,
    ways: Ways
) {
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    val view = place.view
    val all = Library.songs
    val saved = Store.data
    val songs = remember(all, saved.hidden) { visible(all, saved.hidden) }
    val chips = rememberScrollState()
    val onClose = { onPlace(place.copy(open = null)) }
    val play = { all: List<Song>, song: Song ->
        // A tap on the song that is playing only shows it.
        if (remote.now.id != song.id || !remote.now.playing) remote.play(all, song)
        remote.open = true
    }
    if (view == View.Playlists && place.open in saved.playlists) {
        BackHandler(onBack = onClose)
        PlaylistPage(place.open.orEmpty(), remote, onClose, play, ways)
        return
    }
    // A folder that was found is opened from any of the lists.
    val inFolder = place.open?.startsWith(FOLDER) == true
    val opened = remember(songs, view, place.open) {
        val within = if (inFolder) View.Folders else view
        if (place.open == null || !within.grouped) null
        else groups(songs, within, "", saved).find { it.key == place.open.removePrefix(FOLDER) }
    }
    if (opened != null) {
        BackHandler(onBack = onClose)
        GroupPage(opened, remote, onClose, play, ways)
        return
    }
    // It was hidden or deleted. Showing it again must not open it.
    LaunchedEffect(place.open, Library.loaded) { if (place.open != null && Library.loaded) onClose() }
    // Hearts, parts and playlists were made by hand, so they stay when the folder is hidden.
    val from = if (view == View.Songs || view.grouped) songs else all
    val searching = !search.isNullOrBlank() && (view == View.Songs || view.grouped)
    val groups = remember(from, view, search, saved.songs, saved.playlists) {
        if (!searching) groups(from, view, search.orEmpty(), saved)
        else groups(from, View.Folders, search.orEmpty(), saved) + groups(from, View.Songs, search.orEmpty(), saved)
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 28.dp)) {
        item {
            PageTop("Music") { Pill(if (adding) "Adding…" else "Add songs", R.drawable.ic_plus) { if (!adding) onAdd() } }
        }
        if (all.isEmpty()) {
            item { NoSongs(mayRead, onAllow) }
            return@LazyColumn
        }
        item {
            if (!mayRead) AllowRow(onAllow)
            search?.let { words -> SearchField(words, { search = it }) }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(chips).edges(),
                Arrangement.spacedBy(8.dp)
            ) {
                if (search == null) {
                    IconTap(
                        R.drawable.ic_search, "Search", Modifier.clip(CircleShape).background(Night.Card),
                        Night.Ivory, 20.dp
                    ) { search = "" }
                }
                View.entries.forEach { Chip(it.label, it == view) { onPlace(Place(it)) } }
            }
        }
        val open = { group: Group -> onPlace(place.copy(open = if (searching) FOLDER + group.key else group.key)) }
        when {
            searching -> {
                val (folders, found) = groups.partition { it.view == View.Folders }
                if (folders.isNotEmpty()) item { Heading("Folders", 24.dp) }
                items(folders) { GroupRow(it, ways) { open(it) } }
                val list = found.flatMap { it.songs }
                if (list.isNotEmpty()) item { Heading("Songs", 24.dp) }
                items(list) { SongRow(it, remote, null, ways) { play(list, it) } }
            }
            view.grouped -> {
                item { Spacer(Modifier.height(14.dp)) }
                items(groups, key = { it.key }) { GroupRow(it, ways) { open(it) } }
                if (view == View.Folders && saved.hidden.isNotEmpty()) item { HiddenRow(saved.hidden.size, ways) }
            }
            view == View.Playlists -> playlists(groups.mapNotNull { it.name }) { onPlace(place.copy(open = it)) }
            view == View.Parts -> items(savedParts(groups.flatMap { it.songs }, saved)) { (song, part) ->
                PartCard(song, part, Modifier.edges().padding(top = 12.dp).fillMaxWidth()) {
                    remote.playPart(song, part)
                    remote.open = true
                }
            }
            else -> {
                if (view == View.Songs && search.isNullOrBlank() && songs.size > 3) {
                    item { JustAdded(songs, play) }
                }
                val list = groups.flatMap { it.songs }
                if (list.isNotEmpty()) item { PlayAll(remote, list) }
                items(list) { SongRow(it, remote, null, ways) { play(list, it) } }
            }
        }
        if (groups.all { it.songs.isEmpty() } && (view != View.Playlists || groups.isEmpty())) {
            item { Note(nothing(view, search, saved.hidden.isNotEmpty()), Modifier.edges().padding(top = 20.dp)) }
        }
    }
}

private fun nothing(view: View, search: String?, hidden: Boolean) = when {
    !search.isNullOrBlank() -> if (view == View.Songs || view.grouped) "No songs or folders found." else "No songs found."
    view == View.Favourites -> "Press the heart on a song to keep it here."
    view == View.Playlists -> "To make a playlist, press the three dots on a song."
    view == View.Parts -> "Open a song and press Set A and Set B to repeat a part. Parts you save are kept here."
    hidden -> "All your folders are hidden. You can show them again at the bottom of Folders."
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
        // Coming back from a folder that was found, the keyboard would only be in the way.
        if (!ready && words.isEmpty()) asked.requestFocus()
        ready = true
    }
    BackHandler { onChange(null) }
    Field(
        words, onChange, "Search songs and folders",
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

/** Before the key of a folder that was opened from the things found. */
private const val FOLDER = "folder:"

private val View.grouped get() = this == View.Folders || this == View.Artists || this == View.Albums

@Composable
private fun GroupCover(group: Group, size: Dp) = when (group.view) {
    View.Folders -> FolderCover(group, size)
    View.Artists -> Cover(group.songs.first(), size, size / 2)
    else -> Cover(group.songs.first(), size, if (size > 100.dp) 16.dp else 10.dp)
}

/** A folder, an artist or an album in the list. */
@Composable
private fun GroupRow(group: Group, ways: Ways, onOpen: () -> Unit) =
    Row(Modifier.padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val name = group.name.orEmpty()
        Row(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onOpen)
                .padding(vertical = 10.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically
        ) {
            Box(Modifier.width(84.dp), Alignment.Center) {
                GroupCover(group, if (group.view == View.Folders) 84.dp else 70.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
                // The end tells most: where the folder is.
                Text(
                    group.about,
                    color = Night.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    style = MaterialTheme.typography.labelSmall
                )
                Note(group.length, color = Night.Icon, lines = 1)
            }
        }
        IconTap(R.drawable.ic_more, "More for $name", Modifier.width(40.dp)) { ways.sheet(Sheet.GroupMenu(group)) }
    }

@Composable
private fun HiddenRow(count: Int, ways: Ways) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button) { ways.sheet(Sheet.HiddenFolders) }
        .edges()
        .heightIn(min = 56.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically
) {
    Icon(painterResource(R.drawable.ic_hidden), null, Modifier.size(20.dp), Night.Muted)
    Text(
        if (count == 1) "1 hidden folder" else "$count hidden folders",
        color = Night.Muted,
        style = MaterialTheme.typography.bodyLarge
    )
}

/** An open folder, artist or album. */
@Composable
private fun GroupPage(
    group: Group,
    remote: Remote,
    onClose: () -> Unit,
    play: (List<Song>, Song) -> Unit,
    ways: Ways
) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
    val name = group.name.orEmpty()
    item {
        Row(Modifier.fillMaxWidth().padding(8.dp, 14.dp, 8.dp, 0.dp), Arrangement.SpaceBetween) {
            IconTap(R.drawable.ic_arrow_back, "Back", tint = Night.Ivory, onClick = onClose)
            IconTap(R.drawable.ic_more, "More for $name") { ways.sheet(Sheet.GroupMenu(group)) }
        }
        Column(Modifier.edges().fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            GroupCover(group, if (group.view == View.Folders) 196.dp else 170.dp)
            Text(
                name, Modifier.padding(top = 16.dp, bottom = 5.dp).semantics { heading() },
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                group.about,
                color = Night.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium
            )
            Text(group.length, color = Night.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        PlayAll(remote, group.songs)
    }
    items(group.songs) { SongRow(it, remote, null, ways) { play(group.songs, it) } }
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
