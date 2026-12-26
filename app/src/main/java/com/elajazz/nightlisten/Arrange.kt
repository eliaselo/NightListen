package com.elajazz.nightlisten

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Putting things in order with a finger, in the Music tab. Nothing is saved before [done].
 *
 * One place, [arranges], follows the finger for the whole page. So a picture that is held in the
 * normal list can be pulled away at once, although another page takes over in that moment.
 */
class Arrange {
    /** What is being put in order now, if anything. */
    var hand by mutableStateOf<Hand?>(null)
        private set
    var keys by mutableStateOf(emptyList<String>())
        private set

    /** The buttons that are switched off, while the [Hand.Buttons] are changed. */
    var off by mutableStateOf(emptySet<View>())
        private set

    /** The one under the finger. */
    var held by mutableStateOf<String?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** The one to show first, and how far down on the page it was. */
    internal var near: String? = null
        private set
    internal var top: Float? = null
        private set

    internal var grid = LazyGridState()
    internal var across = 1
    internal var page: LayoutCoordinates? = null
    internal var gridPlace: LayoutCoordinates? = null

    private var first = emptyList<String>()

    /** After a long hold nothing moves until the finger does. */
    private var resting: Offset? = null

    private class Hold(var start: (Float) -> Unit, var place: LayoutCoordinates? = null)

    private val holds = mutableSetOf<Hold>()

    /** With [top], the finger is on [near] already. */
    fun start(hand: Hand, near: String? = null, top: Float? = null) {
        val saved = Store.data
        keys = when (hand) {
            Hand.Buttons -> saved.buttons.map { it.name }
            is Hand.Groups -> groupsOf(hand.view).map { it.key }
            is Hand.Songs -> hand.group.songs.map { it.id }.distinct()
        }
        first = keys
        off = saved.off
        this.near = near
        this.top = top
        held = near.takeIf { top != null }
        this.hand = hand
    }

    fun cancel() {
        held = null
        hand = null
    }

    fun done(remote: Remote) {
        val hand = hand ?: return
        val before = Store.data
        val first = first
        if (keys != first || off != before.off) {
            Store.edit {
                val new = if (keys == first) it else it.arranged(hand, keys)
                if (hand == Hand.Buttons) new.copy(off = off) else new
            }
            remote.say("Saved") { Store.edit { before.orderBack(it, hand, first) } }
        }
        cancel()
    }

    fun flip(view: View, on: Boolean) {
        off = if (on) off - view else off + view
    }

    fun normalButtons() {
        keys = View.entries.map { it.name }
        off = emptySet()
    }

    fun move(key: String, to: Int) {
        val from = keys.indexOf(key)
        if (from < 0 || to !in keys.indices || from == to) return
        // Without this, the page would follow the first picture to its new place.
        grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        keys = keys.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** The one at [at], in the page. */
    private fun under(at: Offset): String? {
        val page = page?.takeIf { it.isAttached } ?: return null
        val place = gridPlace?.takeIf { it.isAttached } ?: return null
        val (x, y) = at - page.localPositionOf(place, Offset.Zero)
        if (x < 0 || x > place.size.width || y < 0 || y > place.size.height) return null
        val column = (x * across / place.size.width).toInt().coerceAtMost(across - 1)
        return grid.layoutInfo.visibleItemsInfo.find {
            it.key in keys && it.column == column && y >= it.offset.y && y <= it.offset.y + it.size.height
        }?.key as? String
    }

    /** In a list, only the two lines can be pulled. The rest of the page scrolls it. */
    private fun grab(at: Offset, handle: Float): Boolean {
        val width = page?.size?.width ?: return false
        if (hand == Hand.Buttons && at.x > handle) return false
        if (hand != Hand.Buttons && across == 1 && at.x < width - handle) return false
        val key = under(at) ?: return false
        finger = at
        resting = null
        held = key
        return true
    }

    /** Follows the finger: scrolls near the ends of the page, and moves what is held. */
    internal suspend fun follow(edge: Float, speed: Float) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val step = speed * ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
            val key = held ?: return
            if (resting != null) continue
            val page = page?.takeIf { it.isAttached } ?: continue
            val place = gridPlace?.takeIf { it.isAttached } ?: continue
            val y = finger.y - page.localPositionOf(place, Offset.Zero).y
            if (y < edge) grid.scrollBy(-step) else if (y > place.size.height - edge) grid.scrollBy(step)
            val to = under(finger)
            if (to != null && to != key) move(key, keys.indexOf(to))
        }
    }

    internal suspend fun PointerInputScope.touches(buzz: () -> Unit) = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        if (hand == null) {
            val hold = holds.find { hold ->
                val place = hold.place?.takeIf { it.isAttached }
                place != null && page?.localBoundingBoxOf(place)?.contains(down.position) == true
            } ?: return@awaitEachGesture
            val left = withTimeoutOrNull(HOLD_MS) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (!change.pressed) break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
            }
            val place = hold.place?.takeIf { it.isAttached }
            if (left != null || place == null) return@awaitEachGesture
            buzz()
            finger = down.position
            resting = down.position
            hold.start(page?.localPositionOf(place, Offset.Zero)?.y ?: 0f)
        } else {
            if (!grab(down.position, HANDLE.toPx())) return@awaitEachGesture
            down.consume()
        }
        try {
            do {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                changes.find { it.id == down.id }?.let { finger = it.position }
                resting?.let { if ((finger - it).getDistance() > REST.toPx()) resting = null }
                changes.forEach { it.consume() }
            } while (changes.any { it.pressed })
        } finally {
            held = null
        }
    }

    @Composable
    internal fun held(modifier: Modifier, start: (Float) -> Unit): Modifier {
        val hold = remember { Hold(start) }
        SideEffect { hold.start = start }
        DisposableEffect(hold) {
            holds += hold
            onDispose { holds -= hold }
        }
        return modifier.onGloballyPositioned { hold.place = it }
    }

    private companion object {
        const val HOLD_MS = 480L
        val REST = 12.dp
        val HANDLE = 72.dp
    }
}

private fun groupsOf(view: View): List<Group> {
    val saved = Store.data
    val songs = if (view == View.Playlists) Library.songs else visible(Library.songs, saved.hidden)
    return groups(songs, view, "", saved)
}

/** The page on which things can be held and moved. */
@Composable
fun Modifier.arranges(arrange: Arrange): Modifier {
    val haptic = LocalHapticFeedback.current
    return onGloballyPositioned { arrange.page = it }.pointerInput(arrange) {
        with(arrange) { touches { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
    }
}

/** A long hold calls [start] with the place of this from the top of the page. */
@Composable
fun Modifier.holdable(arrange: Arrange, start: (Float) -> Unit) = arrange.held(this, start)

private val HEADER = 68.dp

/** The page while [arrange] is at work: the same pictures, but they move instead of opening. */
@Composable
fun ArrangePage(arrange: Arrange, remote: Remote) {
    val hand = arrange.hand ?: return
    BackHandler { arrange.cancel() }
    // Taking the last change back would be confusing in the middle of the next one.
    LaunchedEffect(hand) { remote.toast = null }
    val density = LocalDensity.current
    val look = if (hand is Hand.Groups) Store.data.look(hand.view) else Look.Thumbnails
    val grid = remember(hand) {
        val index = arrange.keys.indexOf(arrange.near)
        val top = arrange.top
        with(density) {
            when {
                // The picture stays where it is under the finger.
                index >= 0 && top != null -> LazyGridState(index + 1, (HEADER.toPx() - top).toInt())
                index >= look.across -> LazyGridState(index + 1, -80.dp.roundToPx())
                else -> LazyGridState()
            }
        }.also {
            arrange.grid = it
            arrange.across = look.across
        }
    }
    val holding = arrange.held != null
    LaunchedEffect(holding, grid) {
        if (holding) with(density) { arrange.follow(60.dp.toPx(), 460.dp.toPx()) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.edges().fillMaxWidth().height(HEADER),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically
        ) {
            Pill("Cancel", onClick = arrange::cancel)
            Text(
                when (hand) {
                    Hand.Buttons -> "Buttons"
                    is Hand.Groups -> "Move ${hand.view.label.lowercase()}"
                    is Hand.Songs -> "Move songs"
                },
                Modifier.weight(1f).semantics { heading() },
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = MaterialTheme.typography.titleMedium
            )
            Pill("Done", gold = true) { arrange.done(remote) }
        }
        LazyVerticalGrid(
            GridCells.Fixed(look.across),
            Modifier.fillMaxSize().onGloballyPositioned { arrange.gridPlace = it },
            grid,
            PaddingValues(start = EDGE, end = EDGE, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(if (look == Look.Thumbnails) 0.dp else 20.dp),
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (hand == Hand.Buttons) Preview(arrange)
                else Tip(
                    if (look == Look.Thumbnails) "Hold the two lines on the right and pull up or down."
                    else "Put your finger on a picture and pull it to its new place."
                )
            }
            items(arrange.keys, key = { it }) { key ->
                val index = arrange.keys.indexOf(key)
                val name = remember(Library.songs, hand, key) { nameOf(hand, key) }
                val steps = Modifier.animateItem().semantics(mergeDescendants = true) {
                    stateDescription = "Place ${index + 1} of ${arrange.keys.size}"
                    customActions = listOf(
                        CustomAccessibilityAction("Move forward") { arrange.move(key, index - 1); index > 0 },
                        CustomAccessibilityAction("Move back") {
                            arrange.move(key, index + 1)
                            index < arrange.keys.lastIndex
                        }
                    )
                }
                val held = key == arrange.held
                when {
                    hand == Hand.Buttons -> ButtonRow(View.valueOf(key), held, arrange, remote, steps)
                    look == Look.Thumbnails -> Row(
                        steps.dimmed(held), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Thing(hand, key, look, Modifier.weight(1f))
                        Icon(
                            painterResource(R.drawable.ic_grip), "Move $name",
                            Modifier.size(48.dp).padding(12.dp), Night.Icon
                        )
                    }
                    else -> Box(steps.dimmed(held)) {
                        Thing(hand, key, look, Modifier)
                        Icon(
                            painterResource(R.drawable.ic_grip), "Move $name",
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(36.dp)
                                .background(Night.Canvas.copy(alpha = 0.8f), CircleShape)
                                .padding(8.dp),
                            Night.Ivory
                        )
                    }
                }
            }
            if (hand == Hand.Buttons) item {
                QuietButton("Back to the normal buttons", modifier = Modifier.padding(top = 20.dp)) {
                    arrange.normalButtons()
                }
            }
        }
    }
}

/** The empty place that the held one leaves behind. */
private fun Modifier.dimmed(held: Boolean) =
    if (!held) this else border(2.dp, Night.Gold, PictureShape).alpha(0.32f)

@Composable
private fun Tip(text: String, top: Dp = 2.dp) = Text(
    text, Modifier.padding(top = top, bottom = 6.dp),
    color = Night.Muted,
    style = MaterialTheme.typography.bodyMedium
)

private fun groupOf(hand: Hand.Groups, key: String) = groupsOf(hand.view).find { it.key == key }

private fun nameOf(hand: Hand, key: String) = when (hand) {
    Hand.Buttons -> View.valueOf(key).label
    is Hand.Groups -> groupOf(hand, key)?.name.orEmpty()
    is Hand.Songs -> Library.song(key)?.title.orEmpty()
}

/** One of the things to move, as it looks in its list. */
@Composable
private fun Thing(hand: Hand, key: String, look: Look, modifier: Modifier) {
    val songs = Library.songs
    if (hand is Hand.Groups) {
        val group = remember(songs, hand, key) { groupOf(hand, key) } ?: return
        if (look == Look.Thumbnails) GroupFace(group, modifier)
        else TileFace(look, group.name.orEmpty(), group.line, false, modifier) { GroupCover(group, it) }
    } else {
        val song = Library.song(key) ?: return
        Row(modifier.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            SongCover(song, 58.dp)
            Column {
                Name(song.title)
                Note(song.artist, lines = 1)
            }
        }
    }
}

/** The picture that follows the finger. */
@Composable
fun Floating(arrange: Arrange) {
    val hand = arrange.hand
    val key = arrange.held
    if (hand == null || key == null || hand == Hand.Buttons) return
    val list = arrange.across == 1
    Column(
        Modifier.width(FLOATING).graphicsLayer {
            val page = arrange.page?.size?.width ?: 0
            val left = arrange.finger.x - (if (list) 150.dp else 56.dp).toPx()
            translationX = left.coerceIn(8.dp.toPx(), maxOf(8.dp.toPx(), page - size.width - 8.dp.toPx()))
            translationY = arrange.finger.y - 72.dp.toPx()
        }.clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val songs = Library.songs
        Box(Modifier.size(FLOATING).background(Night.Card, PictureShape).border(2.dp, Night.Gold, PictureShape).padding(2.dp), Alignment.Center) {
            when (hand) {
                is Hand.Groups -> remember(songs, hand, key) { groupOf(hand, key) }?.let { GroupCover(it, FLOATING - 4.dp) }
                else -> Library.song(key)?.let { SongCover(it, FLOATING - 4.dp) }
            }
        }
        Name(
            remember(songs, hand, key) { nameOf(hand, key) },
            Modifier
                .padding(top = 8.dp)
                .background(Night.Canvas.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                .padding(8.dp, 3.dp)
        )
    }
}

private val FLOATING: Dp = 112.dp

/** The row of buttons as it will be. */
@Composable
private fun Preview(arrange: Arrange) = Column {
    val shown = arrange.keys.map(View::valueOf).filter { it !in arrange.off }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).clearAndSetSemantics { },
        Arrangement.spacedBy(8.dp)
    ) {
        shown.forEachIndexed { i, view -> Chip(view.label, i == 0) { } }
    }
    Tip("Pull the two lines to change the order. Switch off the ones you don't use. Your songs stay.", 14.dp)
}

@Composable
private fun ButtonRow(view: View, held: Boolean, arrange: Arrange, remote: Remote, modifier: Modifier) = Row(
    modifier
        .fillMaxWidth()
        .then(
            if (!held) Modifier
            else Modifier.clip(PictureShape).background(Night.Glass).border(2.dp, Night.Gold, PictureShape)
        )
        .heightIn(min = 58.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    val on = view !in arrange.off
    val shown = arrange.keys.filter { View.valueOf(it) !in arrange.off }
    Icon(painterResource(R.drawable.ic_grip), "Move ${view.label}", Modifier.size(48.dp).padding(12.dp), Night.Icon)
    Text(
        view.label, Modifier.weight(1f).padding(start = 4.dp),
        color = if (on) Night.Ivory else Night.Muted,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
    )
    if (shown.firstOrNull() == view.name) Note("Opens first", Modifier.padding(end = 12.dp), Night.Gold, 1)
    Switch(
        on,
        {
            if (on && shown.size == 1) remote.say("One button has to stay.") else arrange.flip(view, !on)
        },
        Modifier.padding(end = 6.dp).semantics { contentDescription = "Show ${view.label}" },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Night.OnGold, checkedTrackColor = Night.Gold,
            uncheckedThumbColor = Night.Ivory, uncheckedTrackColor = Night.Divider,
            uncheckedBorderColor = Color.Transparent
        )
    )
}
