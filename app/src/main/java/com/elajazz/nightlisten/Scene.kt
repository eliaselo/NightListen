package com.elajazz.nightlisten

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The colours of a song, video or book: [light] for its bars, [flood] for the small player. */
data class Tint(val light: Color, val flood: Color)

/** Night landscapes, drawn for songs and books that have no picture. The same id gives the same one. */
internal object Scene {
    private enum class Kind { Hills, Lake, City, Church, Dawn, Pines }

    private class Palette(val top: Long, val low: Long, val far: Long, val front: Long, val tint: Tint) {
        constructor(top: Long, low: Long, far: Long, front: Long, flood: Long, light: Long) :
            this(top, low, far, front, Tint(Color(light), Color(flood)))
    }

    private val palettes = listOf(
        Palette(0xFF0A2036, 0xFF2F8093, 0xFF1B5067, 0xFF0C1C2A, 0xFF15596B, 0xFF86D3DE), // Lake
        Palette(0xFF1B1140, 0xFF8A4B93, 0xFF45296A, 0xFF1A1230, 0xFF65357C, 0xFFD9A5EA), // Plum
        Palette(0xFF24122F, 0xFFD2694A, 0xFF6D2F43, 0xFF22131F, 0xFF94402F, 0xFFFFB08E), // Ember
        Palette(0xFF07231F, 0xFF4D9476, 0xFF1D5145, 0xFF0B1D1B, 0xFF1D6150, 0xFF93DCB8), // Pine
        Palette(0xFF0A1440, 0xFF4A6FC4, 0xFF24407F, 0xFF0D1630, 0xFF2C4C9C, 0xFFA5C0FF), // Blue
        Palette(0xFF27102D, 0xFFC65F83, 0xFF6F2C57, 0xFF23111F, 0xFF93345C, 0xFFFFACC6) // Rose
    )
    private const val LAMP = 0xFFFFD98F
    private const val STAR = 0xFFFFE2A6

    private fun palette(id: String) = palettes[id.hashCode().mod(palettes.size)]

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
        return Tint(Color.hsl(hue, 0.7f, 0.77f), Color.hsl(hue, 0.5f, 0.28f))
    }

    /** A picture [width] wide. [tall] is the shape of a book, otherwise it is square. */
    fun draw(id: String, width: Int, tall: Boolean = false): Bitmap {
        val space = if (tall) 200f else 300f
        val high = if (tall) 286f else 300f
        val picture = createBitmap(width, (width * high / space).toInt())
        val canvas = Canvas(picture)
        canvas.scale(width / space, width / space)
        val palette = palette(id)
        val kind = Kind.entries[(id.hashCode() / 7).mod(Kind.entries.size)]
        // The landscape is 420 wide. A cover shows its middle.
        canvas.withTranslation(if (tall) -170f else -60f, if (tall) -130f else -120f) {
            paint(this, palette, kind, Random(id.hashCode()))
        }
        return picture
    }

    private fun paint(canvas: Canvas, colors: Palette, kind: Kind, random: Random) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun r() = random.nextFloat()
        fun fill(color: Long, alpha: Float = 1f) = paint.apply {
            shader = null
            style = Paint.Style.FILL
            this.color = color.toInt()
            this.alpha = (alpha * 255).toInt()
        }
        paint.shader = LinearGradient(
            0f, 0f, 0f, 420f,
            intArrayOf(colors.top.toInt(), colors.low.toInt()), floatArrayOf(0f, 0.82f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 420f, 420f, paint)
        if (kind == Kind.Dawn) {
            fill(LAMP, 0.13f)
            for (i in 0 until 9) {
                val angle = (-160 + i * 17.5) * PI / 180
                canvas.drawPath(
                    shape(
                        210f, 330f,
                        210 + 520 * cos(angle - 0.045).toFloat(), 330 + 520 * sin(angle - 0.045).toFloat(),
                        210 + 520 * cos(angle + 0.045).toFloat(), 330 + 520 * sin(angle + 0.045).toFloat()
                    ),
                    paint
                )
            }
        }
        repeat(46) {
            fill(0xFFFFFFFF, 0.45f + r() * 0.5f)
            canvas.drawCircle(r() * 420, 100 + r() * r() * 170, 0.6f + r() * 1.3f, paint)
        }
        fill(STAR)
        canvas.drawPath(star(110 + r() * 190, 145 + r() * 40, 11f), paint)
        canvas.drawPath(star(90 + r() * 230, 200 + r() * 40, 6f), paint)

        when (kind) {
            Kind.City -> city(canvas, colors, ::r) { fill(it) }
            else -> {
                fill(colors.far)
                val base = if (kind == Kind.Lake) 285f else 300f
                canvas.drawPath(ridge(base, if (kind == Kind.Dawn) 60f else 110f, ::r), paint)
            }
        }
        if (kind == Kind.Lake) {
            fill(colors.low)
            canvas.drawRect(-10f, 284f, 430f, 430f, paint)
            for (i in 0 until 16) {
                fill(if (i % 3 == 0) STAR else colors.far, 0.8f)
                val left = r() * 380
                canvas.drawRoundRect(left, 292f + i * 6, left + 30 + r() * 90, 294.4f + i * 6, 1.2f, 1.2f, paint)
            }
        }
        fill(colors.front)
        val left = if (kind == Kind.Hills) 372f else 382f
        canvas.drawPath(
            Path().apply {
                moveTo(-10f, 430f)
                lineTo(-10f, left)
                quadTo(110f, left - 34, 225f, left - 10)
                quadTo(330f, left + 6, 430f, left - 20)
                lineTo(430f, 430f)
                close()
            },
            paint
        )
        when (kind) {
            Kind.Hills -> { // A tree
                canvas.drawRect(279f, 300f, 285f, 372f, paint)
                canvas.drawOval(252f, 262f, 312f, 330f, paint)
            }
            Kind.Lake -> { // A boat
                canvas.drawPath(shape(232f, 352f, 296f, 352f, 286f, 366f, 242f, 366f), paint)
                canvas.drawPath(shape(262f, 349f, 262f, 295f, 286f, 343f), paint)
            }
            Kind.Church -> {
                canvas.drawPath(shape(222f, 378f, 222f, 318f, 250f, 288f, 278f, 318f, 278f, 378f), paint)
                canvas.drawRect(247.5f, 262f, 252.5f, 294f, paint)
                canvas.drawRect(240f, 270f, 260f, 275f, paint)
                fill(LAMP)
                canvas.drawRoundRect(243f, 334f, 257f, 366f, 7f, 7f, paint)
            }
            Kind.Pines -> for (i in 0 until 13) {
                val x = i * 35 + r() * 14 - 8
                val h = 60 + abs(i - 6) * 13 + r() * 26
                val top = 384 - h
                canvas.drawPath(
                    shape(
                        x, top, x + h * 0.2f, top + h * 0.45f, x + h * 0.12f, top + h * 0.45f,
                        x + h * 0.28f, top + h * 1.05f, x - h * 0.28f, top + h * 1.05f,
                        x - h * 0.12f, top + h * 0.45f, x - h * 0.2f, top + h * 0.45f
                    ),
                    paint
                )
            }
            Kind.City, Kind.Dawn -> Unit
        }
    }

    private fun city(canvas: Canvas, colors: Palette, r: () -> Float, fill: (Long) -> Paint) {
        var x = -10f
        while (x < 430) {
            val wide = 22 + r() * 30
            val top = 340 - r() * 150
            canvas.drawRect(x, top, x + wide + 1, 400f, fill(colors.far))
            val lamp = fill(LAMP)
            var a = x + 6
            while (a < x + wide - 6) {
                var b = top + 10
                while (b < 385) {
                    if (r() > 0.66f) canvas.drawRect(a, b, a + 4, b + 6, lamp)
                    b += 14
                }
                a += 9
            }
            x += wide
        }
    }

    private fun ridge(base: Float, height: Float, r: () -> Float) = Path().apply {
        moveTo(-10f, 430f)
        lineTo(-10f, base)
        var x = -10f
        var up = false
        while (x < 430) {
            x += 62 * (0.7f + r() * 0.6f)
            up = !up
            lineTo(x, base - if (up) height * r() else 0f)
        }
        lineTo(430f, 430f)
        close()
    }

    private fun shape(vararg points: Float) = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }

    private fun star(x: Float, y: Float, size: Float) = Path().apply {
        val near = size * 0.12f
        moveTo(x, y - size)
        quadTo(x + near, y - near, x + size, y)
        quadTo(x + near, y + near, x, y + size)
        quadTo(x - near, y + near, x - size, y)
        quadTo(x - near, y - near, x, y - size)
        close()
    }
}
