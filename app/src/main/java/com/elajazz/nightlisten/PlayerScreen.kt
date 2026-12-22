package com.elajazz.nightlisten

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.delay

private data class NowPlaying(
    val title: String = "",
    val artist: String = "",
    val wantsToPlay: Boolean = false,
    val buffering: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val error: Boolean = false
)

private fun Player.read() = NowPlaying(
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    wantsToPlay = playWhenReady && playbackState != Player.STATE_ENDED &&
        playbackState != Player.STATE_IDLE,
    buffering = playbackState == Player.STATE_BUFFERING,
    position = currentPosition.coerceAtLeast(0),
    duration = if (duration == C.TIME_UNSET || isCurrentMediaItemLive) 0 else duration,
    error = playerError != null
)

@Composable
fun PlayerScreen(
    player: Player?,
    link: String,
    onLinkChange: (String) -> Unit,
    loading: Boolean,
    message: String?,
    onOpen: () -> Unit
) {
    var now by remember { mutableStateOf(NowPlaying()) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                now = player.read()
            }
        }
        player?.let {
            now = it.read()
            it.addListener(listener)
        }
        onDispose { player?.removeListener(listener) }
    }
    LaunchedEffect(player, now.wantsToPlay) {
        while (player != null && now.wantsToPlay) {
            now = player.read()
            delay(500)
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            Header()
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Night.Card, CardShape)
                    .border(1.dp, Night.CardEdge, CardShape)
                    .padding(17.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_note), null, Modifier.size(15.dp), Night.Gold)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "YouTube sound",
                        color = Night.Gold,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Text("Your listening space", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                LinkEntry(link, onLinkChange, loading, onOpen)

                val problem = message
                    ?: "Playback stopped. Press Play to try again.".takeIf { now.error }
                val hint = when {
                    problem != null -> problem
                    loading -> "Finding the sound…"
                    now.buffering -> "Loading…"
                    now.title.isEmpty() ->
                        "Paste a link, or press Share in YouTube and choose NightListen."
                    else -> null
                }
                if (hint != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        hint,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (problem != null) Night.Error else Night.Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (player != null && now.title.isNotEmpty()) {
                    FadingLine()
                    Controls(player, now)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 18.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_moon), null, Modifier.size(16.dp), Night.Gold)
                    Spacer(Modifier.width(6.dp))
                    Text("NightListen", color = Night.Gold, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    "Made for quieter evenings.",
                    Modifier.weight(1f).padding(start = 16.dp),
                    textAlign = TextAlign.End,
                    color = Night.Muted,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

private val CardShape = RoundedCornerShape(24.dp)

@Composable
private fun Header() {
    Row(Modifier.heightIn(min = 76.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).background(Night.Tile, RoundedCornerShape(13.dp)),
            Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_moon), null, Modifier.size(19.dp), Night.Gold)
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text("NightListen", style = MaterialTheme.typography.titleMedium)
            Text(
                "A quieter place to listen",
                color = Night.Muted,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
    HorizontalDivider(color = Night.Line)
}

@Composable
private fun LinkEntry(
    link: String,
    onLinkChange: (String) -> Unit,
    loading: Boolean,
    onOpen: () -> Unit
) {
    val canOpen = link.isNotBlank() && !loading
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = link,
            onValueChange = onLinkChange,
            modifier = Modifier.weight(1f).semantics { contentDescription = "YouTube link" },
            placeholder = { Text("Paste a YouTube link", maxLines = 1) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(onGo = { if (canOpen) onOpen() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Night.Input,
                unfocusedContainerColor = Night.Input
            )
        )
        Button(
            onOpen,
            Modifier.height(56.dp),
            enabled = canOpen,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 18.dp)
        ) {
            Text("Listen")
        }
    }
}

@Composable
private fun FadingLine() = Box(
    Modifier
        .padding(vertical = 17.dp)
        .fillMaxWidth()
        .height(1.dp)
        .background(
            Brush.horizontalGradient(
                0f to Color.Transparent,
                0.12f to Night.Divider,
                0.88f to Night.Divider,
                1f to Color.Transparent
            )
        )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controls(player: Player, now: NowPlaying) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(15.dp)
        Box(
            Modifier.size(58.dp).background(Night.Artwork, shape).border(1.dp, Night.TileEdge, shape),
            Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_moon_thin), null, Modifier.size(32.dp), Night.Gold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                now.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                now.artist,
                color = Night.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
    if (now.duration > 0) {
        var dragged by remember { mutableStateOf<Float?>(null) }
        val shown = dragged ?: now.position.toFloat().coerceAtMost(now.duration.toFloat())
        Spacer(Modifier.height(10.dp))
        Slider(
            value = shown,
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                dragged?.let { player.seekTo(it.toLong()) }
                dragged = null
            },
            modifier = Modifier.semantics { contentDescription = "Position" },
            valueRange = 0f..now.duration.toFloat(),
            thumb = { Box(Modifier.size(18.dp).background(Night.Gold, CircleShape)) },
            track = { ThinTrack(shown / now.duration) }
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Time(shown.toLong())
            Time(now.duration)
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(
        Modifier.fillMaxWidth(),
        Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        Skip(R.drawable.ic_back, "Back 15 seconds") { player.seekBack() }
        FilledIconButton(
            onClick = { if (now.wantsToPlay) player.pause() else player.resume() },
            modifier = Modifier.size(60.dp)
        ) {
            Icon(
                painterResource(if (now.wantsToPlay) R.drawable.ic_pause else R.drawable.ic_play),
                if (now.wantsToPlay) "Pause" else "Play",
                Modifier.size(24.dp)
            )
        }
        Skip(R.drawable.ic_forward, "Forward 15 seconds") { player.seekForward() }
    }
}

@Composable
private fun ThinTrack(played: Float) = Box(
    Modifier.fillMaxWidth().height(4.dp).background(Night.Divider, CircleShape)
) {
    Box(Modifier.fillMaxWidth(played).fillMaxHeight().background(Night.Gold, CircleShape))
}

@Composable
private fun Time(milliseconds: Long) = Text(
    clock(milliseconds),
    color = Night.Muted,
    fontFamily = FontFamily.Monospace,
    style = MaterialTheme.typography.labelMedium
)

@Composable
private fun Skip(icon: Int, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Arrangement.Center,
        Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), Night.Icon)
        Text("15 s", color = Night.Icon, style = MaterialTheme.typography.labelMedium)
    }
}

private fun Player.resume() {
    if (playbackState == Player.STATE_IDLE) prepare()
    if (playbackState == Player.STATE_ENDED) seekToDefaultPosition()
    play()
}

internal fun clock(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    val tail = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$tail" else tail
}
