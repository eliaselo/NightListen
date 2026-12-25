package com.elajazz.nightlisten

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything the sound goes through on its way out: pitch and speed first, then equalizer and [Lamp]. */
@UnstableApi
class SoundChain : AudioProcessorChain {
    private val stretch = StretchProcessor()
    val equalizer = EqualizerProcessor()
    val distance = DistanceProcessor()
    private val bars = TeeAudioProcessor(Levels) // Last, so the bars show what is heard

    override fun getAudioProcessors(): Array<AudioProcessor> = arrayOf(stretch, equalizer, distance, bars)

    override fun applyPlaybackParameters(parameters: PlaybackParameters): PlaybackParameters {
        stretch.speed = parameters.speed
        stretch.pitch = parameters.pitch
        return parameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean) = false

    override fun getMediaDuration(playoutDuration: Long) =
        if (stretch.isActive) (playoutDuration * stretch.speed.toDouble()).toLong() else playoutDuration

    override fun getSkippedOutputFrameCount() = 0L
}

/** Changes pitch and speed with Rubber Band. Does nothing, and costs nothing, when both are 1. */
@UnstableApi
class StretchProcessor : BaseAudioProcessor() {
    var speed = 1f
    var pitch = 1f
    private var handle = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun isActive() = super.isActive() && (abs(speed - 1) > 1e-4 || abs(pitch - 1) > 1e-4)

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val direct = if (inputBuffer.isDirect) {
            inputBuffer
        } else {
            ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
                .apply { put(inputBuffer.duplicate()); flip() }
        }
        write(handle, direct, direct.position(), size / inputAudioFormat.bytesPerFrame)
        inputBuffer.position(inputBuffer.limit())
    }

    override fun getOutput(): ByteBuffer {
        if (!hasPendingOutput() && handle != 0L) {
            val frames = available(handle)
            if (frames > 0) {
                val bytes = frames * inputAudioFormat.bytesPerFrame
                val buffer = replaceOutputBuffer(bytes)
                read(handle, buffer, frames)
                buffer.limit(bytes)
            }
        }
        return super.getOutput()
    }

    override fun onQueueEndOfStream() {
        if (handle != 0L) finish(handle)
    }

    override fun isEnded() = super.isEnded() && (handle == 0L || available(handle) == 0)

    override fun onFlush(streamMetadata: StreamMetadata) {
        release()
        if (isActive) {
            handle = create(
                inputAudioFormat.sampleRate,
                inputAudioFormat.channelCount,
                speed.toDouble(),
                pitch.toDouble()
            )
        }
    }

    override fun onReset() = release()

    private fun release() {
        if (handle != 0L) destroy(handle)
        handle = 0
    }

    companion object {
        init {
            System.loadLibrary("nightlisten")
        }

        @JvmStatic private external fun create(rate: Int, channels: Int, speed: Double, pitch: Double): Long
        @JvmStatic private external fun destroy(handle: Long)
        @JvmStatic private external fun write(handle: Long, buffer: ByteBuffer, offset: Int, frames: Int)
        @JvmStatic private external fun finish(handle: Long)
        @JvmStatic private external fun available(handle: Long): Int
        @JvmStatic private external fun read(handle: Long, buffer: ByteBuffer, frames: Int)
    }
}

/**
 * Five bands. The volume goes down by as much as the strongest boost goes up, and a limiter
 * catches what is left, so loud songs do not distort.
 */
@UnstableApi
class EqualizerProcessor : BaseAudioProcessor() {
    /** Decibels for each band. Safe to change from any thread while playing. */
    @Volatile var gains: List<Int> = List(BANDS.size) { 0 }

    /** Fade in after the next jump, so that A to B does not click. */
    @Volatile var softStart = false

    private var applied: List<Int>? = null
    private var filters = emptyList<Biquad>()
    private var state = Array(0) { DoubleArray(0) }
    private var preamp = 1.0
    private var limit = 1.0
    private var release = 0.0
    private var fadeLength = 0
    private var fadeLeft = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        applied = null
        limit = 1.0
        fadeLength = inputAudioFormat.sampleRate / 100
        fadeLeft = if (softStart) fadeLength else 0
        softStart = false
    }

    private fun prepare(wanted: List<Int>) {
        applied = wanted
        val rate = inputAudioFormat.sampleRate.toDouble()
        val size = BANDS.size * 2
        filters = wanted.mapIndexed { i, gain -> Biquad.of(i, gain.toDouble(), rate) }
        if (state.size != inputAudioFormat.channelCount) {
            state = Array(inputAudioFormat.channelCount) { DoubleArray(size) }
        }
        preamp = 10.0.pow(-max(0, wanted.max()) / 20.0)
        release = 1 - exp(-1 / (0.15 * rate))
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val wanted = gains
        if (wanted.all { it == 0 } && fadeLeft == 0) {
            applied = null
            output.put(inputBuffer)
            output.flip()
            return
        }
        if (wanted != applied) prepare(wanted)
        val channels = inputAudioFormat.channelCount
        val frame = DoubleArray(channels)
        while (inputBuffer.remaining() >= channels * 2) {
            var peak = 0.0
            for (c in 0 until channels) {
                var x = inputBuffer.short / 32768.0 * preamp
                filters.forEachIndexed { i, f -> x = f.run(x, state[c], i * 2) }
                frame[c] = x
                peak = max(peak, abs(x))
            }
            limit += (1 - limit) * release
            if (peak * limit > CEILING) limit = CEILING / peak
            var gain = limit
            if (fadeLeft > 0) gain *= 1.0 - fadeLeft-- / fadeLength.toDouble()
            for (c in 0 until channels) {
                output.putShort((frame[c] * gain * 32767).roundToInt().toShort())
            }
        }
        output.flip()
    }

    companion object {
        val BANDS = listOf(80, 250, 900, 3500, 10_000)
        private const val CEILING = 0.98
    }
}

/** One band of the equalizer, after Robert Bristow-Johnson's audio EQ cookbook. */
@UnstableApi
internal class Biquad(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
) {
    fun run(x: Double, state: DoubleArray, at: Int): Double {
        val y = b0 * x + state[at]
        state[at] = b1 * x - a1 * y + state[at + 1]
        state[at + 1] = b2 * x - a2 * y
        return y
    }

    companion object {
        /** The first band lifts everything below it, the last everything above, others a hill. */
        fun of(band: Int, decibels: Double, rate: Double): Biquad {
            val hertz = EqualizerProcessor.BANDS[band].toDouble().coerceAtMost(rate * 0.45)
            val a = 10.0.pow(decibels / 40)
            val w = 2 * PI * hertz / rate
            val cosW = cos(w)
            val last = EqualizerProcessor.BANDS.lastIndex
            if (band in 1 until last) {
                val alpha = sin(w) / 2 // Q = 1
                val a0 = 1 + alpha / a
                return Biquad(
                    (1 + alpha * a) / a0, -2 * cosW / a0, (1 - alpha * a) / a0,
                    -2 * cosW / a0, (1 - alpha / a) / a0
                )
            }
            val s = if (band == 0) 1 else -1
            val k = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            val a0 = (a + 1) + s * (a - 1) * cosW + k
            return Biquad(
                a * ((a + 1) - s * (a - 1) * cosW + k) / a0,
                s * 2 * a * ((a - 1) - s * (a + 1) * cosW) / a0,
                a * ((a + 1) - s * (a - 1) * cosW - k) / a0,
                s * -2 * ((a - 1) + s * (a + 1) * cosW) / a0,
                ((a + 1) + s * (a - 1) * cosW - k) / a0
            )
        }
    }
}
