package com.elajazz.nightlisten

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NightScreen(
    remote: Remote,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onAdd: () -> Unit,
    adding: Boolean,
    link: LinkState,
    videoLists: VideoLists,
    onOpen: (String) -> Unit,
    addingBook: Boolean,
    bookProblem: String?,
    onAddBook: () -> Unit,
    onAddVoice: () -> Unit,
    onRemove: (Song) -> Unit
) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var view by rememberSaveable { mutableStateOf(Store.data.shown.first()) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val lists = Tab.entries.associateWith { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    val search = remember { VideoSearch(scope) }
    val arrange = remember { Arrange() }
    LaunchedEffect(remote.now.playing, remote.player) {
        while (remote.now.playing) {
            delay(250)
            remote.refresh()
        }
    }
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val watched = remote.video
    val player = remote.player
    if (wide && remote.watching && watched != null && player != null) {
        BackHandler { remote.open = false }
        // Turn the phone to watch on the whole screen.
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            SwipeZone(watched, remote, Modifier.fillMaxHeight(), RectangleShape, onPreview = {}) {
                Screen(player, Modifier)
            }
        }
        return
    }

    val watch = { video: Hit ->
        remote.open = true
        if (remote.now.id != video.url) {
            remote.expect(video)
            onOpen(video.url)
        } else if (!remote.now.playing) {
            remote.video?.let { remote.toggle(it, onOpen) }
        }
    }
    val ways = Ways(
        start = { thing ->
            remote.open = true
            when (thing) {
                is Video -> watch(Hit(thing.url, thing.title, thing.author, thing.duration))
                is Book -> if (!remote.isIn(thing) || !remote.now.playing) remote.play(thing, remote.piece(thing))
                is Song -> {
                    val shown = remote.music
                    if (thing.id != shown?.id) remote.play(songsAround(thing), thing)
                    else if (!shown.playing) remote.toggle(shown, onOpen)
                }
            }
        },
        watch = watch,
        find = onOpen,
        link = { text ->
            remote.open = YouTubeLink.find(text) != null
            onOpen(text)
        },
        playlist = {
            view = View.Playlists
            opened = it
            remote.tab = Tab.Music
        },
        sheet = { sheet = it },
        arrange = arrange
    )
    val close = {
        remote.open = false
        // A video that could not be found makes way for what is really playing.
        if (link.problem != null) remote.giveUp()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val thing = remote.thing
        Column(Modifier.safeDrawingPadding()) {
            BackHandler(remote.tab != Tab.Home) { remote.tab = Tab.Home }
            Box(Modifier.weight(1f)) {
                val list = lists.getValue(remote.tab)
                when (remote.tab) {
                    Tab.Home -> HomePage(remote, list, mayRead, onAllow, { remote.tab = Tab.Books; onAddBook() }, ways)
                    Tab.Music ->
                        MusicPage(remote, list, mayRead, onAllow, onAdd, adding, Place(view, opened), {
                            view = it.view
                            opened = it.open
                        }, ways)
                    Tab.Video -> VideoPage(remote, list, search, videoLists, link, ways)
                    Tab.Books -> BooksPage(remote, list, addingBook, bookProblem, onAddBook, ways)
                }
            }
            // The keyboard needs the room, and so does putting things in order.
            val arranging = remote.tab == Tab.Music && arrange.hand != null
            if (!arranging && WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
                if (thing != null) MiniPlayer(thing, remote, onOpen) { remote.open = true }
                Tabs(remote.tab) { tab ->
                    // A second tap goes back to the top.
                    if (tab == remote.tab) scope.launch { lists.getValue(tab).animateScrollToItem(0) }
                    if (tab == Tab.Music) opened = null
                    remote.tab = tab
                }
            }
        }
        AnimatedVisibility(
            remote.open && thing != null,
            enter = slideInVertically(tween(360)) { it },
            exit = slideOutVertically(tween(260)) { it }
        ) {
            if (thing != null) PlayerPage(thing, remote, link, search, onAddVoice, ways, close)
        }
        Box(Modifier.safeDrawingPadding().fillMaxSize()) {
            remote.toast?.let {
                val place = if (remote.open) Modifier.align(Alignment.TopCenter).padding(top = 60.dp)
                else Modifier.align(Alignment.BottomCenter).padding(bottom = 142.dp)
                Message(it, place) { remote.toast = null }
            }
        }
    }
    SheetHost(sheet, remote, arrange, { sheet = it }, onRemove, onOpen, onAddVoice)
}

@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(6.dp, 4.dp, 6.dp, 4.dp).selectableGroup()
) {
    Tab.entries.forEach {
        val on = it == tab
        val color = if (on) Night.Gold else Night.Muted
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(16.dp))
                .selectable(on, role = Role.Tab) { onTab(it) },
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally
        ) {
            val icon = when (it) {
                Tab.Home -> R.drawable.ic_home
                Tab.Music -> R.drawable.ic_music
                Tab.Video -> R.drawable.ic_video
                Tab.Books -> R.drawable.ic_book
            }
            Icon(painterResource(icon), null, Modifier.size(24.dp), color)
            Text(it.name, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** What is playing, above the tabs. A tap opens the full-screen player. */
@Composable
private fun MiniPlayer(thing: Playable, remote: Remote, onOpen: (String) -> Unit, onShow: () -> Unit) {
    val moves = movesOf(thing, remote, onOpen)
    val flood by animateColorAsState((artOf(thing, 46.dp)?.tint ?: tintOf(thing)).flood, tween(700), label = "small player")
    Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(flood)) {
        Row(
            Modifier.heightIn(min = 62.dp).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Cover(thing, 46.dp, 9.dp)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 62.dp)
                    .clickable(role = Role.Button, onClickLabel = "Open the player", onClick = onShow)
                    .padding(start = 11.dp),
                Arrangement.Center
            ) {
                Name(thing.title)
                Note(moves.text(), color = Night.Ivory, lines = 1)
            }
            Skip(forward = false, small = true) { moves.skip(false) }
            val icon = if (moves.playing) R.drawable.ic_pause else R.drawable.ic_play
            IconTap(icon, if (moves.playing) "Pause" else "Play", tint = Night.Ivory, size = 26.dp, onClick = moves.toggle)
            Skip(forward = true, small = true) { moves.skip(true) }
        }
        Canvas(Modifier.matchParentSize()) {
            val high = 3.dp.toPx()
            drawRect(Night.Gold, Offset(0f, size.height - high), Size(size.width * moves.part().coerceIn(0f, 1f), high))
        }
    }
}

@Composable
private fun Message(toast: Toast, modifier: Modifier, onGone: () -> Unit) {
    LaunchedEffect(toast) {
        delay(if (toast.undo != null) 6000 else if (toast.text.length > 80) 7500 else 3500)
        onGone()
    }
    Row(
        modifier
            .padding(horizontal = 14.dp)
            .fillMaxWidth()
            .background(Night.Ivory, RoundedCornerShape(12.dp))
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            toast.text, Modifier.weight(1f).padding(vertical = 8.dp),
            color = Night.Ink,
            style = MaterialTheme.typography.bodyMedium
        )
        if (toast.undo != null) {
            TextButton({ toast.undo.invoke(); onGone() }) { Text("Undo", color = Night.Link) }
        }
    }
}
