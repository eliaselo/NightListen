package com.elajazz.nightlisten

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/* The pieces that Music and Video are made of. */

private val CardShape = RoundedCornerShape(22.dp)
val PictureShape = RoundedCornerShape(20.dp)

@Composable
fun FrontCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .background(Night.Card, CardShape)
        .border(1.dp, Night.CardEdge, CardShape)
        .padding(14.dp),
    content = content
)

/** Small grey text. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Night.Muted, lines: Int = 4) = Text(
    text, modifier,
    color = color,
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.labelSmall
)

@Composable
fun Time(modifier: Modifier = Modifier, milliseconds: () -> Long) = Text(
    clock(milliseconds()), modifier,
    color = Night.Muted,
    fontFamily = FontFamily.Monospace,
    style = MaterialTheme.typography.labelSmall
)

@Composable
fun IconTap(
    icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = Night.Icon,
    size: Dp = 22.dp,
    onClick: () -> Unit
) = Box(
    modifier
        .size(48.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    Alignment.Center
) {
    Icon(painterResource(icon), null, Modifier.size(size), tint)
}

@Composable
fun Heart(on: Boolean, title: String, onClick: () -> Unit) = IconTap(
    if (on) R.drawable.ic_heart_full else R.drawable.ic_heart,
    "Favourite $title",
    Modifier.semantics { selected = on },
    if (on) Night.Gold else Night.Icon,
    onClick = onClick
)

@Composable
fun PlayButton(playing: Boolean, size: Dp = 58.dp, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier
        .size(size)
        .clip(CircleShape)
        .background(Night.Gold)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (playing) "Pause" else "Play" },
    Alignment.Center
) {
    Icon(
        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
        null, Modifier.size(size * 0.42f), Night.OnGold
    )
}

@Composable
fun Skip(forward: Boolean, onClick: () -> Unit) = Column(
    Modifier
        .size(52.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (forward) "Forward 10 seconds" else "Back 10 seconds" },
    Arrangement.Center,
    Alignment.CenterHorizontally
) {
    Icon(
        painterResource(if (forward) R.drawable.ic_forward else R.drawable.ic_back),
        null, Modifier.size(22.dp), Night.Icon
    )
    Text("10 s", color = Night.Icon, style = MaterialTheme.typography.labelSmall)
}

/** A quiet gold button. */
@Composable
fun QuietButton(text: String, icon: Int? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Night.Lit)
            .border(1.dp, Night.LitEdge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(16.dp), Night.Gold)
        Text(text, color = Night.Gold, maxLines = 1, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (on) Night.Gold else Night.Chip)
            .border(1.dp, if (on) Night.Gold else Night.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 14.dp),
        Alignment.Center
    ) {
        Text(
            text,
            color = if (on) Night.OnGold else Night.Icon,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** A bordered box button: Set A, Equalizer and so on. */
@Composable
fun BoxButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    color: Color = Night.Icon,
    edge: Color = Night.Line,
    fill: Color = Night.Input,
    label: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label })
            .padding(horizontal = 8.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp), color)
        Text(
            text,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** One line of tools, with its name on the left. */
@Composable
fun ToolRow(name: String, icon: Int, content: @Composable () -> Unit) {
    HorizontalDivider(color = Night.Line)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 59.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), Night.Gold)
        Text(
            name, Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            style = MaterialTheme.typography.bodyMedium
        )
        content()
    }
}

/** − value +. The value itself can open quick choices. */
@Composable
fun Stepper(name: String, value: String, onQuick: (() -> Unit)? = null, onStep: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.clip(shape).background(Night.Input).border(1.dp, Night.Line, shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTap(R.drawable.ic_minus, "Lower $name", tint = Night.Gold, size = 18.dp) { onStep(-1) }
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 86.dp)
                .then(if (onQuick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onQuick))
                .semantics {
                    contentDescription = if (onQuick == null) name else "Choose $name"
                    stateDescription = value
                },
            Alignment.Center
        ) {
            Text(value, maxLines = 1, style = MaterialTheme.typography.labelLarge)
        }
        IconTap(R.drawable.ic_plus, "Raise $name", tint = Night.Gold, size = 18.dp) { onStep(1) }
    }
}

/** A text box that fits the look. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions =
        androidx.compose.foundation.text.KeyboardOptions.Default,
    onDone: () -> Unit = {}
) = OutlinedTextField(
    value, onChange,
    modifier.semantics { contentDescription = hint },
    placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = leading,
    trailingIcon = trailing,
    singleLine = true,
    shape = RoundedCornerShape(10.dp),
    keyboardOptions = keyboardOptions,
    keyboardActions = androidx.compose.foundation.text.KeyboardActions { onDone() },
    colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Night.Input,
        unfocusedContainerColor = Night.Input
    )
)

/**
 * The thin slider. While a finger is on it the time floats above, and the player jumps only when
 * the finger lifts. [preview] shows a place chosen by sliding over the picture instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(
    label: String,
    position: () -> Long,
    range: LongRange,
    loop: Loop? = null,
    preview: Long? = null,
    text: (Long) -> String = ::clock,
    /** The place under the finger, so that the rest of the screen can follow. */
    onDrag: (Long?) -> Unit = {},
    onSeek: (Long) -> Unit
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val start = range.first.toFloat()
    val end = range.last.toFloat().coerceAtLeast(start + 1)
    val shown = (dragged ?: (preview ?: position()).toFloat()).coerceIn(start, end)
    fun part(at: Long) = ((at - start) / (end - start)).coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Slider(
            value = shown,
            onValueChange = {
                dragged = it
                onDrag(it.toLong())
            },
            onValueChangeFinished = {
                dragged?.let { onSeek(it.toLong()) }
                dragged = null
                onDrag(null)
            },
            modifier = Modifier.height(48.dp).semantics {
                contentDescription = label
                stateDescription = text(shown.toLong())
            },
            valueRange = start..end,
            thumb = {
                Box(Modifier.size(18.dp), Alignment.Center) {
                    val size = if (dragged != null) 24.dp else 18.dp
                    Box(
                        Modifier.offset().size(size).background(Night.Gold, CircleShape)
                    )
                }
            },
            track = {
                BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp), Alignment.CenterStart) {
                    val width = maxWidth
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Night.Divider, CircleShape))
                    if (loop?.b != null) {
                        Box(
                            Modifier
                                .offset(x = width * part(loop.a))
                                .width(width * (part(loop.b) - part(loop.a)))
                                .height(14.dp)
                                .background(Night.Blue.copy(alpha = 0.33f), RoundedCornerShape(4.dp))
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(part(shown.toLong()))
                            .height(4.dp)
                            .background(Night.Gold, CircleShape)
                    )
                    for (mark in listOfNotNull(loop?.a, loop?.b)) {
                        Box(
                            Modifier
                                .offset(x = width * part(mark) - 1.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(Night.Blue)
                        )
                    }
                }
            }
        )
        if (dragged != null) {
            val middle = 9.dp + (maxWidth - 18.dp) * part(shown.toLong())
            Text(
                text(shown.toLong()),
                Modifier
                    .width(76.dp)
                    .offset(
                        x = (middle - 38.dp).coerceIn(0.dp, (maxWidth - 76.dp).coerceAtLeast(0.dp)),
                        y = (-24).dp
                    )
                    .background(Night.Ivory, RoundedCornerShape(9.dp))
                    .padding(vertical = 5.dp),
                color = Night.Ink,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

private enum class Side { Left, Right, Whole }
private data class Flash(val side: Side, val text: String, val at: Long)

/** What moves in a [SwipeZone]. The times are in milliseconds. */
class Moving(
    val place: () -> Long,
    val length: Long,
    /** From the place where the finger came down to the place where it was lifted. */
    val slide: (Long, Long) -> Unit,
    val skip: (Boolean) -> Unit,
    /** A book has no exact clock. */
    val clock: Boolean = true
)

@Composable
fun SwipeZone(
    shown: Shown,
    remote: Remote,
    modifier: Modifier = Modifier,
    shape: Shape = PictureShape,
    onPreview: (Long?) -> Unit,
    content: @Composable BoxScope.() -> Unit
) = SwipeZone(
    Moving(
        { remote.livePosition(shown) },
        shown.duration,
        { _, to -> remote.seek(shown, to) },
        { forward -> remote.skip(shown, if (forward) Playback.SKIP_MS else -Playback.SKIP_MS) }
    ),
    modifier, shape, onPreview, content
)

/**
 * Moving like on YouTube: double-tap a side to skip 10 seconds, keep tapping to skip more, or
 * slide sideways. [onPreview] gets the place while the finger is still sliding.
 */
@Composable
fun SwipeZone(
    moving: Moving,
    modifier: Modifier = Modifier,
    shape: Shape = PictureShape,
    onPreview: (Long?) -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var flash by remember { mutableStateOf<Flash?>(null) }
    var total by remember { mutableLongStateOf(0) }
    val current by rememberUpdatedState(moving)
    val preview by rememberUpdatedState(onPreview)
    LaunchedEffect(flash) {
        if (flash != null) {
            delay(800)
            flash = null
            total = 0
        }
    }
    Box(
        modifier.clip(shape).pointerInput(Unit) {
            var lastTap = 0L
            var lastSide = Side.Whole
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = current.place()
                var moved = androidx.compose.ui.geometry.Offset.Zero
                var target: Long? = null
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null || (change.isConsumed && target == null)) {
                        preview(null)
                        return@awaitEachGesture // The page is scrolling
                    }
                    moved += change.positionChange()
                    val sideways = abs(moved.x) > viewConfiguration.touchSlop &&
                        abs(moved.x) > abs(moved.y)
                    if (current.length > 0 && (target != null || sideways)) {
                        change.consume()
                        val slid = (moved.x / density * 400).toLong() // 0.4 seconds for each dp
                        val to = (start + slid).coerceIn(0, current.length)
                        target = to
                        preview(to)
                        val seconds = (to - start) / 1000
                        val by = "${if (seconds < 0) "−" else "+"}${abs(seconds)} s"
                        flash = Flash(
                            Side.Whole,
                            if (current.clock) "${clock(to)}  ($by)" else by,
                            change.uptimeMillis
                        )
                    }
                    if (!change.pressed) break
                }
                if (target != null) {
                    current.slide(start, target)
                    preview(null)
                    return@awaitEachGesture
                }
                if (moved.getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                val now = android.os.SystemClock.uptimeMillis()
                val side = if (down.position.x < size.width / 2) Side.Left else Side.Right
                val quick = now - lastTap < if (total > 0) 800 else 350
                if (side == lastSide && quick) {
                    total += 10
                    current.skip(side == Side.Right)
                    flash = Flash(
                        side, if (side == Side.Left) "« $total s" else "$total s »", now
                    )
                } else {
                    total = 0
                }
                lastTap = now
                lastSide = side
            }
        },
        Alignment.CenterStart
    ) {
        content()
        flash?.let {
            Row(Modifier.matchParentSize()) {
                if (it.side == Side.Right) Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Night.Canvas.copy(alpha = 0.85f)),
                    Alignment.Center
                ) {
                    Text(it.text, color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                if (it.side == Side.Left) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private val web = LruCache<String, ImageBitmap>(60)

/** The small picture of a video, with its length in the corner. */
@Composable
fun Thumbnail(url: String, duration: Long?, width: Dp) {
    val picture by produceState(web[url], url) {
        value = web[url] ?: withContext(Dispatchers.IO) { Thumbnails.load(url) }?.asImageBitmap()
        value?.let { web.put(url, it) }
    }
    Box(
        Modifier.width(width).aspectRatio(16 / 9f).clip(RoundedCornerShape(10.dp)).background(Night.Tile),
        Alignment.BottomEnd
    ) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (duration != null) {
            Text(
                if (duration > 0) clock(duration) else "Live",
                Modifier
                    .padding(5.dp)
                    .background(Night.Canvas.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** A picture and the colours that go with it. */
class Art(val picture: ImageBitmap, val tint: Tint)

private val arts = object : LruCache<String, Art>(24_000_000) {
    override fun sizeOf(key: String, value: Art) = value.picture.run { width * height * 4 }
}

/** The picture found by [load], or a night landscape. Null for the moment it takes. */
@Composable
private fun art(id: String, width: Dp, tall: Boolean, load: (Int) -> Bitmap?): Art? {
    val pixels = with(LocalDensity.current) { width.roundToPx() }
    val key = "$pixels $id"
    val art by produceState(arts[key], key) {
        value = arts[key] ?: withContext(Dispatchers.IO) {
            val found = load(pixels)
            if (found != null) Art(found.asImageBitmap(), Scene.tint(found) ?: Scene.tint(id))
            else Art(Scene.draw(id, pixels, tall).asImageBitmap(), Scene.tint(id))
        }.also { arts.put(key, it) }
    }
    return art
}

@Composable
fun songArt(song: Song, width: Dp): Art? {
    val context = LocalContext.current.applicationContext
    return art(song.id, width, false) { Library.cover(context, song, it) }
}

@Composable
fun bookArt(book: Book, width: Dp) = art(book.id, width, true) {
    BitmapFactory.decodeFile(BookShelf.cover(book.id).path)
}

/** The front of a book. */
@Composable
fun BookCover(book: Book, width: Dp) = Box(
    Modifier.width(width).aspectRatio(0.7f).clip(RoundedCornerShape(6.dp)).background(Night.Tile)
) {
    bookArt(book, width)?.let { Image(it.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

/** The picture of a song, round like a record. */
@Composable
fun Cover(song: Song, size: Dp, modifier: Modifier = Modifier) = Box(
    modifier.size(size).clip(CircleShape).background(Night.Tile)
) {
    songArt(song, size)?.let { Image(it.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

/** The ring of bars around a round cover. */
@Composable
fun SoundRing(
    id: String,
    art: Art?,
    playing: Boolean,
    place: () -> Float,
    label: String,
    placeText: (Float) -> String,
    onPreview: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
    section: ClosedFloatingPointRange<Float>? = null,
    cover: @Composable (Modifier, @Composable BoxScope.() -> Unit) -> Unit
) = Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), Alignment.Center) {
    val high = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    SoundBars(
        id, true, playing, place, (art?.tint ?: Scene.tint(id)).light, label, placeText, onPreview, onSeek,
        Modifier.widthIn(max = (high * 0.41f).coerceAtLeast(230.dp)).fillMaxWidth(0.9f), section
    ) {
        // A new cover swings into its place.
        val swing = remember(id) { Animatable(0f) }
        LaunchedEffect(swing) { swing.animateTo(1f, spring(0.6f, 240f)) }
        cover(
            Modifier.fillMaxSize(COVER_PART).graphicsLayer {
                scaleX = 0.86f + 0.14f * swing.value
                scaleY = scaleX
                rotationZ = -14 * (1 - swing.value)
            }
        ) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Night.Tile)) {
                art?.let { Image(it.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

/** The title in the middle, with [end] on its right. */
@Composable
fun Titles(title: String, about: String, badge: String = "", end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
) {
    Spacer(Modifier.width(48.dp))
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Note(about, Modifier.weight(1f, fill = false), lines = 1)
            if (badge.isNotEmpty()) Note(badge, color = Night.Gold, lines = 1)
        }
    }
    Box(Modifier.size(48.dp)) { end() }
}

/** The words under the ends of a [SeekBar]: how far it is, and how long. */
@Composable
fun Ends(start: String, end: String) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    Text(start, color = Night.Bright, style = MaterialTheme.typography.labelLarge)
    Text(end, color = Night.Muted, style = MaterialTheme.typography.labelLarge)
}
