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
    link: LinkState,
    onOpen: (String) -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) = Column(Modifier.fillMaxSize()) {
    val scope = rememberCoroutineScope()
    val watch = { url: String ->
        search.open = false
        onOpen(url)
        scope.launch { list.scrollToItem(0) }
        Unit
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
        SearchPage(search, remote.clip?.url, watch)
        return@Column
    }
    val videos = Store.data.videos
    val more = search.hits.filter { it.url != remote.clip?.url }.take(4)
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
            items(more) { HitRow(it, false) { watch(it.url) } }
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
        val link = YouTubeLink.find(search.text)
        if (link != null) watch(link) else search.search(search.text)
    }
}

@Composable
private fun SearchPage(search: VideoSearch, current: String?, watch: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val find = { words: String ->
        focus.clearFocus()
        search.search(words)
    }
    if (search.showsResults) {
        Results(search, current, watch)
        return
    }
    val link = YouTubeLink.find(search.text)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        when {
            link != null -> item {
                Idea("Watch this link", R.drawable.ic_play, Night.Gold, { focus.clearFocus(); watch(link) })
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
private fun Results(search: VideoSearch, current: String?, watch: (String) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(list, search) {
        // Ask for more just before the end comes into view.
        snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= search.hits.size - 4 }
            .collect { near -> if (near && search.hits.isNotEmpty()) search.more() }
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = 6.dp)) {
        items(search.hits, key = { it.url }) { HitRow(it, it.url == current) { watch(it.url) } }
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
                search.hits.isEmpty() -> Note("No videos found.", Modifier.padding(4.dp, 20.dp))
            }
        }
    }
}

@Composable
private fun HitRow(
    hit: Hit,
    current: Boolean,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 136.dp,
    onClick: () -> Unit
) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
    Arrangement.spacedBy(12.dp)
) {
    Thumbnail(hit.url, hit.duration, width)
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
    if (shown.duration > 0) Times(shown.duration, position)
    if (shown.error) {
        Note("The video stopped. Press Play to try again.", color = Night.Error)
    }
    Row(
        controls.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
        Arrangement.spacedBy(30.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        Skip(forward = false) { remote.skip(shown, -Playback.SKIP_MS) }
        PlayButton(shown.playing, 72.dp) { remote.toggle(shown, onOpen) }
        Skip(forward = true) { remote.skip(shown, Playback.SKIP_MS) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpeedButton(clip.speed, Modifier.weight(1f)) { open(Sheet.VideoSpeed(clip)) }
        SleepButton(Modifier.weight(1f), open)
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
