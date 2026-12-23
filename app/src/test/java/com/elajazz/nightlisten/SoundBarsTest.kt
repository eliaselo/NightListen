package com.elajazz.nightlisten

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundBarsTest {
    private fun measure(spectrum: Spectrum, strength: Double, hertz: Double) = FloatArray(Spectrum.BANDS).also {
        val sound = FloatArray(Spectrum.SIZE) { i -> (strength * sin(2 * PI * hertz * i / 44_100)).toFloat() }
        spectrum.measure(sound, 0, it)
    }

    @Test
    fun lowNotesMoveLowBarsAndHighNotesHighBars() {
        val low = measure(Spectrum(44_100), 0.5, 100.0)
        val high = measure(Spectrum(44_100), 0.5, 5000.0)
        assertTrue(low.indices.maxBy { low[it] } < 6)
        assertTrue(high.indices.maxBy { high[it] } > 17)
        assertEquals(1f, low.max(), 0.01f)
        assertEquals(0f, low.last(), 0.01f)
    }

    @Test
    fun silenceMovesNothingAndQuietSoundStillDoes() {
        assertEquals(0f, measure(Spectrum(44_100), 0.0, 440.0).max(), 0f)
        assertTrue(measure(Spectrum(44_100), 0.02, 440.0).max() > 0.5f)
    }

    @Test
    fun theRingStartsAtTheTopAndStopsAtItsEnd() {
        assertEquals(0f, ringPart(0f, -1f, null), 0.001f)
        assertEquals(0.25f, ringPart(1f, 0f, null), 0.001f)
        assertEquals(0.5f, ringPart(0f, 1f, null), 0.001f)
        assertEquals(0.75f, ringPart(-1f, 0f, null), 0.001f)
        assertEquals(1f, ringPart(0.1f, -1f, 0.98f), 0f)
        assertEquals(0f, ringPart(-0.1f, -1f, 0.02f), 0f)
    }

    @Test
    fun everySongHasItsOwnBars() {
        assertArrayEquals(restingBars("a"), restingBars("a"), 0f)
        assertTrue(!restingBars("a").contentEquals(restingBars("b")))
        assertEquals(0f, bandOf(0, round = true), 0f)
        assertEquals(Spectrum.BANDS - 1f, bandOf(48, round = true), 0f)
        assertEquals(bandOf(10, round = true), bandOf(86, round = true), 0f)
        assertEquals(0f, bandOf(48, round = false), 0f)
    }
}
