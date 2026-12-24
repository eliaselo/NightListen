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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize

/** The link being opened, and what went wrong with it. */
data class LinkState(val text: String = "", val loading: Boolean = false, val problem: String? = null)

@Composable
fun VideoPage(
    remote: Remote,
    list: LazyListState,
    search: VideoSearch,
    lists: VideoLists,
    link: LinkState,
    ways: Ways
) = Column(Modifier.fillMaxSize()) {
    val show = { list: VideoList -> lists.show(list) { remote.extendQueue(list.url, it) } }
    val queueUp = { hit: Hit -> remote.queueUp(hit) { ways.watch(hit) } }
    lists.shown?.let { list ->
        BackHandler { lists.close() }
        ListPage(list, lists, remote.clip?.url, { show(list) }) { videos, from ->
            remote.playList(list, videos, from) { ways.watch(from) }
        }
        return@Column
    }
    if (!search.open) PageTop("Video")
    SearchBox(search, ways)
    val message = link.problem ?: "Finding the video…".takeIf { link.loading }
    if (message != null) {
        Note(
            message,
            Modifier.edges().padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            if (link.problem != null) Night.Error else Night.Muted
        )
    }
    if (search.open) {
        SearchPage(search, remote.clip?.url, ways, queueUp) {
            show(VideoList(it.url, it.title, it.author, it.videos ?: 0, it.picture))
        }
        return@Column
    }
    val saved = Store.data
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 28.dp)) {
        if (saved.searches.isNotEmpty()) {
            item {
                Shelf(8.dp) { items(saved.searches) { words -> Chip(words, false) { search.search(words) } } }
                Spacer(Modifier.height(20.dp))
            }
        }
        val clip = remote.clip
        if (clip == null) {
            item {
                FrontCard(Modifier.edges()) {
                    Text("Watch or just listen", style = MaterialTheme.typography.headlineMedium)
                    Note(
                        "Search for a video above, or press Share in YouTube and choose NightListen. " +
                            "The sound carries on when you lock the phone.",
                        Modifier.padding(top = 6.dp)
                    )
                }
            }
        } else {
            item { LastVideo(clip, remote, ways) }
        }
        if (saved.lists.isNotEmpty()) {
            item {
                Heading("YouTube playlists")
                Shelf { items(saved.lists, key = { it.url }) { ListCard(it, remote) { show(it) } } }
            }
        }
        val loved = saved.videos.filter { saved.notes(it.url).favourite }
        if (loved.isNotEmpty()) item { Heading("Favourites") }
        items(loved) { VideoRow(it, remote, ways, removable = false) }
        val others = saved.videos.filter { it.url != clip?.url }
        if (others.isNotEmpty()) item { Heading("Watched lately") }
        items(others) { VideoRow(it, remote, ways, removable = true) }
    }
}

/** The video to carry on with, as wide as the screen. */
@Composable
private fun LastVideo(video: Video, remote: Remote, ways: Ways) = Column(
    Modifier.clickable(role = Role.Button, onClickLabel = "Open ${video.title}") { ways.start(video) }
) {
    val shown = remote.video ?: return@Column
    Picture(videoArt(video.url, 372.dp), Modifier.fillMaxWidth().aspectRatio(16 / 9f))
    ProgressLine { if (shown.duration > 0) remote.position(shown) / shown.duration.toFloat() else 0f }
    Row(
        Modifier.edges().padding(top = 14.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                video.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 24.sp)
            )
            val left = if (shown.duration > 0) minutesLeft(shown.duration - remote.position(shown)) else null
            Note(listOfNotNull(video.author, left).joinToString(), Modifier.padding(top = 3.dp), lines = 1)
        }
        PlayButton(shown.playing, 52.dp, title = video.title) { remote.toggle(shown, ways.find) }
    }
}

@Composable
private fun ListCard(list: VideoList, remote: Remote, onOpen: () -> Unit) =
    Column(Modifier.width(262.dp).clickable(role = Role.Button, onClick = onOpen)) {
        // More pictures lie behind the first.
        val top = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(5.dp).background(Color(0xFF33405A), top))
        Box(Modifier.fillMaxWidth().padding(horizontal = 9.dp).height(4.dp).background(Color(0xFF4B5B7C), top))
        Picture(
            videoArt(list.picture.ifEmpty { list.url }, 262.dp),
            Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(PictureShape)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Name(list.name)
                val playing = list.url == Store.data.videoQueue.source
                Note("${list.count} videos" + if (playing) ", playing in order" else "", lines = 1)
            }
            IconTap(R.drawable.ic_close, "Remove ${list.name}", tint = Night.Muted, size = 16.dp) {
                val before = Store.data.lists
                Store.edit { it.copy(lists = it.lists - list) }
                remote.say("Removed ${list.name}.") { Store.edit { it.copy(lists = before) } }
            }
        }
    }

@Composable
private fun VideoRow(video: Video, remote: Remote, ways: Ways, removable: Boolean) =
    Row(Modifier.padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val current = video.url == remote.clip?.url
        val stopped = if (video.position > 0 && !current) "Stopped at ${clock(video.position)}" else ""
        val hit = Hit(video.url, video.title, video.author, video.duration, stopped)
        HitRow(hit, current, Modifier.weight(1f)) { ways.start(video) }
        if (!removable) return@Row
        IconTap(R.drawable.ic_close, "Remove ${video.title}", tint = Night.Muted, size = 18.dp) {
            val before = Store.data.videos
            Store.edit { saved -> saved.copy(videos = saved.videos.filter { it.url != video.url }) }
            remote.say("Removed ${video.title}.") { Store.edit { it.copy(videos = before) } }
        }
    }

/** Opens the link in the search box. */
private fun follow(search: VideoSearch, ways: Ways) {
    search.open = false
    ways.link(search.text)
}

/** Searches YouTube, or takes a pasted link. */
@Composable
private fun SearchBox(search: VideoSearch, ways: Ways) {
    val focus = LocalFocusManager.current
    val close = {
        focus.clearFocus()
        search.open = false
    }
    BackHandler(search.open, close)
    Field(
        search.text, search::type, "Search YouTube or paste a link",
        Modifier.edges().padding(top = if (search.open) 14.dp else 0.dp, bottom = 14.dp).fillMaxWidth().onFocusChanged { if (it.isFocused) search.open = true },
        leading = {
            if (search.open) IconTap(R.drawable.ic_arrow_back, "Close search", tint = Night.Gold, onClick = close)
            else Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Night.Muted)
        },
        trailing = if (search.text.isEmpty()) null else {
            { IconTap(R.drawable.ic_close, "Clear search", size = 18.dp) { search.clear() } }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    ) {
        focus.clearFocus()
        if (isLink(search.text)) follow(search, ways) else search.search(search.text)
    }
}

@Composable
private fun SearchPage(
    search: VideoSearch,
    current: String?,
    ways: Ways,
    queueUp: (Hit) -> Unit,
    showList: (Hit) -> Unit
) {
    val focus = LocalFocusManager.current
    val find = { words: String ->
        focus.clearFocus()
        search.search(words)
    }
    if (search.showsResults) {
        Results(search, current, ways, queueUp, showList)
        return
    }
    LazyColumn(Modifier.edges().fillMaxSize(), contentPadding = PaddingValues(bottom = 6.dp)) {
        when {
            isLink(search.text) -> item {
                val about = if (YouTubeLink.find(search.text) == null) "Open this playlist" else "Play this link"
                Idea(about, R.drawable.ic_play, Night.Gold, { focus.clearFocus(); follow(search, ways) })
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
    ways: Ways,
    queueUp: (Hit) -> Unit,
    showList: (Hit) -> Unit
) {
    val list = rememberLazyListState()
    LaunchedEffect(list, search) {
        // Ask for more just before the end comes into view.
        snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= search.hits.size - 4 }
            .collect { near -> if (near && search.hits.isNotEmpty()) search.more() }
    }
    LazyColumn(Modifier.edges().fillMaxSize(), list, PaddingValues(bottom = 6.dp)) {
        item {
            Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
                Chip("Videos", !search.lists) { search.look(forLists = false) }
                Chip("Playlists", search.lists) { search.look(forLists = true) }
            }
        }
        items(search.hits, key = { it.url }) {
            if (it.videos != null) HitRow(it, false) { showList(it) }
            else QueueableRow(it, it.url == current, { queueUp(it) }) { ways.watch(it) }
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
) = LazyColumn(Modifier.edges().fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp)) {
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
                BigButton("Play all", R.drawable.ic_play, true, Modifier.weight(1f)) { play(hits, hits.first()) }
                BigButton("Shuffle", R.drawable.ic_shuffle, false, Modifier.weight(1f)) {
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
fun QueueableRow(hit: Hit, current: Boolean, onQueue: () -> Unit, onClick: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        HitRow(hit, current, Modifier.weight(1f), onClick = onClick)
        IconTap(R.drawable.ic_plus, "Add ${hit.title} to the queue", size = 20.dp, onClick = onQueue)
    }

@Composable
fun HitRow(hit: Hit, current: Boolean, modifier: Modifier = Modifier, width: Dp = 128.dp, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically
) {
    Picture(
        videoArt(hit.picture.ifEmpty { hit.url }, width),
        Modifier.width(width).aspectRatio(16 / 9f).clip(RoundedCornerShape(10.dp))
    )
    Column(Modifier.weight(1f)) {
        Name(hit.title, color = if (current) Night.Gold else Night.Ivory, lines = 2)
        val length = if (hit.videos != null) null else if (hit.duration > 0) clock(hit.duration) else "Live"
        Note(listOfNotNull(hit.author.ifBlank { null }, length).joinToString(), lines = 1)
        if (hit.about.isNotEmpty()) Note(hit.about, lines = 1)
    }
}

/** The moving picture. */
@Composable
fun Screen(player: Player, modifier: Modifier) = Box(
    modifier.fillMaxWidth().aspectRatio(16 / 9f).background(
        Color.Black
    ),
    Alignment.Center
) {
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
