package com.elajazz.nightlisten

import android.view.TextureView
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize

/** The link being opened, and what went wrong with it. */
data class LinkState(val text: String = "", val loading: Boolean = false, val problem: String? = null)

@Composable
fun VideoPage(
    remote: Remote,
    list: LazyListState,
    link: LinkState,
    onLink: (String) -> Unit,
    onOpen: (String) -> Unit,
    open: (Sheet) -> Unit,
    controls: Modifier
) = LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 10.dp, bottom = 20.dp)) {
    item {
        val clip = remote.clip
        val shown = remote.video
        FrontCard {
            if (clip == null || shown == null) {
                Picture(null, Modifier.padding(bottom = 12.dp))
                Text("Watch or just listen", style = MaterialTheme.typography.headlineMedium)
                Note(
                    "Paste a YouTube link below, or press Share in YouTube and choose NightListen. " +
                        "The sound carries on when you lock the phone."
                )
            } else {
                VideoCard(clip, shown, link.loading, remote, onOpen, open, controls)
            }
        }
    }
    item {
        Text(
            "Open a video",
            Modifier.padding(2.dp, 18.dp, 2.dp, 10.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium
        )
        val focus = LocalFocusManager.current
        val canOpen = link.text.isNotBlank() && !link.loading
        val go = {
            focus.clearFocus()
            onOpen(link.text)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(
                link.text, onLink, "Paste a YouTube link", Modifier.weight(1f),
                KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go)
            ) { if (canOpen) go() }
            Button(
                go,
                Modifier.height(56.dp),
                enabled = canOpen,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 18.dp)
            ) { Text("Watch") }
        }
        val message = link.problem ?: "Finding the video…".takeIf { link.loading }
        if (message != null) {
            Note(
                message,
                Modifier.padding(2.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                if (link.problem != null) Night.Error else Night.Muted
            )
        }
    }
    val videos = Store.data.videos
    if (videos.isNotEmpty()) {
        item {
            Text(
                "My videos",
                Modifier.padding(2.dp, 18.dp, 2.dp, 6.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium
            )
        }
    }
    items(videos) { video ->
        val current = video.url == remote.clip?.url
        Row(
            Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(role = Role.Button) {
                onOpen(video.url)
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    video.title,
                    color = if (current) Night.Gold else Night.Ivory,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge
                )
                val stopped =
                    if (video.position > 0 && !current) ", stopped at ${clock(video.position)}" else ""
                Note(video.author + stopped, lines = 1)
            }
            if (video.duration > 0) Time(Modifier.padding(start = 8.dp)) { video.duration }
            IconTap(R.drawable.ic_close, "Remove ${video.title}", size = 18.dp) {
                val before = Store.data.videos
                Store.edit { saved -> saved.copy(videos = saved.videos.filter { it.url != video.url }) }
                remote.say("Removed ${video.title}.") { Store.edit { it.copy(videos = before) } }
            }
        }
        HorizontalDivider(color = Night.Line)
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
    SwipeZone(shown, remote, Modifier.padding(bottom = 12.dp), { preview = it }) {
        Picture(remote.player.takeIf { remote.now.id == clip.url }, Modifier)
        if (shown.playing && shown.buffering || loading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    Titles(clip.title, clip.author, "")
    if (shown.duration > 0) {
        SeekBar("Position", { remote.position(shown) }, 0..shown.duration, null, preview) { remote.seek(shown, it) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Time { preview ?: remote.position(shown) }
            Time { shown.duration }
        }
    }
    if (shown.error) {
        Note("The video stopped. Press Play to try again.", color = Night.Error)
    }
    Row(
        controls.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        Skip(forward = false) { remote.skip(shown, -Playback.SKIP_MS) }
        PlayButton(shown.playing) { remote.toggle(shown, onOpen) }
        Skip(forward = true) { remote.skip(shown, Playback.SKIP_MS) }
    }
    ToolRow("Speed", R.drawable.ic_speed) {
        Stepper(
            "speed", speedText(clip.speed),
            { remote.setSpeed(clip, clip.speed + it * 0.05f) },
            { open(Sheet.VideoSpeed(clip)) }
        )
    }
}

/** The moving picture. Without [player] there is only the logo. */
@Composable
fun Picture(player: Player?, modifier: Modifier) = Box(
    modifier.fillMaxWidth().aspectRatio(16 / 9f).background(
        if (player == null) Night.Artwork else androidx.compose.ui.graphics.SolidColor(Color.Black),
        RoundedCornerShape(14.dp)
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
    AndroidView(
        ::TextureView,
        // Tall videos fill the height, wide ones the width.
        if (shape < 16 / 9f) Modifier.fillMaxHeight().aspectRatio(shape, true)
        else Modifier.fillMaxWidth().aspectRatio(shape),
        onRelease = player::clearVideoTextureView,
        update = player::setVideoTextureView
    )
}
