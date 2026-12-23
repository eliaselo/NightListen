package com.elajazz.nightlisten

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sqrt

/** One of the phone's voices for books. [id] says where to find it again, [sample] is a sentence it spoke. */
data class Narrator(val id: String, val woman: Boolean, val accent: String, val sample: File) {
    companion object {
        /** Voices above this many hertz are usually women's, and below it men's. */
        private const val BETWEEN = 160.0

        fun id(engine: String, voice: String) = "$engine|$voice"
        fun engineOf(id: String) = id.substringBefore('|', "").ifEmpty { null }
        fun voiceOf(id: String) = id.substringAfter('|', "")

        /** Phones do not say whose voice it is, so listen to how high it is. */
        fun isWoman(sound: File): Boolean? {
            val bytes = sound.readBytes()
            val (samples, rate) = Wav.read(bytes) ?: return null
            return pitch(samples, rate)?.let { it > BETWEEN }
        }

        /** The middle pitch of the voice in hertz, found by comparing the sound with itself a moment later. */
        internal fun pitch(samples: ShortArray, rate: Int): Double? {
            val window = rate / 25
            val shortest = rate / 350
            val longest = rate / 70
            val loudest = samples.maxOfOrNull { kotlin.math.abs(it.toInt()) } ?: return null
            val found = mutableListOf<Double>()
            var start = 0
            while (start + window + longest < samples.size) {
                val here = correlation(samples, start, window, 0)
                if (sqrt(here / window) > loudest * 0.08) {
                    val all = DoubleArray(longest + 1) { lag ->
                        if (lag < shortest) 0.0
                        else correlation(samples, start, window, lag) /
                            sqrt(here * correlation(samples, start + lag, window, 0)).coerceAtLeast(1.0)
                    }
                    val best = all.max()
                    // Two and three waves fit as well as one, so take the first that is nearly the best.
                    val lag = (shortest + 1 until longest).firstOrNull {
                        all[it] > best * 0.9 && all[it] >= all[it - 1] && all[it] >= all[it + 1]
                    }
                    if (best > 0.6 && lag != null) found += rate / lag.toDouble()
                }
                start += window
            }
            return if (found.size < 5) null else found.sorted()[found.size / 2]
        }

        private fun correlation(samples: ShortArray, start: Int, window: Int, lag: Int): Double {
            var sum = 0.0
            // Every second sample is enough for a voice.
            var i = start
            while (i < start + window) {
                sum += samples[i].toDouble() * samples[i + lag]
                i += 2
            }
            return sum * 2
        }
    }
}

internal object Wav {
    /** The first channel and the samples in a second, or null when it is not plain 16-bit sound. */
    fun read(bytes: ByteArray): Pair<ShortArray, Int>? {
        if (bytes.size < 44) return null
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var channels = 1
        var rate = 0
        var at = 12
        while (at + 8 <= bytes.size) {
            val name = String(bytes, at, 4, Charsets.ISO_8859_1)
            // Some voices leave the size open.
            val size = data.getInt(at + 4).let { if (it < 0 || it > bytes.size - at - 8) bytes.size - at - 8 else it }
            if (name == "fmt " && size >= 16) {
                channels = data.getShort(at + 10).toInt()
                rate = data.getInt(at + 12)
                if (data.getShort(at + 22).toInt() != 16) return null
            } else if (name == "data") {
                if (rate <= 0 || channels !in 1..2) return null
                val frames = size / 2 / channels
                return ShortArray(frames) { data.getShort(at + 8 + it * 2 * channels) } to rate
            }
            at += 8 + size + size % 2
        }
        return null
    }
}

/** English voices that are on the phone itself, so that they also work without internet. */
internal fun TextToSpeech.englishVoices(): List<Voice> {
    val home = Locale.getDefault().country
    return runCatching { voices }.getOrNull().orEmpty()
        .filterNotNull()
        .filter { voice ->
            runCatching { voice.locale.isO3Language }.getOrNull() == "eng" &&
                !voice.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty() &&
                // Another name for one of the others
                !voice.name.endsWith("-language")
        }
        .sortedWith(
            compareByDescending<Voice> { it.country() == home }.thenByDescending { it.country() == "US" }
                .thenBy { it.country() }.thenBy { it.name }
        )
}

/** Some phones write USA instead of US. */
private fun Voice.country() = when (val code = locale.country.uppercase()) {
    "USA" -> "US"
    "GBR" -> "GB"
    "IND" -> "IN"
    "AUS" -> "AU"
    "NGA" -> "NG"
    else -> code
}

internal fun Voice.accent() = when (val code = country()) {
    "US" -> "American"
    "GB" -> "British"
    "IN" -> "Indian"
    "AU" -> "Australian"
    "NG" -> "Nigerian"
    "" -> "English"
    else -> Locale("", code).getDisplayCountry(Locale.ENGLISH)
}

