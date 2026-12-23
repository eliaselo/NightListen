package com.elajazz.nightlisten

import android.graphics.Paint
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val BARS = 96
private const val FRAME_MS = 30L // Quick enough for the eye, and kind to the battery

/** The ring is drawn in a space 340 wide: bars from [INNER] outwards, the cover inside. */
private const val SPACE = 340f
private const val INNER = 118f
private const val LONGEST = 44f

/** How much of the ring's width the cover may take. */
const val COVER_PART = 0.62f

/** Heights of the bars that stand still. Each song has its own. */
internal fun restingBars(id: String): FloatArray {
    val random = Random(id.hashCode())
    val shift = random.nextFloat() * 6
    return FloatArray(BARS) { 0.3f + 0.35f * abs(sin(it * 0.19f + shift)) + 0.35f * random.nextFloat() }
}

/** The band of notes that moves bar [i]: low notes at the top of the ring and in the middle of the line. */
internal fun bandOf(i: Int, round: Boolean): Float {
    val away = if (round) minOf(i, BARS - i) else abs(i - BARS / 2)
    return away * (Spectrum.BANDS - 1f) / (BARS / 2)
}

/** Where a finger on the ring points to, from 0 at the top around to 1. It does not jump over the top. */
internal fun ringPart(x: Float, y: Float, before: Float?): Float {
    val part = ((atan2(y.toDouble(), x.toDouble()) / (2 * PI) + 1.25) % 1).toFloat()
    return when {
        before == null -> part
        before - part > 0.5f -> 1f
        part - before > 0.5f -> 0f
        else -> part
    }
}

/**
 * The bars that move with the sound and show the place. A finger along them chooses another place,
 * and the player jumps when it lifts. [place] and [section] go from 0 to 1.
 */
@OptIn(UnstableApi::class)
@Composable
fun SoundBars(
    id: String,
    round: Boolean,
    playing: Boolean,
    place: () -> Float,
    light: Color,
    label: String,
    placeText: (Float) -> String,
    onPreview: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    section: ClosedFloatingPointRange<Float>? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val resting = remember(id, round) { restingBars(id) }
    val heights = remember(round) { resting.copyOf() }
    var frame by remember { mutableIntStateOf(0) }
    val resolver = LocalContext.current.contentResolver
    LaunchedEffect(resting, playing) {
        // Some people turn movement off in the phone's settings.
        val still = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (still) {
            resting.copyInto(heights)
            frame++
            return@LaunchedEffect
        }
        val levels = FloatArray(Spectrum.BANDS)
        var last = 0L
        var moving = true
        while (playing || moving) {
            withFrameMillis { now ->
                if (now - last < FRAME_MS) return@withFrameMillis
                last = now
                if (playing) Levels.read(levels)
                moving = false
                for (i in 0 until BARS) {
                    val wanted = if (playing) {
                        val band = bandOf(i, round)
                        val low = band.toInt().coerceAtMost(levels.size - 2)
                        val level = levels[low] + (levels[low + 1] - levels[low]) * (band - low)
                        0.12f + 0.18f * resting[i] + level * (0.55f + 0.3f * resting[i])
                    } else {
                        resting[i]
                    }
                    val change = wanted - heights[i]
                    if (abs(change) > 0.004f) moving = true
                    heights[i] += change * if (change > 0) 0.55f else 0.2f
                }
                frame++
            }
        }
    }

    val seek by rememberUpdatedState(onSeek)
    val preview by rememberUpdatedState(onPreview)
    val shape = if (round) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.fillMaxWidth().height(56.dp)
    Box(modifier.then(shape), Alignment.Center) {
        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND } }
        val lines = remember { FloatArray(BARS * 4) }
        Canvas(
            Modifier
                .matchParentSize()
                .semantics {
                    val now = place()
                    contentDescription = label
                    stateDescription = placeText(now)
                    progressBarRangeInfo = ProgressBarRangeInfo(now, 0f..1f)
                    setProgress { seek(it.coerceIn(0f, 1f)); true }
                }
                .pointerInput(round) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        val from = down.position - middle
                        if (round && from.getDistance() / middle.x !in COVER_PART..1.08f) return@awaitEachGesture
                        fun part(at: Offset, before: Float?) =
                            if (round) ringPart(at.x - middle.x, at.y - middle.y, before)
                            else (at.x / size.width).coerceIn(0f, 1f)

                        var chosen = part(down.position, null)
                        var dragging = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) {
                                preview(null)
                                return@awaitEachGesture // The page is scrolling
                            }
                            val moved = change.position - down.position
                            if (!dragging && moved.getDistance() > viewConfiguration.touchSlop) {
                                // Along the bars chooses a place. Across them scrolls the page.
                                val along = if (round) abs(moved.x * from.y - moved.y * from.x) else abs(moved.x)
                                val across = if (round) abs(moved.x * from.x + moved.y * from.y) else abs(moved.y)
                                if (along < across) return@awaitEachGesture
                                dragging = true
                            }
                            if (dragging) {
                                change.consume()
                                chosen = part(change.position, chosen)
                                preview(chosen)
                            }
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                        }
                        seek(chosen)
                        preview(null)
                    }
                }
        ) {
            frame // Read here, so that a new frame only draws again
            val now = place()
            val unit = size.width / SPACE
            paint.strokeWidth = (if (round) 4f else 2.4f) * unit
            val canvas = drawContext.canvas.nativeCanvas
            fun bars(color: Color, chosen: (Float) -> Boolean) {
                var n = 0
                for (i in 0 until BARS) {
                    val part = i / BARS.toFloat()
                    if (!chosen(part)) continue
                    val height = heights[i].coerceIn(0.03f, 1f)
                    if (round) {
                        val angle = part * 2 * PI - PI / 2
                        val x = cos(angle).toFloat() * unit
                        val y = sin(angle).toFloat() * unit
                        val end = INNER + 4 + height * LONGEST
                        lines[n++] = center.x + x * INNER
                        lines[n++] = center.y + y * INNER
                        lines[n++] = center.x + x * end
                        lines[n++] = center.y + y * end
                    } else {
                        val x = size.width * (i + 0.5f) / BARS
                        val half = height * (size.height / 2 - paint.strokeWidth)
                        lines[n++] = x
                        lines[n++] = center.y - half
                        lines[n++] = x
                        lines[n++] = center.y + half
                    }
                }
                paint.color = color.toArgb()
                canvas.drawLines(lines, 0, n, paint)
            }
            val inside = { part: Float -> section != null && part in section }
            bars(light.copy(alpha = 0.42f)) { it > now && !inside(it) }
            bars(Color.White) { it > now && inside(it) }
            bars(Night.Bright) { it <= now }
            if (section != null && round) {
                drawArc(
                    Color.White, section.start * 360 - 90, (section.endInclusive - section.start) * 360, false,
                    center - Offset(INNER - 6, INNER - 6) * unit,
                    androidx.compose.ui.geometry.Size(INNER - 6, INNER - 6) * 2f * unit,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * unit)
                )
            }
        }
        content()
    }
}
