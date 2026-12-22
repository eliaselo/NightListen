package com.elajazz.nightlisten

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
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
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "NightListen",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = link,
                onValueChange = onLinkChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("YouTube link") },
                singleLine = true
            )
            Spacer(Modifier.height(12.dp))
            Button(onOpen, Modifier.fillMaxWidth(), enabled = link.isNotBlank() && !loading) {
                Text("Listen")
            }
            Spacer(Modifier.height(48.dp))

            if (loading || now.buffering) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
            }
            val problem = message ?: "Playback stopped. Press Play to try again.".takeIf { now.error }
            if (problem != null) {
                Text(problem, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
            }

            if (player == null || now.title.isEmpty()) {
                Text(
                    "Paste a link, or press Share in YouTube and choose NightListen.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                Controls(player, now)
            }
        }
    }
}

@Composable
private fun Controls(player: Player, now: NowPlaying) {
    Text(now.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Text(now.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(24.dp))
    if (now.duration > 0) {
        var dragged by remember { mutableStateOf<Float?>(null) }
        val shown = dragged ?: now.position.toFloat().coerceAtMost(now.duration.toFloat())
        Slider(
            value = shown,
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                dragged?.let { player.seekTo(it.toLong()) }
                dragged = null
            },
            valueRange = 0f..now.duration.toFloat()
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(clock(shown.toLong()))
            Text(clock(now.duration))
        }
        Spacer(Modifier.height(16.dp))
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(onClick = { player.seekBack() }) { Text("−15 s") }
        Button(onClick = { if (now.wantsToPlay) player.pause() else player.resume() }) {
            Text(if (now.wantsToPlay) "Pause" else "Play")
        }
        FilledTonalButton(onClick = { player.seekForward() }) { Text("+15 s") }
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
