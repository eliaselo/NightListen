package com.elajazz.nightlisten

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.unit.sp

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
) = Box(Modifier.fillMaxSize().arranges(ways.arrange)) {
    Pages(remote, list, mayRead, onAllow, onAdd, adding, place, onPlace, ways)
    Floating(ways.arrange)
}

@Composable
private fun Pages(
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
    // A playlist can be opened from Home, also when its button is switched off.
    val view = if (place.open == null && place.view in Store.data.off) Store.data.shown.first() else place.view
    val all = Library.songs
    val saved = Store.data
    val songs = remember(all, saved.hidden) { visible(all, saved.hidden) }
    val chips = rememberScrollState()
    val arrange = ways.arrange
    // Kept here, so that the page is where it was after things were moved.
    val page = rememberSaveable(place.open, saver = LazyListState.Saver) { LazyListState() }
    val onClose = { onPlace(place.copy(open = null)) }
    val play = { all: List<Song>, song: Song ->
        // A tap on the song that is playing only shows it.
        if (remote.now.id != song.id || !remote.now.playing) remote.play(all, song)
        remote.open = true
    }
    if (arrange.hand != null) {
        ArrangePage(arrange, remote)
        return
    }
    if (view == View.Playlists && place.open in saved.playlists) {
        BackHandler(onBack = onClose)
        PlaylistPage(place.open.orEmpty(), remote, page, onClose, play, ways)
        return
    }
    // A folder that was found is opened from any of the lists.
    val inFolder = place.open?.startsWith(FOLDER) == true
    val opened = remember(songs, view, place.open, saved.orders) {
        val within = if (inFolder) View.Folders else view
        if (place.open == null || !within.grouped) null
        else groups(songs, within, "", saved).find { it.key == place.open.removePrefix(FOLDER) }
    }
    if (opened != null) {
        BackHandler(onBack = onClose)
        GroupPage(opened, remote, page, onClose, play, ways)
        return
    }
    // It was hidden or deleted. Showing it again must not open it.
    LaunchedEffect(place.open, Library.loaded) { if (place.open != null && Library.loaded) onClose() }
    // Hearts, parts and playlists were made by hand, so they stay when the folder is hidden.
    val from = if (view == View.Songs || view.grouped) songs else all
    val searching = !search.isNullOrBlank() && (view == View.Songs || view.grouped)
    val groups = remember(from, view, search, saved.songs, saved.playlists, saved.byHand, saved.orders) {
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
            Buttons(saved.shown, view, chips, arrange, { onPlace(Place(it)) }) {
                if (search == null) {
                    IconTap(
                        R.drawable.ic_search, "Search", Modifier.clip(CircleShape).background(Night.Card),
                        Night.Ivory, 20.dp
                    ) { search = "" }
                }
            }
        }
        val open = { group: Group -> onPlace(Place(view, if (searching) FOLDER + group.key else group.key)) }
        val look = saved.look(view)
        val count = if (view.movable) groups.size else groups.sumOf { it.songs.size }
        if (!searching && view != View.Parts && count > 0) item { LayoutBar(view, count, ways) }
        when {
            searching -> {
                val (folders, found) = groups.partition { it.view == View.Folders }
                if (folders.isNotEmpty()) item { Heading("Folders", 24.dp) }
                items(folders) { GroupRow(it, ways, false) { open(it) } }
                val list = found.flatMap { it.songs }
                if (list.isNotEmpty()) item { Heading("Songs", 24.dp) }
                items(list) { SongRow(it, remote, null, ways) { play(list, it) } }
            }
            view.grouped -> {
                groupList(groups, look, ways, open)
                if (view == View.Folders && saved.hidden.isNotEmpty()) item { HiddenRow(saved.hidden.size, ways) }
            }
            view == View.Playlists -> groupList(groups, look, ways, open)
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
                if (look == Look.Thumbnails) items(list) { SongRow(it, remote, null, ways) { play(list, it) } }
                else tiles(list, look) { song, modifier ->
                    val gold = song.id == remote.song?.id
                    Tile(look, song.title, song.artist, gold, modifier, { play(list, song) }, {
                        ways.sheet(Sheet.SongMenu(song, null))
                    }) { SongCover(song, it) }
                }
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

private fun LazyListScope.groupList(groups: List<Group>, look: Look, ways: Ways, open: (Group) -> Unit) {
    if (look == Look.Thumbnails) items(groups, key = { it.key }) { GroupRow(it, ways) { open(it) } }
    else tiles(groups, look) { group, modifier ->
        val hold = Modifier.holdable(ways.arrange) { ways.arrange.start(Hand.Groups(group.view), group.key, it) }
        Tile(look, group.name.orEmpty(), group.line, false, modifier, { open(group) }, {
            ways.sheet(Sheet.GroupMenu(group))
        }, hold) { GroupCover(group, it) }
    }
}

/** Pictures next to each other, as many as [look] says. */
private fun <T> LazyListScope.tiles(all: List<T>, look: Look, tile: @Composable (T, Modifier) -> Unit) =
    items(all.chunked(look.across)) { row ->
        Row(Modifier.edges().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(TILE_GAP)) {
            row.forEach { tile(it, Modifier.weight(1f)) }
            repeat(look.across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

/** A picture with its name under it. The small ones have no room for more. */
@Composable
private fun Tile(
    look: Look,
    name: String,
    line: String,
    gold: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onMore: () -> Unit,
    hold: Modifier = Modifier,
    cover: @Composable (Dp) -> Unit
) = Box(modifier) {
    TileFace(
        look, name, line, gold,
        hold.clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onOpen), cover
    )
    if (look == Look.Large) {
        IconTap(
            R.drawable.ic_more, "More for $name",
            Modifier.align(Alignment.BottomEnd).offset(x = 10.dp).width(40.dp), onClick = onMore
        )
    }
}

@Composable
internal fun TileFace(
    look: Look,
    name: String,
    line: String,
    gold: Boolean,
    modifier: Modifier,
    cover: @Composable (Dp) -> Unit
) = Column(modifier.fillMaxWidth()) {
    val color = if (gold) Night.Gold else Night.Ivory
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) { cover(maxWidth) }
    if (look == Look.Large) {
        Name(name, Modifier.padding(top = 9.dp, end = 30.dp), color)
        Note(line, Modifier.padding(end = 30.dp), lines = 1)
    } else {
        Text(
            name, Modifier.padding(top = 7.dp),
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 18.sp)
        )
    }
}

/** The row that chooses what is shown. Holding one of them is a way to change the row. */
@Composable
private fun Buttons(
    shown: List<View>,
    view: View,
    scroll: ScrollState,
    arrange: Arrange,
    onView: (View) -> Unit,
    before: @Composable () -> Unit
) {
    var spot by remember { mutableStateOf(0 to 0) }
    // The chosen one must be on the screen.
    LaunchedEffect(spot) {
        val (start, end) = spot
        if (end > 0 && (start < scroll.value || end > scroll.value + scroll.viewportSize)) {
            scroll.animateScrollTo((start - (scroll.viewportSize - end + start) / 2).coerceAtLeast(0))
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).edges(), Arrangement.spacedBy(8.dp)) {
        before()
        Row(Modifier.holdable(arrange) { arrange.start(Hand.Buttons) }, Arrangement.spacedBy(8.dp)) {
            shown.forEach {
                val place = if (it != view) Modifier else Modifier.onGloballyPositioned { at ->
                    val row = at.parentLayoutCoordinates?.parentLayoutCoordinates
                    if (row != null) {
                        val start = row.localPositionOf(at, Offset.Zero).x.toInt()
                        spot = start to start + at.size.width
                    }
                }
                Chip(it.label, it == view, place) { onView(it) }
            }
        }
        IconTap(R.drawable.ic_edit, "Change these buttons", tint = Night.Gold, size = 20.dp) {
            arrange.start(Hand.Buttons)
        }
    }
}

/** How many there are, and the button that changes how they look. */
@Composable
private fun LayoutBar(view: View, count: Int, ways: Ways) = Row(
    Modifier.edges().fillMaxWidth().padding(top = 12.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    val text = if (view.movable) "$count ${view.label.lowercase().let { if (count == 1) it.dropLast(1) else it }}"
    else countText(count)
    Text(text, Modifier.weight(1f), color = Night.Muted, style = MaterialTheme.typography.bodyMedium)
    GoldPill("Layout", R.drawable.ic_layout) { ways.sheet(Sheet.Layout(view)) }
}

@Composable
private fun GoldPill(text: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(Night.Card)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically
) {
    Icon(painterResource(icon), null, Modifier.size(20.dp), Night.Gold)
    Text(text, color = Night.Gold, maxLines = 1, style = MaterialTheme.typography.labelLarge)
}

/** Opens the songs of [group] for moving. */
@Composable
private fun MoveSongs(group: Group, arrange: Arrange) {
    if (group.songs.size > 1) Row(Modifier.edges().fillMaxWidth().padding(bottom = 6.dp), Arrangement.End) {
        GoldPill("Move songs", R.drawable.ic_move) { arrange.start(Hand.Songs(group)) }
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
    list: LazyListState,
    onClose: () -> Unit,
    play: (List<Song>, Song) -> Unit,
    ways: Ways
) = LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 28.dp)) {
    val songs = Store.data.playlists[name].orEmpty().mapNotNull(Library::song)
    val group = Group(name, songs, View.Playlists, name)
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
        MoveSongs(group, ways.arrange)
    }
    items(songs) { SongRow(it, remote, name, ways, group) { play(songs, it) } }
}

/** Before the key of a folder that was opened from the things found. */
private const val FOLDER = "folder:"

/** These can be put in order by hand. */
internal val View.movable get() = grouped || this == View.Playlists

/** The gap between pictures. */
internal val TILE_GAP = 14.dp

/** The words under the picture of a group. */
internal val Group.line get() = if (view == View.Playlists) countText(songs.size) else about

private val View.grouped get() = this == View.Folders || this == View.Artists || this == View.Albums

@Composable
internal fun GroupCover(group: Group, size: Dp) = when (group.view) {
    View.Playlists -> Collage(group.songs, Modifier.size(size).clip(if (size > 100.dp) PictureShape else RoundedCornerShape(10.dp)))
    View.Folders -> FolderCover(group, size)
    View.Artists -> Cover(group.songs.first(), size, size / 2)
    else -> Cover(group.songs.first(), size, if (size > 100.dp) 16.dp else 10.dp)
}

@Composable
internal fun SongCover(song: Song, size: Dp) = Cover(song, size, if (size > 100.dp) 14.dp else 10.dp)

/** A folder, an artist, an album or a playlist in the list. */
@Composable
private fun GroupRow(group: Group, ways: Ways, mayMove: Boolean = true, onOpen: () -> Unit) =
    Row(Modifier.padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val name = group.name.orEmpty()
        val hold = if (!mayMove) Modifier else Modifier.holdable(ways.arrange) {
            ways.arrange.start(Hand.Groups(group.view), group.key, it)
        }
        GroupFace(
            group,
            Modifier.weight(1f).then(hold).clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onOpen)
        )
        IconTap(R.drawable.ic_more, "More for $name", Modifier.width(40.dp)) { ways.sheet(Sheet.GroupMenu(group)) }
    }

@Composable
internal fun GroupFace(group: Group, modifier: Modifier) =
        Row(modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.width(84.dp), Alignment.Center) {
                GroupCover(group, if (group.view == View.Folders) 84.dp else 70.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    group.name.orEmpty(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
                // The end tells most: where the folder is.
                if (group.about.isNotEmpty()) Text(
                    group.about,
                    color = Night.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    style = MaterialTheme.typography.labelSmall
                )
                Note(if (group.songs.isEmpty()) countText(0) else group.length, color = Night.Icon, lines = 1)
            }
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
    list: LazyListState,
    onClose: () -> Unit,
    play: (List<Song>, Song) -> Unit,
    ways: Ways
) = LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 28.dp)) {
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
        MoveSongs(group, ways.arrange)
    }
    items(group.songs) { SongRow(it, remote, null, ways, group) { play(group.songs, it) } }
}

/** [playlist] is the one the song is shown in. In a [group] it can be held and moved. */
@Composable
private fun SongRow(
    song: Song, remote: Remote, playlist: String?, ways: Ways, group: Group? = null, onPlay: () -> Unit
) {
    val notes = Store.data.notes(song.id)
    val current = song.id == remote.song?.id
    Row(Modifier.padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val hold = if (group == null || group.songs.size < 2) Modifier else Modifier.holdable(ways.arrange) {
            ways.arrange.start(Hand.Songs(group), song.id, it)
        }
        Row(
            Modifier.weight(1f).then(hold).clickable(role = Role.Button, onClick = onPlay).padding(vertical = 8.dp),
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
