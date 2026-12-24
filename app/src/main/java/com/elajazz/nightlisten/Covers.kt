package com.elajazz.nightlisten

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** The colours of a song, video or book: [light] for its bars, [flood] for the page behind them. */
data class Tint(val light: Color, val flood: Color)

/** The shape of a cover: a song, the front of a book, or a video. */
enum class CoverShape(val width: Float, val height: Float) { Square(300f, 300f), Tall(220f, 320f), Wide(416f, 234f) }

/** Covers for songs and books that have no picture, drawn from code. The same id gives the same one. */
internal object Covers {
    private enum class Kind { Trails, Dunes, Ridges, Water, Lights }

    private class Palette(val deep: Long, val middle: Long, val light: Long, flood: Long) {
        val tint = Tint(Color(light), Color(flood))
    }

    private val palettes = listOf(
        Palette(0xFF04172A, 0xFF1C6683, 0xFFA9E4EA, 0xFF123F54), // Lake
        Palette(0xFF1C0818, 0xFF8F2F4E, 0xFFFFBCC3, 0xFF551C34), // Wine
        Palette(0xFF200C12, 0xFFB9522F, 0xFFFFCC9F, 0xFF63291D), // Ember
        Palette(0xFF031D19, 0xFF2F7A5F, 0xFFB8EECB, 0xFF174637), // Forest
        Palette(0xFF060D30, 0xFF3058BA, 0xFFC0D3FF, 0xFF1C3573), // Cobalt
        Palette(0xFF171107, 0xFFA27A30, 0xFFFFE6A8, 0xFF4F3C19) // Brass
    )
    private const val LAMP = 0xFFFFE3A6
    private const val WHITE = 0xFFFFFFFF

    /** Neighbouring numbers give very different covers, so a list of songs doesn't look all the same. */
    private fun mixed(id: String): Int {
        var h = id.hashCode()
        h = (h xor (h ushr 15)) * 0x2c1b3c6d
        h = (h xor (h ushr 12)) * 0x297a2d39
        return h xor (h ushr 15)
    }

    private fun palette(id: String) = palettes[mixed(id).mod(palettes.size)]

    fun tint(id: String) = palette(id).tint

    /** Colours that go with a real picture, or null when it is nearly grey. */
    fun tint(picture: Bitmap): Tint? {
        val small = picture.copy(Bitmap.Config.ARGB_8888, false).scale(12, 12)
        var x = 0.0
        var y = 0.0
        val hsv = FloatArray(3)
        for (i in 0 until 144) {
            android.graphics.Color.colorToHSV(small[i % 12, i / 12], hsv)
            val strength = hsv[1] * hsv[2]
            x += strength * cos(hsv[0] * PI / 180)
            y += strength * sin(hsv[0] * PI / 180)
        }
        if (x * x + y * y < 36) return null
        val hue = ((Math.toDegrees(kotlin.math.atan2(y, x)) + 360) % 360).toFloat()
        return Tint(Color.hsl(hue, 0.7f, 0.77f), Color.hsl(hue, 0.5f, 0.24f))
    }

    /** A picture [width] pixels wide. */
    fun draw(id: String, width: Int, shape: CoverShape = CoverShape.Square): Bitmap {
        val picture = createBitmap(width, (width * shape.height / shape.width).toInt())
        val canvas = Canvas(picture)
        canvas.scale(width / shape.width, width / shape.width)
        val kind = Kind.entries[(mixed(id) / 7).mod(Kind.entries.size)]
        Painter(canvas, palette(id), shape.width, shape.height, mixed(id).mod(997)).paint(kind)
        return picture
    }

    private class Painter(
        private val canvas: Canvas,
        private val colors: Palette,
        private val w: Float,
        private val h: Float,
        private val seed: Int
    ) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        /** Thickness of lines and size of stars go with the shorter side. */
        private val k = minOf(w, h) / 300
        private var state = (seed + 3) * 9301L + 49297

        private fun r(): Float {
            state = state * 16807 % 2147483647
            return (state / 2147483647.0).toFloat()
        }

        private fun fill(color: Long, alpha: Float = 1f) = paint.apply {
            shader = null
            style = Paint.Style.FILL
            this.color = color.toInt()
            this.alpha = (alpha * 255).toInt()
        }

        private fun line(color: Long, width: Float, alpha: Float = 1f) = fill(color, alpha).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
        }

        fun paint(kind: Kind) {
            repeat(6) { r() } // The first numbers of near seeds look alike
            paint.shader = LinearGradient(
                0f, 0f, 0f, h, colors.deep.toInt(), colors.middle.toInt(), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            when (kind) {
                Kind.Trails -> trails()
                Kind.Dunes -> dunes()
                Kind.Ridges -> ridges()
                Kind.Water -> water()
                Kind.Lights -> lights()
            }
        }

        private fun hill(top: Float, height: Float, waves: Float, color: Long) {
            val path = Path().apply {
                moveTo(0f, h)
                for (i in 0..24) {
                    val x = i / 24f
                    lineTo(x * w, top + sin(x * waves + seed) * height + sin(x * waves * 2.3f + seed) * height * 0.35f)
                }
                lineTo(w, h)
                close()
            }
            canvas.drawPath(path, fill(color))
        }

        private fun stars(count: Int, bottom: Float) = repeat(count) {
            canvas.drawCircle(r() * w, r() * bottom, (0.5f + r() * 1.1f) * k, fill(WHITE, 0.3f + r() * 0.6f))
        }

        /** Stars turning around one point, over pines. */
        private fun trails() {
            val x = w * (0.3f + r() * 0.4f)
            val y = h * 0.6f
            val end = hypot(w, h) * 0.8f
            var away = 9 * k
            while (away < end) {
                val oval = RectF(x - away, y - away, x + away, y + away)
                repeat(if (away > 90 * k) 3 else 2) {
                    val start = r() * 360
                    val sweep = 28 + r() * 63
                    val color = if (r() > 0.8f) LAMP else colors.light
                    canvas.drawArc(oval, start, sweep, false, line(color, (0.7f + r() * 1.3f) * k, 0.3f + r() * 0.6f))
                }
                away += (3.6f + r() * 3.4f) * k
            }
            hill(h * 0.84f, h * 0.03f, 5f, colors.deep)
            for (i in 0 until 9) {
                val middle = w * (r() * r() * 0.55f + if (i % 2 == 1) 0.02f else 0.6f)
                val tall = h * (0.13f + r() * 0.17f)
                val foot = h * 0.86f
                val tree = Path().apply {
                    moveTo(middle, foot - tall)
                    lineTo(middle + tall * 0.2f, foot + 4)
                    lineTo(middle - tall * 0.2f, foot + 4)
                    close()
                }
                canvas.drawPath(tree, fill(colors.deep))
            }
        }

        private fun dunes() {
            val color = listOf(colors.light, colors.middle, colors.middle, colors.deep, colors.deep)
            val strength = listOf(0.38f, 0.85f, 1f, 0.62f, 1f)
            val edge = listOf(0.5f, 0.9f, 0.45f, 0.35f, 0.3f)
            for (i in 0 until 5) {
                val top = h * (0.36f + i * 0.135f)
                val crest = Path()
                for (step in 0..30) {
                    val x = step / 30f
                    val y = top + sin(x * (3 + i * 0.5f) + seed * 1.7f + i * 2.1f) * h * 0.085f
                    if (step == 0) crest.moveTo(0f, y) else crest.lineTo(x * w, y)
                }
                val sand = Path(crest).apply {
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                canvas.drawPath(sand, fill(color[i], strength[i]))
                canvas.drawPath(crest, line(if (i == 1) LAMP else colors.light, 1.6f * k, edge[i]))
            }
        }

        /** Lines of sound, one behind the other. */
        private fun ridges() {
            for (i in 0 until 19) {
                val y = h * (0.24f + i * 0.036f)
                val middle = w * (0.38f + r() * 0.24f)
                val path = Path()
                for (step in 0..44) {
                    val x = w * (0.1f + 0.8f * step / 44)
                    val near = exp(-((x - middle) / (w * 0.2f)).pow(2))
                    val wave = 0.07f + 0.07f * abs(sin(x * 0.045f / k + i * 0.5f + seed)) + r() * 0.012f
                    val at = y - near * h * wave - r() * h * 0.004f
                    if (step == 0) path.moveTo(x, at) else path.lineTo(x, at)
                }
                canvas.drawPath(path, fill(colors.deep, 0.88f))
                canvas.drawPath(path, line(if (i == 7 || i == 12) LAMP else colors.light, 1.5f * k))
            }
        }

        private fun water() {
            val shore = h * 0.52f
            val x = w * (0.35f + r() * 0.3f)
            stars(40, shore * 0.8f)
            canvas.drawOval(x - w * 0.42f, shore - h * 0.045f, x + w * 0.42f, shore + h * 0.045f, fill(colors.light, 0.55f))
            canvas.drawRect(0f, shore, w, h, fill(colors.deep))
            val mountains = Path().apply {
                moveTo(0f, shore + 1)
                for (i in 0..9) lineTo(w * i / 9, shore - h * if (i % 2 == 1) 0.05f + r() * 0.13f else 0.02f + r() * 0.03f)
                lineTo(w, shore + 1)
                close()
            }
            canvas.drawPath(mountains, fill(colors.deep))
            for (i in 0 until 34) {
                val t = i / 34f
                val wide = w * (0.05f + t * 0.3f) * (0.4f + r())
                val left = x - wide / 2 + (r() - 0.5f) * w * 0.12f
                val top = shore + 6 * k + t * t * (h - shore)
                val color = if (i % 3 == 0) LAMP else colors.light
                canvas.drawRoundRect(left, top, left + wide, top + (1.2f + t * 2.4f) * k, 2f, 2f, fill(color, 0.85f - t * 0.55f))
            }
        }

        /** Northern lights over hills. */
        private fun lights() {
            stars(34, h * 0.6f)
            for (layer in 0 until 3) {
                val base = h * (0.44f + layer * 0.13f)
                for (i in 0 until 70) {
                    val x = w * i / 70
                    val y = base + sin(i / 70f * (5 + layer) + seed + layer * 2) * h * 0.1f
                    val tall = h * (0.16f + 0.16f * abs(sin(i * 0.21f + layer + seed))) * (0.7f + r() * 0.5f)
                    val color = if (layer == 1) LAMP else colors.light
                    canvas.drawRect(x, y - tall, x + w / 70 + 0.6f, y, fill(color, 0.1f + r() * 0.22f))
                }
            }
            hill(h * 0.8f, h * 0.05f, 6f, colors.middle)
            hill(h * 0.88f, h * 0.035f, 4f, colors.deep)
        }
    }
}
