package com.elajazz.nightlisten

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import kotlinx.coroutines.launch

/** The link being opened, and what went wrong with it. */
data class LinkState(val text: String = "", val loading: Boolean = false, val problem: String? = null)

@Composable
fun VideoPage(
    remote: Remote,
    list: LazyListState,
    search: VideoSearch,
    lists: VideoLists,
    link: LinkState,
    onOpen: (String) -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) = Column(Modifier.fillMaxSize()) {
    val scope = rememberCoroutineScope()
    val watch = { url: String ->
        search.open = false
        lists.close()
        onOpen(url)
        scope.launch { list.scrollToItem(0) }
        Unit
    }
    val show = { list: VideoList -> lists.show(list) { remote.extendQueue(list.url, it) } }
    lists.shown?.let { list ->
        BackHandler { lists.close() }
        ListPage(list, lists, remote.clip?.url, { show(list) }) { videos, from ->
            remote.playList(list, videos, from, watch)
        }
        return@Column
    }
    SearchBox(search, watch)
    val message = link.problem ?: "Finding the video…".takeIf { link.loading }
    if (message != null) {
        Note(
            message,
            Modifier.padding(2.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            if (link.problem != null) Night.Error else Night.Muted
        )
    }
    if (search.open) {
        SearchPage(search, remote.clip?.url, watch, { remote.queueUp(it, watch) }) {
            show(VideoList(it.url, it.title, it.author, it.videos ?: 0, it.picture))
        }
        return@Column
    }
    val videos = Store.data.videos
    val more = search.hits.filter { it.videos == null && it.url != remote.clip?.url }.take(4)
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 10.dp, bottom = 20.dp)) {
        item {
            val clip = remote.clip
            val shown = remote.video
            Column {
                if (clip == null || shown == null) {
                    Picture(null, Modifier.padding(bottom = 14.dp))
                    Text("Watch or just listen", style = MaterialTheme.typography.headlineMedium)
                    Note(
                        "Search for a video above, or press Share in YouTube and choose NightListen. " +
                            "The sound carries on when you lock the phone."
                    )
                } else {
                    VideoCard(clip, shown, link.loading, remote, onOpen, open, controls)
                }
            }
        }
        if (more.isNotEmpty()) {
            item { Heading("More from your search") }
            items(more) { QueueableRow(it, false, { remote.queueUp(it, watch) }) { watch(it.url) } }
        }
        val saved = Store.data.lists
        if (saved.isNotEmpty()) item { Heading("My playlists") }
        items(saved) { list ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hit = Hit(
                    list.url, list.name, list.author, 0,
                    VideoSearch.countText(list.count), list.count, list.picture
                )
                HitRow(hit, list.url == Store.data.videoQueue.source, Modifier.weight(1f), 104.dp) { show(list) }
                IconTap(R.drawable.ic_close, "Remove ${list.name}", size = 18.dp) {
                    val before = Store.data.lists
                    Store.edit { it.copy(lists = it.lists - list) }
                    remote.say("Removed ${list.name}.") { Store.edit { it.copy(lists = before) } }
                }
            }
        }
        if (videos.isNotEmpty()) item { Heading("My videos") }
        items(videos) { video ->
            val current = video.url == remote.clip?.url
            Row(verticalAlignment = Alignment.CenterVertically) {
                val stopped =
                    if (video.position > 0 && !current) "Stopped at ${clock(video.position)}" else ""
                val hit = Hit(video.url, video.title, video.author, video.duration, stopped)
                HitRow(hit, current, Modifier.weight(1f), 104.dp) { watch(video.url) }
                IconTap(R.drawable.ic_close, "Remove ${video.title}", size = 18.dp) {
                    val before = Store.data.videos
                    Store.edit { saved -> saved.copy(videos = saved.videos.filter { it.url != video.url }) }
                    remote.say("Removed ${video.title}.") { Store.edit { it.copy(videos = before) } }
                }
            }
        }
    }
}

@Composable
fun Heading(text: String) = Text(
    text,
    Modifier.padding(2.dp, 18.dp, 2.dp, 6.dp).semantics { heading() },
    style = MaterialTheme.typography.headlineMedium
)

/** Searches YouTube, or takes a pasted link. */
@Composable
private fun SearchBox(search: VideoSearch, watch: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val close = {
        focus.clearFocus()
        search.open = false
    }
    BackHandler(search.open, close)
    Field(
        search.text, search::type, "Search YouTube or paste a link",
        Modifier.padding(top = 10.dp).fillMaxWidth().onFocusChanged { if (it.isFocused) search.open = true },
        leading = {
            if (search.open) IconTap(R.drawable.ic_arrow_back, "Close search", tint = Night.Gold, onClick = close)
            else Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Night.Gold)
        },
        trailing = if (search.text.isEmpty()) null else {
            { IconTap(R.drawable.ic_close, "Clear search", size = 18.dp) { search.clear() } }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    ) {
        focus.clearFocus()
        if (isLink(search.text)) watch(search.text) else search.search(search.text)
    }
}

@Composable
private fun SearchPage(
    search: VideoSearch,
    current: String?,
    watch: (String) -> Unit,
    queueUp: (Hit) -> Unit,
    showList: (Hit) -> Unit
) {
    val focus = LocalFocusManager.current
    val find = { words: String ->
        focus.clearFocus()
        search.search(words)
    }
    if (search.showsResults) {
        Results(search, current, watch, queueUp, showList)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        when {
            isLink(search.text) -> item {
                val about = if (YouTubeLink.find(search.text) == null) "Open this playlist" else "Watch this link"
                Idea(about, R.drawable.ic_play, Night.Gold, { focus.clearFocus(); watch(search.text) })
            }
            search.text.isBlank() -> items(Store.data.searches) { words ->
                Idea(words, R.drawable.ic_clock, Night.Muted, { find(words) }) {
                    Store.edit { it.copy(searches = it.searches - words) }
                }
            }
            else -> {
                val typed = search.text.trim()
                items(search.ideas.filter { it != typed }) {
                    Idea(it, R.drawable.ic_search, Night.Muted, { find(it) })
                }
                item { Idea("Search for “$typed”", R.drawable.ic_search, Night.Muted, { find(typed) }) }
            }
        }
    }
}

@Composable
private fun Idea(text: String, icon: Int, tint: Color, onClick: () -> Unit, onForget: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically
        ) {
            Icon(painterResource(icon), null, Modifier.padding(start = 4.dp).size(20.dp), tint)
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        }
        if (onForget != null) IconTap(R.drawable.ic_close, "Forget $text", size = 18.dp, onClick = onForget)
    }
    HorizontalDivider(color = Night.Line)
}

@Composable
private fun Results(
    search: VideoSearch,
    current: String?,
    watch: (String) -> Unit,
    queueUp: (Hit) -> Unit,
    showList: (Hit) -> Unit
) {
    val list = rememberLazyListState()
    LaunchedEffect(list, search) {
        // Ask for more just before the end comes into view.
        snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= search.hits.size - 4 }
            .collect { near -> if (near && search.hits.isNotEmpty()) search.more() }
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = 6.dp)) {
        item {
            Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
                Chip("Videos", !search.lists) { search.look(forLists = false) }
                Chip("Playlists", search.lists) { search.look(forLists = true) }
            }
        }
        items(search.hits, key = { it.url }) {
            if (it.videos != null) HitRow(it, false) { showList(it) }
            else QueueableRow(it, it.url == current, { queueUp(it) }) { watch(it.url) }
        }
        item {
            val problem = search.problem
            when {
                search.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }
                problem != null -> Column(Modifier.padding(4.dp, 20.dp), Arrangement.spacedBy(12.dp)) {
                    Note(problem, color = Night.Error)
                    QuietButton("Try again", onClick = search::again)
                }
                search.hits.isEmpty() -> Note(if (search.lists) "No playlists found." else "No videos found.", Modifier.padding(4.dp, 20.dp))
            }
        }
    }
}

private fun isLink(text: String) = YouTubeLink.find(text) != null || YouTubeLink.findList(text) != null

/** The videos of a playlist. */
@Composable
private fun ListPage(
    list: VideoList,
    lists: VideoLists,
    current: String?,
    onAgain: () -> Unit,
    play: (List<Hit>, Hit) -> Unit
) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp)) {
    val hits = lists.hits
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTap(R.drawable.ic_arrow_back, "Close the playlist", tint = Night.Gold, onClick = lists::close)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    list.name.ifEmpty { "Playlist" }, Modifier.semantics { heading() },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge
                )
                val count = if (list.count > 0) "${list.count} videos" else null
                Note(listOfNotNull(list.author.ifBlank { null }, count).joinToString(" · "), lines = 1)
            }
        }
        if (hits.isNotEmpty()) {
            Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                QuietButton("Play all", R.drawable.ic_play, Modifier.weight(1f)) { play(hits, hits.first()) }
                QuietButton("Shuffle", R.drawable.ic_shuffle, Modifier.weight(1f)) {
                    hits.shuffled().let { play(it, it.first()) }
                }
            }
        }
    }
    items(hits, key = { it.url }) { HitRow(it, it.url == current) { play(hits, it) } }
    item {
        val problem = lists.problem
        when {
            lists.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                CircularProgressIndicator()
            }
            problem != null -> Column(Modifier.padding(4.dp, 20.dp), Arrangement.spacedBy(12.dp)) {
                Note(problem, color = Night.Error, lines = 6)
                QuietButton("Try again", onClick = onAgain)
            }
        }
    }
}

/** A video with a button that puts it at the end of the queue. */
@Composable
private fun QueueableRow(hit: Hit, current: Boolean, onQueue: () -> Unit, onClick: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        HitRow(hit, current, Modifier.weight(1f), 124.dp, onClick)
        IconTap(R.drawable.ic_plus, "Add ${hit.title} to the queue", size = 20.dp, onClick = onQueue)
    }

@Composable
fun HitRow(
    hit: Hit,
    current: Boolean,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 136.dp,
    onClick: () -> Unit
) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
    Arrangement.spacedBy(12.dp)
) {
    Thumbnail(hit.picture.ifEmpty { hit.url }, hit.duration.takeIf { hit.videos == null }, width)
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(
            hit.title,
            color = if (current) Night.Gold else Night.Ivory,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 19.sp)
        )
        Note(hit.author, lines = 1)
        if (hit.about.isNotEmpty()) Note(hit.about, lines = 1)
    }
}

@Composable
private fun VideoCard(
    clip: Video,
    shown: Shown,
    loading: Boolean,
    remote: Remote,
    onOpen: (String) -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) {
    var preview by remember { mutableStateOf<Long?>(null) }
    SwipeZone(shown, remote, Modifier.padding(bottom = 10.dp), onPreview = { preview = it }) {
        Picture(remote.player.takeIf { remote.now.id == clip.url }, Modifier)
        if (shown.playing && shown.buffering || loading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    val length = shown.duration.coerceAtLeast(1)
    fun at(part: Float) = (part * length).toLong()
    val position = { preview ?: remote.position(shown) }
    if (shown.duration > 0) {
        SoundBars(
            clip.url, false, shown.playing,
            place = { (position() / length.toFloat()).coerceIn(0f, 1f) },
            light = Scene.tint(clip.url).light,
            label = "Position",
            placeText = { clock(at(it)) },
            onPreview = { preview = it?.let(::at) },
            onSeek = { remote.seek(shown, at(it)) }
        )
    }
    Text(
        clip.title, Modifier.padding(top = 8.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 26.sp)
    )
    Note(clip.author, lines = 1)
    if (shown.duration > 0) {
        SeekBar("Position bar", { remote.position(shown) }, 0..shown.duration, null, preview, onDrag = { preview = it }) {
            remote.seek(shown, it)
        }
        Ends(clock(position()), clock(shown.duration))
    }
    if (shown.error) {
        Note("The video stopped. Press Play to try again.", color = Night.Error)
    }
    val queue = Store.data.videoQueue
    val here = queue.indexOf(clip.url)
    fun edge(more: Boolean) = if (more) Night.Icon else Night.Divider
    Row(
        controls.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
        if (here >= 0) Arrangement.SpaceEvenly else Arrangement.spacedBy(30.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (here >= 0) {
            IconTap(R.drawable.ic_previous, "Previous video", tint = edge(here > 0)) { remote.step(-1, onOpen) }
        }
        Skip(forward = false) { remote.skip(shown, -Playback.SKIP_MS) }
        PlayButton(shown.playing, 72.dp) { remote.toggle(shown, onOpen) }
        Skip(forward = true) { remote.skip(shown, Playback.SKIP_MS) }
        if (here >= 0) {
            IconTap(R.drawable.ic_next, "Next video", tint = edge(here < queue.videos.lastIndex)) {
                remote.step(1, onOpen)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpeedButton(clip.speed, Modifier.weight(1f)) { open(Sheet.VideoSpeed(clip)) }
        SleepButton(Modifier.weight(1f), open)
    }
    if (here >= 0) {
        Box(Modifier.padding(top = 8.dp)) {
            Extra("Queue, ${here + 1} of ${queue.videos.size}", R.drawable.ic_queue, false, Modifier.fillMaxWidth()) {
                open(Sheet.VideoQueue)
            }
        }
    }
}

/** The moving picture. Without [player] there is only the logo. */
@Composable
fun Picture(player: Player?, modifier: Modifier) = Box(
    modifier.fillMaxWidth().aspectRatio(16 / 9f).background(
        if (player == null) Night.Artwork else androidx.compose.ui.graphics.SolidColor(Color.Black),
        PictureShape
    ),
    Alignment.Center
) {
    if (player == null) {
        Icon(painterResource(R.drawable.ic_elajazz), null, Modifier.size(72.dp), Color.Unspecified)
        return@Box
    }
    var shape by remember { mutableFloatStateOf(16 / 9f) }
    DisposableEffect(player) {
        fun use(size: VideoSize) {
            if (size.height > 0) shape = size.width * size.pixelWidthHeightRatio / size.height
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) = use(videoSize)
        }
        use(player.videoSize)
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // A fresh surface for each connection, so that the picture comes back after the phone was locked.
    key(player) {
        AndroidView(
            { TextureView(it).also(player::setVideoTextureView) },
            // Tall videos fill the height, wide ones the width.
            if (shape < 16 / 9f) Modifier.fillMaxHeight().aspectRatio(shape, true)
            else Modifier.fillMaxWidth().aspectRatio(shape),
            onRelease = player::clearVideoTextureView
        )
    }
}
