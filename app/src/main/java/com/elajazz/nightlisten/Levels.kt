package com.elajazz.nightlisten

import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * How strong the low and high notes are right now, so that the bars on the screen can move with
 * the sound. It listens to the app's own sound on its way out, never to the microphone.
 */
@UnstableApi
object Levels : TeeAudioProcessor.AudioBufferSink {
    /** False when nobody can see the bars. Then nothing is measured. */
    @Volatile var watched = false

    private const val PER_SECOND = 43
    private const val KEPT = 64 // About 1.5 seconds. The player makes sound at most 0.75 s ahead.
    private const val STALE_MS = 250

    // Sound is measured before it is heard, so each measure waits here until its time.
    private val times = LongArray(KEPT)
    private val measures = Array(KEPT) { FloatArray(Spectrum.BANDS) }
    private var newest = -1
    private var count = 0
    private var next = 0L

    // Only the player's own thread uses these.
    private val recent = FloatArray(Spectrum.SIZE)
    private val measured = FloatArray(Spectrum.BANDS)
    private var at = 0
    private var fresh = 0
    private var rate = 44_100
    private var channels = 2
    private var spectrum = Spectrum(rate)

    // A clock that only runs while there is sound.
    private var played = 0L
    private var since = 0L

    private fun clock() = if (since == 0L) played else played + SystemClock.elapsedRealtime() - since

    @Synchronized
    fun playing(on: Boolean) {
        played = clock()
        since = if (on) SystemClock.elapsedRealtime() else 0L
    }

    @Synchronized
    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        channels = channelCount
        if (rate != sampleRateHz) {
            rate = sampleRateHz
            spectrum = Spectrum(rate)
        }
        recent.fill(0f)
        fresh = 0
        count = 0
        next = clock()
    }

    /** Measuring takes a while, so the screen must not have to wait for it. */
    override fun handleBuffer(buffer: ByteBuffer) {
        if (!watched) {
            forget()
            return
        }
        buffer.order(ByteOrder.nativeOrder())
        val hop = rate / PER_SECOND
        while (buffer.remaining() >= channels * 2) {
            var sum = 0
            repeat(channels) { sum += buffer.short }
            recent[at] = sum / (channels * 32768f)
            at = (at + 1) % recent.size
            if (++fresh < hop) continue
            fresh = 0
            spectrum.measure(recent, at, measured)
            keep()
        }
    }

    @Synchronized
    private fun forget() {
        count = 0
    }

    @Synchronized
    private fun keep() {
        next = max(next, clock())
        newest = (newest + 1) % KEPT
        count = minOf(count + 1, KEPT)
        times[newest] = next
        measured.copyInto(measures[newest])
        next += 1000 / PER_SECOND
    }

    /** Puts what is heard now into [out], from low to high notes, each from 0 to 1. */
    @Synchronized
    fun read(out: FloatArray) {
        val now = clock()
        for (back in 0 until count) {
            val i = (newest - back + KEPT) % KEPT
            if (times[i] > now) continue
            if (now - times[i] < STALE_MS) measures[i].copyInto(out) else out.fill(0f)
            return
        }
        out.fill(0f)
    }
}

/** Splits sound into bands of notes. */
internal class Spectrum(rate: Int) {
    private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val cosines = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val sines = FloatArray(SIZE / 2) { sin(2 * PI * it / SIZE).toFloat() }
    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val edges = IntArray(BANDS + 1) {
        val hertz = LOWEST * (HIGHEST / LOWEST).pow(it / BANDS.toDouble())
        (hertz * SIZE / rate).toInt().coerceIn(1, SIZE / 2 - 1)
    }

    /** The loudest of the last seconds. Quiet recordings move the bars too. */
    private var loudest = QUIET

    /** [samples] is a ring that begins at [start]. */
    fun measure(samples: FloatArray, start: Int, out: FloatArray) {
        for (i in 0 until SIZE) {
            val j = Integer.reverse(i) ushr (32 - BITS)
            real[j] = samples[(start + i) % SIZE] * window[i]
            imaginary[j] = 0f
        }
        transform()
        var top = -200f
        for (band in 0 until BANDS) {
            val from = edges[band]
            val to = max(from + 1, edges[band + 1])
            var power = 1e-12f
            for (i in from until to) power += real[i] * real[i] + imaginary[i] * imaginary[i]
            // High notes carry less power, but are heard as well as low ones.
            val lift = 3 * log2(from.toFloat())
            out[band] = 10 * log10(power / (to - from)) - FULL + lift
            top = max(top, out[band])
        }
        loudest = max(max(loudest - FORGET, top), QUIET)
        for (band in 0 until BANDS) out[band] = (1 - (loudest - out[band]) / RANGE).coerceIn(0f, 1f)
    }

    private fun transform() {
        var half = 1
        while (half < SIZE) {
            val step = SIZE / (half * 2)
            for (first in 0 until SIZE step half * 2) {
                for (k in 0 until half) {
                    val a = first + k
                    val b = a + half
                    val c = cosines[k * step]
                    val s = sines[k * step]
                    val r = real[b] * c + imaginary[b] * s
                    val i = imaginary[b] * c - real[b] * s
                    real[b] = real[a] - r
                    imaginary[b] = imaginary[a] - i
                    real[a] += r
                    imaginary[a] += i
                }
            }
            half *= 2
        }
    }

    companion object {
        const val BANDS = 24
        private const val BITS = 11
        const val SIZE = 1 shl BITS
        private const val LOWEST = 50.0
        private const val HIGHEST = 9_000.0

        // Decibels
        private const val FULL = 54f // What the loudest single note measures
        private const val QUIET = -45f
        private const val RANGE = 32f
        private const val FORGET = 0.08f // For each measure, so about 3 in a second
    }
}
