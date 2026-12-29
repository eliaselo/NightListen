package com.elajazz.nightlisten

import android.media.MediaPlayer
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** The panels that slide up from the bottom. */
sealed interface Sheet {
    data class PitchChoice(val song: Song) : Sheet
    /** The part between A and B, close up. */
    data class RepeatPart(val song: Song) : Sheet
    data class SongSpeed(val song: Song) : Sheet
    data class VideoSpeed(val video: Video) : Sheet
    data class BookSpeed(val book: Book) : Sheet
    data class Chapters(val book: Book) : Sheet
    data object Voices : Sheet
    data object VideoQueue : Sheet
    data object Equalizer : Sheet
    data object SleepTimer : Sheet
    data object SongQueue : Sheet

    /** [playlist] is the one the song was shown in. */
    data class SongMenu(val song: Song, val playlist: String?) : Sheet
    data class AddToPlaylist(val song: Song) : Sheet

    /** For a folder, an artist or an album. */
    data class GroupMenu(val group: Group) : Sheet
    data object HiddenFolders : Sheet

    /** The size of the pictures and the order of a list in Music. */
    data class Layout(val view: View) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetHost(
    sheet: Sheet?,
    remote: Remote,
    arrange: Arrange,
    open: (Sheet?) -> Unit,
    removeSong: (Song) -> Unit,
    onOpen: (String) -> Unit,
    onAddVoice: () -> Unit
) {
    if (sheet == null) return
    val close = { open(null) }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Night.Sheet,
        contentColor = Night.Ivory,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null
    ) {
        Column(Modifier.imePadding().padding(20.dp, 16.dp, 20.dp, 20.dp)) {
            when (sheet) {
                is Sheet.PitchChoice -> {
                    Title("Pitch", close)
                    Choices((-6..6).toList(), Store.data.notes(sheet.song.id).pitch, ::pitchText) {
                        remote.setPitch(sheet.song, it)
                        close()
                    }
                    Note("Each step is one semitone. The speed stays the same.")
                    Note("Kept for this song only.")
                }

                is Sheet.RepeatPart -> {
                    Title("Part you repeat", close)
                    val loop = Playback.loop.collectAsState().value?.takeIf { it.id == sheet.song.id }
                    val shown = remote.music?.takeIf { it.id == sheet.song.id }
                    if (loop != null && shown != null) {
                        CloseUp(loop, shown, Store.data.notes(sheet.song.id), remote)
                        Note("Saved parts are on Home, and under A-B in Music.", Modifier.padding(top = 12.dp))
                    } else {
                        Note("Press Set A and Set B in the player first.")
                    }
                }

                is Sheet.SongSpeed -> {
                    Title("Speed", close)
                    SpeedSteps(Store.data.notes(sheet.song.id).speed) { remote.setSpeed(sheet.song, it) }
                    Choices(SPEEDS, Store.data.notes(sheet.song.id).speed, ::speedText) {
                        remote.setSpeed(sheet.song, it)
                        close()
                    }
                    Note("The pitch stays the same.")
                    Note("Kept for this song only.")
                }

                is Sheet.VideoSpeed -> {
                    Title("Speed", close)
                    val now = Store.data.videos.find { it.url == sheet.video.url }?.speed ?: 1f
                    SpeedSteps(now) { remote.setSpeed(sheet.video, it) }
                    Choices(SPEEDS, now, ::speedText) {
                        remote.setSpeed(sheet.video, it)
                        close()
                    }
                    Note("The pitch stays the same.")
                    Note("Kept for this video only.")
                }

                is Sheet.BookSpeed -> {
                    Title("Speed", close)
                    val now = Store.data.books.find { it.id == sheet.book.id }?.speed ?: 1f
                    SpeedSteps(now) { remote.setSpeed(sheet.book, it) }
                    Choices(SPEEDS, now, ::speedText) {
                        remote.setSpeed(sheet.book, it)
                        close()
                    }
                    Note("Kept for this book only.")
                }

                is Sheet.Chapters -> ChaptersSheet(sheet.book, remote, close)
                Sheet.Voices -> VoicesSheet(remote, close) { close(); onAddVoice() }
                Sheet.VideoQueue -> VideoQueueSheet(remote, onOpen, close)
                Sheet.Equalizer -> EqualizerSheet(remote, close)
                Sheet.SleepTimer -> SleepSheet(remote, close)
                Sheet.SongQueue -> QueueSheet(remote, close)
                is Sheet.SongMenu -> SongMenuSheet(sheet, remote, open, removeSong)
                is Sheet.AddToPlaylist -> PlaylistSheet(sheet.song, remote, close)
                is Sheet.GroupMenu -> GroupMenuSheet(sheet.group, remote, arrange, close)
                Sheet.HiddenFolders -> HiddenSheet(close)
                is Sheet.Layout -> LayoutSheet(sheet.view, arrange, close)
            }
        }
    }
}

/** Small steps, for a speed between the quick choices. */
@Composable
private fun SpeedSteps(speed: Float, onSpeed: (Float) -> Unit) =
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), Alignment.Center) {
        Stepper("speed", speedText(speed)) { onSpeed(speed + it * 0.05f) }
    }

private val SPEEDS = listOf(0.5f, 0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 2f)

@Composable
private fun Title(text: String, close: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        text, Modifier.weight(1f).semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineMedium
    )
    IconTap(R.drawable.ic_close, "Close", onClick = close)
}

@Composable
private fun <T> Choices(all: List<T>, now: T?, text: (T) -> String, onPick: (T) -> Unit) = FlowRow(
    Modifier.padding(bottom = 8.dp),
    Arrangement.spacedBy(6.dp),
    Arrangement.spacedBy(6.dp)
) {
    all.forEach { choice -> Chip(text(choice), choice == now, fill = Night.Tile) { onPick(choice) } }
}

@Composable
private fun Option(text: String, on: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text, Modifier.weight(1f),
            color = if (on) Night.Gold else Night.Ivory,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
        )
        if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), Night.Gold)
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
}

internal val PRESETS = mapOf(
    "Normal" to listOf(0, 0, 0, 0, 0),
    "Voice" to listOf(-4, -1, 2, 5, 1),
    "Worship" to listOf(3, 1, -1, 2, 3),
    "Bass" to listOf(6, 4, 0, 0, 0),
    "Night" to listOf(-3, 0, 1, 0, -4)
)
private val BANDS = listOf("Deep bass", "Bass", "Middle", "Voice", "Bright")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.EqualizerSheet(remote: Remote, close: () -> Unit) {
    val gains by Playback.equalizer.collectAsState()
    Title("Equalizer", close)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        val preset = PRESETS.entries.find { it.value == gains }?.key
        Choices(PRESETS.keys.toList(), preset, { it }) { remote.setEqualizer(PRESETS.getValue(it)) }
        BANDS.forEachIndexed { i, name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium)
                val text = if (gains[i] > 0) "+${gains[i]}" else "${gains[i]}".replace('-', '−')
                Slider(
                    value = gains[i].toFloat(),
                    onValueChange = { value ->
                        val step = value.roundToInt()
                        if (step != gains[i]) {
                            remote.setEqualizer(gains.toMutableList().apply { set(i, step) })
                        }
                    },
                    modifier = Modifier.weight(1f).semantics {
                        contentDescription = name
                        stateDescription = text
                    },
                    valueRange = -8f..8f,
                    thumb = { Box(Modifier.size(18.dp).background(Night.Gold, CircleShape)) },
                    track = {
                        Box(Modifier.fillMaxWidth().height(4.dp).background(Night.Divider, CircleShape))
                    }
                )
                Text(
                    text, Modifier.width(36.dp),
                    color = Night.Muted,
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Note("The volume drops slightly when you boost, so loud songs do not distort.")
    }
}

@Composable
private fun SleepSheet(remote: Remote, close: () -> Unit) {
    val sleep by Playback.sleep.collectAsState()
    Title("Sleep timer", close)
    fun choose(choice: Sleep, message: String) {
        Playback.sleep.value = choice
        close()
        remote.say(message)
    }
    Option("Off", sleep == Sleep.Off) { choose(Sleep.Off, "Sleep timer is off.") }
    val pages = remote.book?.takeIf { remote.sounding == Tab.Books }?.let { BookShelf.ready(it.id) }?.pages
    val end = when (pages) {
        null -> if (remote.sounding == Tab.Books) "End of chapter" else "End of song"
        true -> "End of page"
        false -> "End of chapter"
    }
    Option(end, sleep == Sleep.EndOfSong) {
        choose(Sleep.EndOfSong, "The sound will stop when this ends.")
    }
    listOf(15 to "15 minutes", 30 to "30 minutes", 60 to "1 hour").forEach { (minutes, text) ->
        Option(text, (sleep as? Sleep.At)?.minutes == minutes) {
            val end = SystemClock.elapsedRealtime() + minutes * 60_000L
            choose(Sleep.At(end, minutes), "The sound will stop in $minutes minutes.")
        }
    }
    Spacer(Modifier.heightIn(min = 8.dp))
    Note("With a time, the sound fades out slowly over the last 30 seconds.")
}

@Composable
private fun ChaptersSheet(book: Book, remote: Remote, close: () -> Unit) {
    val text = BookShelf.ready(book.id)
    Title(if (text?.pages == true) "Pages" else "Chapters", close)
    if (text == null || text.chapters.isEmpty()) {
        Note("This book has no list of chapters. Use the slider to move.")
        return
    }
    val now = text.chapters.indexOfLast { it.start <= remote.piece(book) }
    LazyColumn(state = rememberLazyListState(now.coerceAtLeast(0))) {
        itemsIndexed(text.chapters) { i, chapter ->
            Option(chapter.title, i == now) {
                remote.play(book, chapter.start)
                close()
            }
        }
    }
}

/** The natural voices and every English voice on the phone. A tap chooses it and lets it speak. */
@Composable
private fun ColumnScope.VoicesSheet(remote: Remote, close: () -> Unit, onAddVoice: () -> Unit) {
    val context = LocalContext.current
    var voices by remember { mutableStateOf(emptyList<Narrator>()) }
    var looking by remember { mutableStateOf(true) }
    val natural by NaturalVoices.state.collectAsState()
    val sample = remember { MediaPlayer() }
    DisposableEffect(sample) { onDispose { sample.release() } }
    LaunchedEffect(Unit) {
        channelFlow {
            runInterruptible(Dispatchers.IO) { Speaker.narrators { trySend(it) } }
        }.catch { Log.w("NightListen", "Could not list the voices", it) }.collect { voices = voices + it }
        looking = false
    }
    LaunchedEffect(Unit) {
        // A book that is being read changes to the chosen voice when that arrives.
        NaturalVoices.state.drop(1).filter { it == NaturalState.Ready }.collect {
            if (NaturalVoices.find(Store.data.voice) != null) remote.readAgain()
        }
    }
    fun choose(id: String, ready: Boolean = true, open: MediaPlayer.() -> Unit) {
        remote.setVoice(id)
        // A book that is being read goes on in the new voice, and that is the best sample.
        if (ready && remote.bookIsIn && remote.now.playing) return
        remote.player?.pause()
        runCatching {
            sample.reset()
            sample.open()
            sample.prepare()
            sample.start()
        }
    }
    val now = Store.data.voice
    Title("Voice", close)
    Note("Tap a voice to hear it. It then reads all your English books.", Modifier.padding(bottom = 8.dp))
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Part("Natural voices")
        NaturalDownload(natural, NaturalVoices.find(now))
        NaturalVoices.all.forEach { voice ->
            Option("${voice.name}, ${if (voice.woman) "woman" else "man"}, ${voice.about}", voice.id == now) {
                choose(voice.id, natural == NaturalState.Ready) {
                    context.resources.openRawResourceFd(voice.sample).use {
                        setDataSource(it.fileDescriptor, it.startOffset, it.length)
                    }
                }
            }
        }
        AboutNatural(natural, remote)
        Part("Voices of your phone")
        Option("The phone's own choice", now.isEmpty()) { remote.setVoice("") }
        listOf(true to "Woman", false to "Man").forEach { (woman, name) ->
            voices.filter { it.woman == woman }.forEachIndexed { i, voice ->
                Option("$name ${i + 1}, ${voice.accent}", voice.id == now) {
                    choose(voice.id) { setDataSource(voice.sample.path) }
                }
            }
        }
        when {
            looking -> Note("Listening to the voices on your phone…", Modifier.padding(vertical = 10.dp))
            voices.isEmpty() -> Note("No other English voice was found on this phone.", Modifier.padding(vertical = 10.dp))
        }
        Spacer(Modifier.height(8.dp))
        QuietButton("Get more voices", onClick = onAddVoice)
        Note(
            "Opens the voices of your phone. Download an English one there, then come back here.",
            Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun Part(text: String) = Text(
    text, Modifier.padding(top = 14.dp, bottom = 4.dp).semantics { heading() },
    color = Night.Gold,
    fontWeight = FontWeight.Bold,
    style = MaterialTheme.typography.bodyLarge
)

/** Gets the voices, once. */
@Composable
private fun NaturalDownload(state: NaturalState, chosen: NaturalVoice?) {
    val space = Modifier.padding(vertical = 6.dp)
    when (state) {
        is NaturalState.Away -> {
            Note(
                if (chosen == null) "They sound more like a person. Tap a name to hear it, then download all ten once. " +
                    "After that they work without internet."
                else "${chosen.name} will read when the download is done. Until then your phone's voice reads.",
                space
            )
            if (state.problem.isNotEmpty()) Note(state.problem, space, Night.Error)
            val left = (NaturalVoices.DOWNLOAD_MB * (1 - state.part)).roundToInt()
            QuietButton(
                if (state.part > 0) "Go on with the download ($left MB left)" else "Download all ten ($left MB)",
                onClick = NaturalVoices::fetch
            )
            Note("Made by a computer. By downloading you agree to the licence below the list.", space)
        }
        is NaturalState.Loading -> {
            // The phone may stop the download when its screen goes dark.
            val view = LocalView.current
            DisposableEffect(view) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            val percent = (state.part * 100).toInt()
            Note("Downloading, $percent% of ${NaturalVoices.DOWNLOAD_MB} MB. Keep NightListen open.", space, Night.Ivory)
            LinearProgressIndicator(
                { state.part }, Modifier.fillMaxWidth().padding(bottom = 10.dp),
                color = Night.Gold, trackColor = Night.Tile
            )
            QuietButton("Pause the download", onClick = NaturalVoices::pause)
        }
        NaturalState.Unpacking -> {
            Note("Unpacking the voices. This can take a minute or two.", space, Night.Ivory)
            LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(bottom = 10.dp), color = Night.Gold, trackColor = Night.Tile
            )
        }
        NaturalState.Ready -> {
            val slow by NaturalVoices.slow.collectAsState()
            if (slow) {
                Note(
                    "Your phone needs a long time for these voices, so the reading may pause. " +
                        "The voices of your phone below are quicker.",
                    space, Night.Ivory
                )
            }
        }
    }
}

@Composable
private fun AboutNatural(state: NaturalState, remote: Remote) {
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current
    Note(
        "These voices are made by a computer, not recorded people. They are Supertonic 3 by Supertone, under the " +
            "OpenRAIL-M licence. It does not allow using them to deceive, harass or harm people, or to break the law.",
        Modifier.padding(vertical = 8.dp), lines = 8
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietButton("Read the licence") {
            runCatching { links.openUri(NaturalVoices.LICENCE) }
                .onFailure { remote.say("No browser was found to open the licence.") }
        }
        if (state == NaturalState.Ready) {
            QuietButton("Remove them (${NaturalVoices.FOLDER_MB} MB)") {
                if (NaturalVoices.find(Store.data.voice) != null) remote.setVoice("")
                scope.launch(Dispatchers.IO) { NaturalVoices.remove() }
            }
        }
    }
}

@Composable
private fun VideoQueueSheet(remote: Remote, onOpen: (String) -> Unit, close: () -> Unit) {
    val queue = Store.data.videoQueue
    val here = queue.indexOf(remote.clip?.url)
    Title(queue.name.ifEmpty { "Queue" }, close)
    if (queue.videos.isEmpty()) {
        Note("Open a playlist, or press + beside a video in your search.")
        return
    }
    Note("${here + 1} of ${queue.videos.size}", Modifier.padding(bottom = 6.dp))
    LazyColumn(state = rememberLazyListState(here.coerceAtLeast(0))) {
        itemsIndexed(queue.videos, key = { _, video -> video.url }) { i, video ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                HitRow(video, i == here, Modifier.weight(1f), 96.dp) {
                    if (i == here) return@HitRow
                    remote.step(i - here, onOpen)
                    close()
                }
                if (i != here) {
                    IconTap(R.drawable.ic_close, "Remove ${video.title}", size = 18.dp) { remote.unqueue(video) }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    }
}

@Composable
private fun QueueSheet(remote: Remote, close: () -> Unit) {
    val queue = Store.data.queue
    Title("Queue", close)
    Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(6.dp)) {
        Chip("Shuffle", queue.shuffle, fill = Night.Tile) { remote.setShuffle(!queue.shuffle) }
        Chip("Repeat this song", queue.repeatSong, fill = Night.Tile) { remote.setRepeatSong(!queue.repeatSong) }
    }
    if (queue.ids.isEmpty()) {
        Note("Tap a song to start a queue.")
        return
    }
    val list = rememberLazyListState(queue.index.coerceAtMost(queue.ids.lastIndex))
    LazyColumn(state = list) {
        itemsIndexed(queue.ids) { i, id ->
            val song = Library.song(id)
            val here = i == queue.index
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) {
                    remote.jumpTo(i)
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (song != null) Cover(song, 44.dp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(
                        song?.title ?: "Song no longer on this phone",
                        color = if (here) Night.Gold else Night.Ivory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Note(if (here) "This song" else song?.artist.orEmpty(), lines = 1)
                }
                val title = song?.title.orEmpty()
                if (i > 0) {
                    IconTap(R.drawable.ic_up, "Move $title up") { remote.moveInQueue(i, i - 1) }
                }
                if (i < queue.ids.lastIndex) {
                    IconTap(R.drawable.ic_down, "Move $title down") { remote.moveInQueue(i, i + 1) }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    }
}

@Composable
private fun SongMenuSheet(
    sheet: Sheet.SongMenu,
    remote: Remote,
    open: (Sheet?) -> Unit,
    removeSong: (Song) -> Unit
) {
    val song = sheet.song
    val close = { open(null) }
    Title(song.title, close)
    Option("Play next") { remote.addToQueue(song, next = true); close() }
    Option("Add to the queue") { remote.addToQueue(song, next = false); close() }
    val loved = Store.data.notes(song.id).favourite
    Option(if (loved) "Remove from favourites" else "Add to favourites") { toggleFavourite(song.id); close() }
    Option("Add to a playlist") { open(Sheet.AddToPlaylist(song)) }
    if (sheet.playlist != null) {
        Option("Remove from ${sheet.playlist}") {
            Store.edit {
                val left = it.playlists.getValue(sheet.playlist) - song.id
                it.copy(playlists = it.playlists + (sheet.playlist to left))
            }
            close()
        }
    }
    if (song.added) Option("Delete from NightListen") { removeSong(song); close() }
}

@Composable
private fun GroupMenuSheet(group: Group, remote: Remote, arrange: Arrange, close: () -> Unit) {
    Title(group.name.orEmpty(), close)
    fun play(songs: List<Song>) {
        remote.playAll(songs)
        remote.open = true
        close()
    }
    if (group.songs.isNotEmpty()) {
        Option("Play all") { play(group.songs) }
        Option("Shuffle") { play(group.songs.shuffled()) }
    }
    Option("Move ${group.view.label.lowercase()}") {
        arrange.start(Hand.Groups(group.view), near = group.key)
        close()
    }
    if (group.view == View.Folders) {
        Option("Hide this folder") {
            Store.edit { it.copy(hidden = it.hidden - group.key + group.key) }
            remote.say("Hidden: ${group.name}. The files stay on your phone.") {
                Store.edit { it.copy(hidden = it.hidden - group.key) }
            }
            close()
        }
    }
}

@Composable
private fun ColumnScope.LayoutSheet(view: View, arrange: Arrange, close: () -> Unit) {
    val saved = Store.data
    Title("${view.label} layout", close)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(top = 4.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp)) {
            Look.entries.forEach { look ->
                val on = look == saved.look(view)
                Picked(on, Modifier.weight(1f).heightIn(min = 100.dp), {
                    Store.edit { it.copy(looks = it.looks + (view to look)) }
                }) {
                    Icon(painterResource(look.icon), null, Modifier.size(44.dp), if (on) Night.Gold else Night.Icon)
                    Spacer(Modifier.height(9.dp))
                    PickedText(look.label, on)
                }
            }
        }
        if (view.movable) {
            Text(
                "Order", Modifier.padding(bottom = 9.dp),
                color = Night.Muted,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                listOf("A to Z" to false, "My order" to true).forEach { (text, own) ->
                    val on = own == view in saved.byHand
                    Picked(on, Modifier.weight(1f).heightIn(min = 48.dp), {
                        Store.edit { it.copy(byHand = if (own) it.byHand + view else it.byHand - view) }
                    }) { PickedText(text, on) }
                }
            }
            IconOption("Move ${view.label.lowercase()} by hand", R.drawable.ic_move) {
                arrange.start(Hand.Groups(view))
                close()
            }
        }
        IconOption("Change the row of buttons", R.drawable.ic_edit) {
            arrange.start(Hand.Buttons)
            close()
        }
    }
}

/** One of a few choices next to each other. */
@Composable
private fun Picked(on: Boolean, modifier: Modifier, onPick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(Night.Card)
            .border(2.dp, if (on) Night.Gold else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onPick)
            .semantics { selected = on }
            .padding(4.dp, 10.dp),
        Arrangement.Center,
        Alignment.CenterHorizontally,
        content
    )
}

@Composable
private fun PickedText(text: String, on: Boolean) = Text(
    text,
    color = if (on) Night.Gold else Night.Ivory,
    fontWeight = FontWeight.SemiBold,
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
)

@Composable
private fun IconOption(text: String, icon: Int, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(role = Role.Button, onClick = onClick),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically
) {
    Icon(painterResource(icon), null, Modifier.size(22.dp), Night.Gold)
    Text(text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp))
}

@Composable
private fun ColumnScope.HiddenSheet(close: () -> Unit) {
    val hidden = Store.data.hidden
    LaunchedEffect(hidden.isEmpty()) { if (hidden.isEmpty()) close() }
    Title("Hidden folders", close)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        hidden.forEach { place ->
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Name(folderName(place))
                    Note(folderAbout(place), lines = 2)
                }
                QuietButton("Show again") { Store.edit { it.copy(hidden = it.hidden - place) } }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }
    }
}

@Composable
private fun ColumnScope.PlaylistSheet(song: Song, remote: Remote, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    fun add(to: String) {
        Store.edit {
            val songs = it.playlists[to].orEmpty()
            it.copy(playlists = it.playlists + (to to (songs - song.id + song.id)))
        }
        close()
        remote.say("Added to $to.")
    }
    Title("Add to a playlist", close)
    Row(
        Modifier.padding(bottom = 10.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically
    ) {
        val make = { if (name.isNotBlank()) add(name.trim()) }
        Field(name, { name = it.take(40) }, "New playlist name", Modifier.weight(1f), onDone = make)
        QuietButton("Create", onClick = make)
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Store.data.playlistNames.forEach { list ->
            val inside = song.id in Store.data.playlists.getValue(list)
            Option(if (inside) "$list (already there)" else list, inside) { add(list) }
        }
    }
}
