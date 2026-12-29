package com.elajazz.nightlisten

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The full-screen player. The page takes the colour of the cover. */
@Composable
fun PlayerPage(
    thing: Playable,
    remote: Remote,
    link: LinkState,
    search: VideoSearch,
    onAddVoice: () -> Unit,
    ways: Ways,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val art = if (thing is Video) videoArt(thing.url, 372.dp) else artOf(thing, 280.dp)
    val tint = art?.tint ?: tintOf(thing)
    val flood by animateColorAsState(tint.flood, tween(700), label = "page")
    Box(
        Modifier
            .fillMaxSize()
            .background(Night.Canvas)
            .background(Brush.verticalGradient(0f to flood, 0.64f to Night.Canvas))
            // Taps between the buttons must not reach the page below.
            .pointerInput(Unit) {}
    ) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val high = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (thing) {
                    is Song -> SongPlayer(thing, remote, tint, high, ways, onClose)
                    is Video -> VideoPlayer(thing, art, remote, link, search, tint, ways, onClose)
                    is Book -> BookPlayer(thing, remote, high, onAddVoice, ways, onClose)
                }
            }
        }
    }
}

@Composable
private fun Top(from: String, remote: Remote, onClose: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .height(56.dp)
        .pointerInput(Unit) {
            // Pulling the top down closes the player too.
            var pulled = 0f
            detectVerticalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled > 60.dp.toPx()) onClose() }) { change, by ->
                change.consume()
                pulled += by
            }
        }
        .padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    IconTap(R.drawable.ic_down, "Close the player", tint = Night.Ivory, size = 26.dp, onClick = onClose)
    Text(
        from, Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium
    )
    LampSwitch(Store.data.lamp, remote::setLamp)
    Box(Modifier.size(48.dp), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_elajazz), null, Modifier.size(30.dp, 32.dp), Color.Unspecified)
    }
}

/** Lets the sound walk away from someone who falls asleep, or not. */
@Composable
private fun LampSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Box(
    Modifier
        .size(48.dp)
        .clip(CircleShape)
        .toggleable(on, role = Role.Switch, onValueChange = onChange)
        .semantics { contentDescription = "The Lamp, follows your sleep" },
    Alignment.Center
) {
    if (on) Box(Modifier.size(38.dp).background(Night.Gold.copy(alpha = 0.2f), CircleShape))
    Icon(
        painterResource(if (on) R.drawable.ic_lamp_on else R.drawable.ic_lamp), null,
        Modifier.size(24.dp), if (on) Night.Gold else Night.Icon
    )
}

/** Everything but the ring has its own height. The ring takes what is left of the screen. */
@Composable
private fun RingAndRest(high: Dp, ring: @Composable (Dp) -> Unit, rest: @Composable ColumnScope.() -> Unit) =
    Layout({
        Column(Modifier.edges().padding(bottom = 12.dp), content = rest)
        BoxWithConstraints(Modifier.edges().fillMaxSize(), Alignment.Center) { ring(minOf(maxWidth, maxHeight)) }
    }) { parts, limits ->
        val below = parts[0].measure(limits.copy(minHeight = 0))
        val left = (high - 56.dp).roundToPx() - below.height
        val room = left.coerceIn(SMALLEST_RING.roundToPx(), LARGEST_RING.roundToPx())
        val above = parts[1].measure(limits.copy(minHeight = room, maxHeight = room))
        // With more room than the ring wants, everything moves apart a little.
        val spare = (left - room).coerceAtLeast(0)
        layout(limits.maxWidth, room + spare + below.height) {
            above.place(0, spare / 2)
            below.place(0, room + spare)
        }
    }

private val SMALLEST_RING = 210.dp
private val LARGEST_RING = 372.dp

/** The large title on the left and the heart on the right. */
@Composable
private fun Titles(thing: Playable, about: String, badge: String = "", heart: Boolean = true) = Row(
    Modifier.fillMaxWidth().padding(top = 12.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Text(
            thing.title, Modifier.semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge
        )
        Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(8.dp)) {
            Text(
                about, Modifier.weight(1f, fill = false),
                color = Night.Icon,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge
            )
            if (badge.isNotEmpty()) Text(badge, color = Night.Gold, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (heart) {
        val on = Store.data.notes(thing.key).favourite
        IconTap(
            if (on) R.drawable.ic_heart_full else R.drawable.ic_heart, "Favourite ${thing.title}",
            Modifier.semantics { selected = on },
            if (on) Night.Gold else Night.Ivory, 26.dp
        ) { toggleFavourite(thing.key) }
    }
}

/** Previous, back, play, forward, next. */
@Composable
private fun Keys(
    playing: Boolean,
    onToggle: () -> Unit,
    onSkip: (Boolean) -> Unit,
    previous: String,
    onPrevious: (() -> Unit)?,
    next: String,
    onNext: (() -> Unit)?
) = Row(
    Modifier.fillMaxWidth().padding(top = 2.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically
) {
    @Composable
    fun Step(icon: Int, label: String, action: (() -> Unit)?) =
        IconTap(icon, label, tint = if (action != null) Night.Ivory else Night.Divider, size = 26.dp) { action?.invoke() }
    Step(R.drawable.ic_previous, previous, onPrevious)
    Skip(forward = false) { onSkip(false) }
    PlayButton(playing, 70.dp, onClick = onToggle)
    Skip(forward = true) { onSkip(true) }
    Step(R.drawable.ic_next, next, onNext)
}

@Composable
private fun Tools(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceEvenly) { content() }

@Composable
private fun Tool(text: String, icon: Int, on: Boolean, onClick: () -> Unit) {
    val color = if (on) Night.Gold else Night.Icon
    Column(
        Modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), color)
        Text(text, color = color, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SpeedTool(speed: Float, onClick: () -> Unit) =
    Tool("Speed ${timesText(speed)}", R.drawable.ic_speed, speed != 1f, onClick)

@Composable
private fun SleepTool(ways: Ways) {
    val sleep by Playback.sleep.collectAsState()
    Tool(sleepText(sleep), R.drawable.ic_sleep, sleep != Sleep.Off) { ways.sheet(Sheet.SleepTimer) }
}

@Composable
private fun EqualizerTool(ways: Ways) {
    val gains by Playback.equalizer.collectAsState()
    val name = PRESETS.entries.find { it.value == gains }?.key
    val on = gains.any { it != 0 }
    Tool(if (on && name != null) name else "Equalizer", R.drawable.ic_equalizer, on) { ways.sheet(Sheet.Equalizer) }
}

internal fun sleepText(sleep: Sleep) = when (sleep) {
    Sleep.Off -> "Sleep"
    Sleep.EndOfSong -> "At end"
    is Sleep.At -> {
        val left = (sleep.end - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        "${ceil(left / 60_000.0).toInt()} min"
    }
}

/** "1.25×", and "1×" for the speed it was made in. */
internal fun timesText(speed: Float) = if (speed == 1f) "1×" else speedText(speed)

@Composable
private fun SongPlayer(song: Song, remote: Remote, tint: Tint, high: Dp, ways: Ways, onClose: () -> Unit) {
    val shown = remote.music ?: return
    val notes = Store.data.notes(song.id)
    val loop = Playback.loop.collectAsState().value?.takeIf { it.id == song.id }
    var preview by remember { mutableStateOf<Long?>(null) }
    val length = shown.duration.coerceAtLeast(1)
    fun at(part: Float) = (part * length).toLong()
    val position = { preview ?: remote.position(shown) }
    val queue = Store.data.queue
    val from = if (queue.ids.size > 1 && queue.ids.getOrNull(queue.index) == song.id) {
        "My music, ${queue.index + 1} of ${queue.ids.size}"
    } else {
        "My music"
    }
    Top(from, remote, onClose)
    RingAndRest(high, { size ->
        SoundRing(
            song, size, shown.playing,
            place = { (position() / length.toFloat()).coerceIn(0f, 1f) },
            label = "Position",
            placeText = { clock(at(it)) },
            onPreview = { preview = it?.let(::at) },
            onSeek = { remote.seek(shown, at(it)) },
            section = loop?.let {
                val end = it.b ?: position().coerceAtLeast(it.a)
                (it.a / length.toFloat()).coerceIn(0f, 1f)..(end / length.toFloat()).coerceIn(0f, 1f)
            }
        ) { modifier, picture ->
            SwipeZone(shown, remote, modifier, CircleShape, { preview = it }, picture)
        }
    }) {
        Titles(song, song.artist, changesText(notes.copy(speed = 1f)))
        SeekBar(
            "Position bar", { remote.position(shown) }, 0..shown.duration, loop, preview,
            band = tint.light, onDrag = { preview = it }
        ) { remote.seek(shown, it) }
        Ends(clock(position()), clock(shown.duration))
        if (shown.error) Note("This file cannot be played.", color = Night.Error, lines = 1)
        Keys(
            shown.playing, { remote.toggle(shown) {} },
            { forward -> remote.skip(shown, if (forward) Playback.SKIP_MS else -Playback.SKIP_MS) },
            "Previous song", { remote.previous() }, "Next song", { remote.next() }
        )
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            val b = loop?.b
            val equal = Modifier.weight(1f)
            @Composable
            fun End(text: String, on: Boolean, action: () -> Unit) = BoxButton(
                text, equal, color = if (on) Night.Ink else Night.Ivory,
                fill = if (on) tint.light else Night.Glass, onClick = action
            )
            End(loop?.let { "A ${clock(it.a)}" } ?: "Set A", loop != null) { remote.setA(shown) }
            End(b?.let { "B ${clock(it)}" } ?: "Set B", b != null) { remote.setB(shown) }
            if (loop != null) {
                BoxButton("", Modifier.size(44.dp, 48.dp), R.drawable.ic_close, label = "Clear A and B") { remote.clearLoop() }
            }
            BoxButton(
                timesText(notes.speed), equal, R.drawable.ic_speed,
                if (notes.speed != 1f) Night.Gold else Night.Ivory, label = "Speed ${speedText(notes.speed)}"
            ) { ways.sheet(Sheet.SongSpeed(song)) }
        }
        if (notes.parts.isNotEmpty() || loop?.b != null) {
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                Arrangement.spacedBy(8.dp)
            ) {
                if (loop?.b != null) {
                    val saved = notes.parts.any { it.a == loop.a && it.b == loop.b }
                    Chip(if (saved) "Change this part" else "Save this part", false, fill = Night.Glass) {
                        ways.sheet(Sheet.RepeatPart(song))
                    }
                }
                notes.parts.forEach { part ->
                    Chip(part.name, loop?.a == part.a && loop.b == part.b, fill = Night.Glass) { remote.playPart(shown, part) }
                }
            }
        }
        if (Playback.PITCH_CHANGER) {
            ToolRow("Pitch", R.drawable.ic_pitch) {
                Stepper("pitch", pitchText(notes.pitch), { ways.sheet(Sheet.PitchChoice(song)) }) {
                    remote.setPitch(song, notes.pitch + it)
                }
            }
        }
        Tools {
            SleepTool(ways)
            EqualizerTool(ways)
            Tool("Queue", R.drawable.ic_queue, false) { ways.sheet(Sheet.SongQueue) }
        }
    }
}

@Composable
private fun VideoPlayer(
    video: Video,
    art: Art?,
    remote: Remote,
    link: LinkState,
    search: VideoSearch,
    tint: Tint,
    ways: Ways,
    onClose: () -> Unit
) {
    val coming = remote.coming != null
    val shown = (if (coming) null else remote.video) ?: Shown(video.url, false, false, 0, video.duration)
    var preview by remember { mutableStateOf<Long?>(null) }
    val length = shown.duration.coerceAtLeast(1)
    fun at(part: Float) = (part * length).toLong()
    val position = { preview ?: remote.position(shown) }
    val queue = Store.data.videoQueue
    val here = queue.indexOf(video.url)
    Top(
        if (here < 0) "YouTube" else "${queue.name.ifEmpty { "Queue" }}, ${here + 1} of ${queue.videos.size}",
        remote, onClose
    )
    SwipeZone(shown, remote, shape = RectangleShape, onPreview = { preview = it }) {
        val player = remote.player.takeIf { remote.now.id == video.url }
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f)) {
            Picture(art, Modifier.matchParentSize())
            if (player != null) Screen(player, Modifier)
        }
        if (coming && link.loading || shown.playing && shown.buffering) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    Column(Modifier.edges()) {
        Spacer(Modifier.height(12.dp))
        SoundBars(
            video.url, false, shown.playing,
            place = { (position() / length.toFloat()).coerceIn(0f, 1f) },
            light = tint.light,
            label = "Position",
            placeText = { clock(at(it)) },
            onPreview = { preview = it?.let(::at) },
            onSeek = { if (shown.duration > 0) remote.seek(shown, at(it)) }
        )
        Titles(video, video.author, heart = !coming)
        val problem = link.problem.takeIf { coming }
        when {
            problem != null -> Note(problem, Modifier.padding(top = 8.dp), Night.Error)
            shown.error -> Note("The video stopped. Press Play to try again.", Modifier.padding(top = 8.dp), Night.Error)
        }
        if (shown.live) {
            Note("Live", Modifier.padding(vertical = 14.dp), Night.Gold)
        } else {
            SeekBar("Position bar", { remote.position(shown) }, 0..shown.duration, null, preview, onDrag = { preview = it }) {
                remote.seek(shown, it)
            }
            Ends(clock(position()), clock(shown.duration))
        }
        fun step(by: Int): (() -> Unit)? =
            if (here < 0 || here + by !in queue.videos.indices) null else ({ remote.step(by, ways.find) })
        Keys(
            shown.playing, { if (coming) ways.find(video.url) else remote.toggle(shown, ways.find) },
            { forward -> remote.skip(shown, if (forward) Playback.SKIP_MS else -Playback.SKIP_MS) },
            "Previous video", step(-1), "Next video", step(1)
        )
        Tools {
            SpeedTool(video.speed) { ways.sheet(Sheet.VideoSpeed(video)) }
            SleepTool(ways)
            EqualizerTool(ways)
            Tool("Queue", R.drawable.ic_queue, false) { ways.sheet(Sheet.VideoQueue) }
        }
        val next = queue.after(video.url).take(3)
        if (next.isNotEmpty()) SmallHeading("Up next")
        next.forEach { hit ->
            HitRow(hit, false) { remote.step(queue.indexOf(hit.url) - here, ways.find) }
        }
        val more = if (next.isEmpty()) search.hits.filter { it.videos == null && it.url != video.url }.take(4) else emptyList()
        if (more.isNotEmpty()) SmallHeading("More from your search")
        more.forEach { hit ->
            QueueableRow(hit, false, { remote.queueUp(hit) { ways.watch(hit) } }) { ways.watch(hit) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SmallHeading(text: String) = Text(
    text, Modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() },
    style = MaterialTheme.typography.headlineMedium
)

@Composable
private fun BookPlayer(book: Book, remote: Remote, high: Dp, onAddVoice: () -> Unit, ways: Ways, onClose: () -> Unit) {
    val text = wordsOf(book)
    val piece = remote.piece(book)
    val here = remote.isIn(book)
    val playing = here && remote.now.playing
    val last = (book.pieces - 1).coerceAtLeast(1)
    fun at(part: Float) = (part * last).roundToInt()
    var preview by remember { mutableStateOf<Int?>(null) }
    val chosen = preview ?: piece
    Top(text?.chapterAt(chosen)?.title ?: "Book", remote, onClose)
    RingAndRest(high, { size ->
        SoundRing(
            book, size, playing,
            place = { ((preview ?: piece) / last.toFloat()).coerceIn(0f, 1f) },
            label = "Place in the book",
            placeText = { "${percent(book, at(it))}%" },
            onPreview = { preview = it?.let(::at) },
            onSeek = { remote.move(book, at(it)) }
        ) { modifier, picture ->
            if (text == null) Box(modifier, content = picture)
            else SwipeZone(
                Moving(
                    { text.millisecondsBefore(piece) },
                    text.millisecondsBefore(text.pieces.size),
                    { from, to -> remote.slide(book, text, to - from) },
                    { forward -> remote.skip(book, forward) },
                    clock = false
                ),
                modifier, CircleShape, { place -> preview = place?.let(text::pieceAt) }, picture
            )
        }
    }) {
        if (text != null) Spoken(text, piece, playing, here && remote.now.buffering, here && remote.now.error, onAddVoice)
        Titles(book, book.author)
        if (text != null) {
            SeekBar(
                "Position bar",
                { text.millisecondsBefore(piece) },
                0..text.millisecondsBefore(text.pieces.lastIndex),
                preview = preview?.let(text::millisecondsBefore),
                text = { "${percent(book, text.pieceAt(it))}%" },
                onDrag = { preview = it?.let(text::pieceAt) }
            ) { remote.move(book, text.pieceAt(it)) }
        }
        Ends("${percent(book, chosen)}%", text?.let { leftText(it.millisecondsLeft(chosen, book.speed)) }.orEmpty())
        Keys(
            playing, { remote.toggle(book) }, { forward -> remote.skip(book, forward) },
            "Back a few sentences", { remote.move(book, piece - 1) },
            "Forward a few sentences", { remote.move(book, piece + 1) }
        )
        Tools {
            SpeedTool(book.speed) { ways.sheet(Sheet.BookSpeed(book)) }
            if (text?.speech != Speech.Amharic) {
                Tool("Voice", R.drawable.ic_voice, Store.data.voice.isNotEmpty()) { ways.sheet(Sheet.Voices) }
            }
            Tool(if (text?.pages == true) "Pages" else "Chapters", R.drawable.ic_list, false) {
                ways.sheet(Sheet.Chapters(book))
            }
            SleepTool(ways)
        }
    }
}

/** The sentence that is being read, or why nothing can be read. */
@Composable
private fun Spoken(
    text: BookText, piece: Int, playing: Boolean, waiting: Boolean, error: Boolean, onAddVoice: () -> Unit
) {
    val missing by Speaker.missing.collectAsState()
    when {
        text.speech == Speech.Amharic && !Speaker.AMHARIC_VOICE -> Note(
            "Amharic books cannot be read aloud yet. The Amharic voice will come in a later update.",
            Modifier.padding(top = 8.dp), Night.Ivory, 3
        )
        missing && text.speech == Speech.English -> NoVoiceNote(onAddVoice)
        error -> Note("The voice stopped. Press Play to try again.", Modifier.padding(top = 8.dp), Night.Error)
        else -> text.pieces.getOrNull(piece)?.let {
            Text(
                it, Modifier.fillMaxWidth().padding(top = 8.dp),
                color = if (playing) Night.Ivory else Night.Muted,
                minLines = 2,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
            )
            // Always there, so that the keys below do not jump.
            Note(if (playing && waiting) "Getting the voice ready…" else "", Modifier.padding(top = 4.dp), lines = 1)
        }
    }
}
