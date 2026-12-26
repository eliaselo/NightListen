package com.elajazz.nightlisten

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/* The pieces that all the pages are made of. */

val PictureShape = RoundedCornerShape(14.dp)

/** The empty edge left and right of a page. Rows that scroll sideways run over it. */
val EDGE = 20.dp
fun Modifier.edges() = padding(horizontal = EDGE)

@Composable
fun FrontCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().background(Night.Card, RoundedCornerShape(18.dp)).padding(18.dp),
    content = content
)

/** The large name of a page, with [actions] on its right. */
@Composable
fun PageTop(title: String, actions: @Composable () -> Unit = {}) = Row(
    Modifier.edges().fillMaxWidth().padding(top = 18.dp, bottom = 16.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically
) {
    val style = MaterialTheme.typography.headlineLarge
    Text(
        title, Modifier.weight(1f).semantics { heading() },
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(16.sp, style.fontSize, 1.sp),
        style = style
    )
    actions()
    Icon(painterResource(R.drawable.ic_elajazz), null, Modifier.size(36.dp, 39.dp), Color.Unspecified)
}

@Composable
fun Heading(text: String, top: Dp = 32.dp) = Text(
    text,
    Modifier.edges().padding(top = top, bottom = 14.dp).semantics { heading() },
    style = MaterialTheme.typography.headlineMedium
)

/** A row that scrolls sideways, from one edge of the screen to the other. */
@Composable
fun Shelf(gap: Dp = 14.dp, content: LazyListScope.() -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(gap), content = content)

/** How far something has been played. */
@Composable
fun ProgressLine(modifier: Modifier = Modifier, from: () -> Float = { 0f }, to: () -> Float) =
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.24f), cornerRadius = round)
        val start = from().coerceIn(0f, 1f) * size.width
        val width = (to().coerceIn(0f, 1f) * size.width - start).coerceAtLeast(0f)
        if (width > 0) drawRoundRect(Night.Gold, Offset(start, 0f), Size(width, size.height), round)
    }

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
fun PlayButton(
    playing: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    title: String = "",
    onClick: () -> Unit
) = Box(
    modifier
        .size(size)
        .clip(CircleShape)
        .background(Night.Gold)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = "${if (playing) "Pause" else "Play"} $title".trim() },
    Alignment.Center
) {
    Icon(
        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
        null, Modifier.size(size * 0.42f), Night.OnGold
    )
}

@Composable
fun Skip(forward: Boolean, small: Boolean = false, onClick: () -> Unit) = Column(
    Modifier
        .size(if (small) 46.dp else 52.dp, 52.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (forward) "Forward 10 seconds" else "Back 10 seconds" },
    Arrangement.Center,
    Alignment.CenterHorizontally
) {
    Icon(
        painterResource(if (forward) R.drawable.ic_forward else R.drawable.ic_back),
        null, Modifier.size(if (small) 20.dp else 24.dp), Night.Ivory
    )
    Text("10 s", color = Night.Ivory, maxLines = 1, style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp))
}

/** A round-ended button. The gold one is the main thing to do. */
@Composable
fun Pill(
    text: String,
    icon: Int? = null,
    modifier: Modifier = Modifier,
    gold: Boolean = false,
    onClick: () -> Unit
) {
    val color = if (gold) Night.OnGold else Night.Ivory
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (gold) Night.Gold else Night.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), color)
        Text(text, color = color, maxLines = 1, style = MaterialTheme.typography.labelLarge)
    }
}

/** A quiet gold button. */
@Composable
fun QuietButton(text: String, icon: Int? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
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
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, fill: Color = Night.Card, onClick: () -> Unit) = Box(
    modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(if (on) Night.Ivory else fill)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = on }
        .padding(horizontal = 15.dp),
    Alignment.Center
) {
    Text(
        text,
        color = if (on) Night.Ink else Night.Ivory,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
    )
}

/** Set A, Set B and so on. */
@Composable
fun BoxButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    color: Color = Night.Ivory,
    fill: Color = Night.Glass,
    label: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label })
            .padding(horizontal = 4.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), color)
        if (text.isNotEmpty()) Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge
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
    shape = RoundedCornerShape(16.dp),
    keyboardOptions = keyboardOptions,
    keyboardActions = androidx.compose.foundation.text.KeyboardActions { onDone() },
    colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Night.Input,
        unfocusedContainerColor = Night.Input,
        unfocusedBorderColor = Color.Transparent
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
    /** The colour of the part between A and B. */
    band: Color = Night.Ivory,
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
            // The line reaches both edges, and only the handle goes past them.
            modifier = Modifier.layout { bar, limits ->
                val past = 9.dp.roundToPx()
                val wide = limits.maxWidth + past * 2
                val placed = bar.measure(limits.copy(minWidth = wide, maxWidth = wide))
                layout(limits.maxWidth, placed.height) { placed.place(-past, 0) }
            }.height(48.dp).semantics {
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
                    Box(Modifier.fillMaxWidth().height(6.dp).background(Night.Divider, CircleShape))
                    if (loop?.b != null) {
                        Box(
                            Modifier
                                .offset(x = width * part(loop.a))
                                .width(width * (part(loop.b) - part(loop.a)))
                                .height(16.dp)
                                .background(band.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(part(shown.toLong()))
                            .height(6.dp)
                            .background(Night.Gold, CircleShape)
                    )
                    for (mark in listOfNotNull(loop?.a, loop?.b)) {
                        Box(
                            Modifier
                                .offset(x = width * part(mark) - 1.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(Color.White)
                        )
                    }
                }
            }
        )
        if (dragged != null) {
            val middle = maxWidth * part(shown.toLong())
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
                var moved = Offset.Zero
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

/** A picture and the colours that go with it. A [drawn] one is not the thing's own picture. */
class Art(val picture: ImageBitmap, val tint: Tint, val drawn: Boolean)

private val arts = object : LruCache<String, Art>(40_000_000) {
    override fun sizeOf(key: String, value: Art) = value.picture.run { width * height * 4 }
}

/** Pictures are made in a few sizes only, so that pages can share them. */
private val WIDTHS = listOf(64.dp, 168.dp, 372.dp)

/** The picture found by [load], or a drawn cover. Null for the moment it takes. */
@Composable
private fun art(id: String, width: Dp, shape: CoverShape, load: (Int) -> Bitmap?): Art? {
    val wide = WIDTHS.firstOrNull { it >= width } ?: WIDTHS.last()
    val pixels = with(LocalDensity.current) { wide.roundToPx() }
    val key = "$pixels $shape $id"
    val art by produceState(arts[key], key) {
        value = arts[key] ?: withContext(Dispatchers.IO) {
            val found = load(pixels)
            if (found != null) Art(found.asImageBitmap(), Covers.tint(found) ?: Covers.tint(id), false)
            else Art(Covers.draw(id, pixels, shape).asImageBitmap(), Covers.tint(id), true)
        }.also {
            // The picture of a video may still come when there is internet again.
            if (!it.drawn || !Playback.isVideo(id)) arts.put(key, it)
        }
    }
    return art
}

@Composable
fun videoArt(url: String, width: Dp) =
    art(url, width, CoverShape.Wide) { Thumbnails.load(url, large = it > 640) }

@Composable
fun artOf(thing: Playable, width: Dp, shape: CoverShape = CoverShape.Square): Art? {
    val context = LocalContext.current.applicationContext
    return when (thing) {
        is Song -> art(thing.id, width, shape) { Library.cover(context, thing, it) }
        is Video -> videoArt(thing.url, width)
        is Book -> art(thing.id, width, shape) { BitmapFactory.decodeFile(BookShelf.cover(thing.id).path) }
    }
}

fun tintOf(thing: Playable) = Covers.tint(if (thing is Book) thing.id else thing.key)

/** Fills [modifier] with [art]. */
@Composable
fun Picture(art: Art?, modifier: Modifier) = Box(modifier.background(Night.Tile)) {
    if (art != null) Image(art.picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
}

@Composable
fun Cover(thing: Playable, size: Dp, corner: Dp = 10.dp) =
    Picture(artOf(thing, size), Modifier.size(size).clip(RoundedCornerShape(corner)))

/** A folder [width] wide, with the picture of one of its first songs on the front. */
@Composable
fun FolderCover(group: Group, width: Dp) {
    val context = LocalContext.current.applicationContext
    val art = art("folder:${group.key}", width, CoverShape.Wide) { pixels ->
        group.songs.take(3).firstNotNullOfOrNull { Library.cover(context, it, pixels) }
    }
    val color = (art?.tint ?: Covers.tint("folder:${group.key}")).light
    Box(Modifier.size(width, width / 1.2f)) {
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / 240, Offset.Zero) {
                val tab = Path().apply {
                    moveTo(0f, 26f)
                    quadraticTo(0f, 8f, 18f, 8f)
                    lineTo(78f, 8f)
                    quadraticTo(86f, 8f, 91f, 13.5f)
                    lineTo(104f, 27f)
                    lineTo(222f, 27f)
                    quadraticTo(240f, 27f, 240f, 45f)
                    lineTo(240f, 160f)
                    lineTo(0f, 160f)
                    close()
                }
                drawPath(tab, color)
                drawRect(Night.Ivory, Offset(12f, 32f), Size(216f, 58f), 0.9f)
            }
        }
        Picture(
            art,
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .clip(RoundedCornerShape(width * 0.075f))
        )
    }
}

/** The front of a book. A drawn one gets the title and the author on it. */
@Composable
fun BookFront(book: Book, modifier: Modifier, width: Dp = 168.dp) {
    val art = artOf(book, width, CoverShape.Tall)
    Box(modifier.aspectRatio(0.69f).clip(RoundedCornerShape(4.dp, 10.dp, 10.dp, 4.dp))) {
        Picture(art, Modifier.matchParentSize())
        Box(Modifier.fillMaxHeight().width(9.dp).background(Color.Black.copy(alpha = 0.24f)))
        Box(Modifier.padding(start = 9.dp).fillMaxHeight().width(1.dp).background(Color.White.copy(alpha = 0.18f)))
        if (art?.drawn != true) return@Box
        val shade = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 16f)
        Column(Modifier.fillMaxSize().padding(18.dp, 14.dp, 12.dp, 12.dp), Arrangement.SpaceBetween) {
            Text(
                book.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 19.sp, lineHeight = 21.sp, letterSpacing = (-0.02).em, shadow = shade
                )
            )
            Text(
                book.author,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp, shadow = shade)
            )
        }
    }
}

/** The ring of bars around a round cover, [size] wide. */
@Composable
fun SoundRing(
    thing: Playable,
    size: Dp,
    playing: Boolean,
    place: () -> Float,
    label: String,
    placeText: (Float) -> String,
    onPreview: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
    section: ClosedFloatingPointRange<Float>? = null,
    cover: @Composable (Modifier, @Composable BoxScope.() -> Unit) -> Unit
) {
    val art = artOf(thing, 280.dp)
    SoundBars(
        thing.key, true, playing, place, (art?.tint ?: tintOf(thing)).light, label, placeText, onPreview, onSeek,
        Modifier.size(size), section
    ) {
        // A new cover swings into its place.
        val swing = remember(thing.key) { Animatable(0f) }
        LaunchedEffect(swing) { swing.animateTo(1f, spring(0.6f, 240f)) }
        cover(
            Modifier.fillMaxSize(COVER_PART).graphicsLayer {
                scaleX = 0.86f + 0.14f * swing.value
                scaleY = scaleX
                rotationZ = -14 * (1 - swing.value)
            }
        ) {
            Picture(art, Modifier.fillMaxSize().clip(CircleShape))
        }
    }
}

/** The words under the ends of a [SeekBar]: how far it is, and how long. */
@Composable
fun Ends(start: String, end: String) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    val style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Text(start, color = Night.Icon, style = style)
    Text(end, color = Night.Icon, style = style)
}
