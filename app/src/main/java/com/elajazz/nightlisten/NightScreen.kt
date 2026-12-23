package com.elajazz.nightlisten

import android.content.res.Configuration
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
    val music = rememberLazyListState()
    val video = rememberLazyListState()
    val books = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val search = remember { VideoSearch(scope) }
    LaunchedEffect(remote.now.playing, remote.player) {
        while (remote.now.playing) {
            delay(250)
            remote.refresh()
        }
    }
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val watched = remote.video
    if (wide && remote.tab == Tab.Video && remote.videoIsIn && watched != null) {
        // Turn the phone to watch on the whole screen.
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            SwipeZone(watched, remote, Modifier.fillMaxHeight(), onPreview = {}) {
                Picture(remote.player, Modifier)
            }
        }
        return
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Header()
                val lists = mapOf(Tab.Music to music, Tab.Video to video, Tab.Books to books)
                val list = lists.getValue(remote.tab)
                var listTop by remember { mutableFloatStateOf(0f) }
                var controlsBottom by remember { mutableFloatStateOf(Float.MAX_VALUE) }
                val controls = Modifier.onGloballyPositioned {
                    controlsBottom = it.boundsInWindow().bottom
                }
                Box(
                    Modifier.weight(1f).onGloballyPositioned { listTop = it.boundsInWindow().top }
                ) {
                    when (remote.tab) {
                        Tab.Music ->
                            MusicPage(remote, music, mayRead, onAllow, onAdd, adding, { sheet = it }, controls)
                        Tab.Video -> VideoPage(remote, video, search, videoLists, link, onOpen, { sheet = it }, controls)
                        Tab.Books -> BooksPage(
                            remote, books, addingBook, bookProblem, onAddBook, onAddVoice, { sheet = it }, controls
                        )
                    }
                }
                val home = remote.home
                val scrolled by remember(list) {
                    derivedStateOf { list.firstVisibleItemIndex > 0 || controlsBottom < listTop + 20 }
                }
                val away = remote.tab != home || scrolled || remote.tab == Tab.Video && (search.open || videoLists.shown != null)
                if (remote.now.id != null && away) {
                    MiniPlayer(remote, home, onOpen) {
                        remote.tab = home
                        if (home == Tab.Video) {
                            search.open = false
                            videoLists.close()
                        }
                        scope.launch { lists.getValue(home).scrollToItem(0) }
                    }
                }
                // The keyboard needs the room.
                if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) Tabs(remote.tab) { remote.tab = it }
            }
            remote.toast?.let { Message(it, Modifier.align(Alignment.BottomCenter)) { remote.toast = null } }
        }
    }
    SheetHost(sheet, remote, { sheet = it }, onRemove, onOpen, onAddVoice)
}

@Composable
private fun Header() = Row(
    Modifier.heightIn(min = 56.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically
) {
    Box(Modifier.size(36.dp).background(Night.Tile, RoundedCornerShape(12.dp)), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_elajazz), null, Modifier.size(26.dp), Color.Unspecified)
    }
    Text("NightListen", style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit) = Row(Modifier.fillMaxWidth().selectableGroup()) {
    Tab.entries.forEach {
        val on = it == tab
        val color = if (on) Night.Bright else Night.Muted
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(16.dp))
                .selectable(on, role = Role.Tab) { onTab(it) },
            Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally
        ) {
            val icon = when (it) {
                Tab.Music -> R.drawable.ic_music
                Tab.Video -> R.drawable.ic_video
                Tab.Books -> R.drawable.ic_book
            }
            Icon(painterResource(icon), null, Modifier.size(24.dp), color)
            Text(it.name, color = color, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun MiniPlayer(remote: Remote, home: Tab, onOpen: (String) -> Unit, onShow: () -> Unit) {
    val book = remote.book.takeIf { home == Tab.Books }
    val shown = (if (home == Tab.Video) remote.video else remote.music).takeIf { home != Tab.Books }
    if (shown == null && book == null) return
    val title = book?.title ?: if (home == Tab.Video) remote.clip?.title else remote.song?.title
    val song = remote.song.takeIf { home == Tab.Music }
    val art = if (song != null) songArt(song, 44.dp) else if (book != null) bookArt(book, 34.dp) else null
    val color = (art?.tint ?: Scene.tint(book?.id ?: shown?.id.orEmpty())).flood
    Row(
        Modifier
            .fillMaxWidth()
            .background(color, RoundedCornerShape(18.dp))
            .padding(8.dp, 6.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically
    ) {
        if (song != null) Cover(song, 44.dp)
        else if (book != null) BookCover(book, 34.dp)
        else if (shown != null) Thumbnail(shown.id, null, 72.dp)
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onShow),
            Arrangement.Center
        ) {
            Text(
                title.orEmpty(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall
            )
            if (shown != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Note(clock(remote.position(shown)), color = Night.Ivory, lines = 1)
                    Note("of ${clock(shown.duration)}", color = Night.Ivory, lines = 1)
                }
            } else if (book != null) {
                Note(placeText(book, remote.piece(book)), color = Night.Ivory, lines = 1)
            }
        }
        PlayButton(remote.now.playing, 48.dp) {
            if (shown != null) remote.toggle(shown, onOpen) else if (book != null) remote.toggle(book)
        }
    }
}

@Composable
private fun Message(toast: Toast, modifier: Modifier, onGone: () -> Unit) {
    LaunchedEffect(toast) {
        delay(if (toast.undo != null) 6000 else 3500)
        onGone()
    }
    Row(
        modifier
            .padding(14.dp, 0.dp, 14.dp, 142.dp)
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
