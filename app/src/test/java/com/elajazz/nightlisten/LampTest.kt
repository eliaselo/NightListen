package com.elajazz.nightlisten

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LampTest {
    private val minute = 60_000L

    /** Plays for [minutes] from [from] on, with a working sensor. The place is the time itself. */
    private fun LampWatch.play(from: Long, minutes: Int, silent: Boolean = false): Long {
        var now = from
        repeat(minutes * 60) {
            now += 1000
            sensed(now)
            tick(now, 1000, Mark("song", now, now), silent)
        }
        return now
    }

    @Test
    fun walksAwayFromSomeoneWhoSleeps() {
        val watch = LampWatch(0, Mark("song", 0, 0))
        var now = watch.play(0, 3)
        assertEquals(0f, watch.away(now))
        watch.awake(now)
        now = watch.play(now, 5)
        assertEquals(0f, watch.away(now))
        assertTrue(watch.asleep(now))
        now = watch.play(now, 12)
        assertEquals(0.5f, watch.away(now), 0.01f)
        now = watch.play(now, 12)
        assertEquals(1f, watch.away(now))
        // The place is the last moment of being awake, not where the sound stopped.
        assertEquals(3 * minute + 1000, watch.place?.position)
    }

    @Test
    fun comesBackAndStartsAgain() {
        val watch = LampWatch(0, null)
        var now = watch.play(0, 20)
        assertTrue(watch.away(now) > 0.5f)
        watch.awake(now)
        assertEquals(0f, watch.away(now))
        now = watch.play(now, 5)
        assertEquals(0f, watch.away(now))
        assertEquals(20 * minute + 1000, watch.place?.position)
    }

    @Test
    fun aCallDoesNotCountAsSleep() {
        val watch = LampWatch(0, null)
        var now = watch.play(0, 4)
        now = watch.play(now, 60, silent = true)
        assertFalse(watch.asleep(now))
        assertTrue(watch.asleep(watch.play(now, 1)))
    }

    /** A phone that does not say whether it moves must never fade while someone walks. */
    @Test
    fun keepsPlayingWithoutASensor() {
        val watch = LampWatch(0, null)
        for (now in 1000..60 * minute step 1000) {
            watch.tick(now, 1000, null, false)
            assertEquals(0f, watch.away(now))
        }
    }

    private fun Stillness.count(samples: Int, at: (Int) -> FloatArray) = (0 until samples).count { moves(at(it)) }

    @Test
    fun tellsMovingFromLyingStill() {
        val random = Random(1)
        fun tremble(size: Float) = (random.nextFloat() - 0.5f) * 2 * size
        // An hour on the bed, with the noise of a simple sensor.
        val phone = Stillness()
        assertEquals(0, phone.count(60_000) { floatArrayOf(tremble(0.1f), tremble(0.1f), 9.8f + tremble(0.1f)) })
        // Lifted a little on one side, slowly.
        assertTrue(phone.count(100) { floatArrayOf(minOf(it / 50f, 1.2f), 0f, 9.75f) } > 0)
        // A nudge.
        assertTrue(phone.count(300) { floatArrayOf(1.2f, 0f, 9.75f) } < 60)
        assertTrue(phone.moves(floatArrayOf(2.2f, 0.4f, 9.75f)))
        // On the chest of someone who breathes: about one degree, every four seconds.
        val chest = Stillness()
        assertEquals(0, chest.count(20_000) { floatArrayOf((0.17 * sin(2 * PI * it / 66)).toFloat() + tremble(0.05f), 0f, 9.8f) })
        // Walking with the phone in a pocket: never a quiet minute.
        val pocket = Stillness()
        repeat(60) { m ->
            val moved = pocket.count(1000) { floatArrayOf(0f, 9.8f + (2.5 * sin(2 * PI * 1.8 * (m * 1000 + it) * 0.06)).toFloat() + tremble(0.3f), 0f) }
            assertTrue("$moved", moved > 100)
        }
    }

    private fun loudness(processor: DistanceProcessor, hertz: Int): Double {
        val rate = 44_100
        var sum = 0.0
        repeat(3) { second ->
            val input = ByteBuffer.allocateDirect(rate * 4).order(ByteOrder.nativeOrder())
            repeat(rate) {
                val x = (sin(2 * PI * hertz * it / rate) * 32_767).toInt().toShort()
                input.putShort(x).putShort(x)
            }
            input.flip()
            processor.queueInput(input)
            val output = processor.output
            assertEquals(rate * 4, output.remaining())
            while (output.hasRemaining()) output.short.toDouble().let { if (second == 2) sum += it * it }
        }
        return 20 * log10(sqrt(sum / (rate * 2)) / 23_170 + 1e-9)
    }

    @Test
    fun soundsFurtherAndFurtherAway() {
        val processor = DistanceProcessor()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertEquals(0.0, loudness(processor, 440), 0.01)
        val voice = listOf(0.25f, 0.5f, 0.75f, 0.95f, 1f).map { processor.away = it; loudness(processor, 440) }
        assertTrue("$voice", (listOf(0.5) + voice).zipWithNext().all { (near, far) -> far < near })
        assertTrue("$voice", voice.last() < -90)
        processor.away = 0.5f
        assertTrue(loudness(processor, 6000) < loudness(processor, 440) - 6)
        processor.away = 0f
        assertEquals(0.0, loudness(processor, 440), 0.01)
    }

    @Test
    fun remembersTheNight() {
        val saved = Saved(lamp = true, mark = Mark("book:b#12", 4000, 1_766_700_000_000))
        assertEquals(saved, Store.read(Store.write(saved)))
    }
}
