package com.elajazz.nightlisten

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/**
 * Where someone fell asleep. [id] is what the player calls a song, a video or a piece of a book,
 * [at] is the time of day in milliseconds. [shown] once the app has pointed it out.
 */
data class Mark(val id: String, val position: Long, val at: Long, val shown: Boolean = false)

/**
 * The Lamp: while the phone lies still the sound slowly walks away, and then it stops. Moving or
 * using the phone brings it back. There is no timer to set.
 */
internal class LampWatch(now: Long, place: Mark?) {
    private var awakeAt = now
    private var heardAt = now

    /** The last thing heard for certain. */
    var place = place
        private set
    private var moved = false

    fun awake(now: Long) {
        awakeAt = now
        moved = true
    }

    /** The sensor is working. Without it, nobody can tell whether the phone is still. */
    fun sensed(now: Long) {
        heardAt = now
    }

    /** Once in a while. [here] is what is playing, [silent] when a call holds the sound back. */
    fun tick(now: Long, since: Long, here: Mark?, silent: Boolean) {
        if (now - heardAt > DEAF_MS) awake(now)
        if (silent) awakeAt = minOf(now, awakeAt + since)
        if (moved || place == null) place = here ?: place
        moved = false
    }

    /** 0 is near, 1 is gone. */
    fun away(now: Long) = ((now - awakeAt - STILL_MS) / WALK_MS.toFloat()).coerceIn(0f, 1f)

    fun asleep(now: Long) = now - awakeAt >= STILL_MS

    companion object {
        const val STILL_MS = 5 * 60_000L
        const val WALK_MS = 24 * 60_000L
        private const val DEAF_MS = 10_000L
    }
}

/** Tells a phone that is moved a little from one that lies still. */
internal class Stillness {
    private var gravity = FloatArray(0)
    private var rest = FloatArray(0)

    /** Trembling that is always there: the sensor itself, or music from the phone's own speaker. */
    private var noise = 0f

    /** True when [now], in m/s² along the three sides of the phone, means that it moved. */
    fun moves(now: FloatArray): Boolean {
        if (gravity.isEmpty()) {
            gravity = now.copyOf(3)
            rest = now.copyOf(3)
            return false
        }
        val jolt = distance(now, gravity)
        val limit = (noise * 4).coerceIn(SMALLEST_JOLT, LARGEST_NOISE)
        noise += (jolt - noise) * 0.005f
        for (i in 0..2) gravity[i] += (now[i] - gravity[i]) * 0.1f
        // A slow turn has no jolt, but ends in another position.
        val turned = distance(gravity, rest) > TURN
        if (turned || jolt > limit) gravity.copyInto(rest)
        return turned || jolt > limit
    }

    private fun distance(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in 0..2) sum += (a[i] - b[i]) * (a[i] - b[i])
        return sqrt(sum)
    }

    private companion object {
        const val SMALLEST_JOLT = 0.4f
        const val LARGEST_NOISE = 1f
        const val TURN = 0.7f // About four degrees. Breathing moves a phone less.
    }
}

/** Runs [LampWatch] for the player, with the phone's motion sensor. Use it from the main thread. */
@UnstableApi
class Lamp(private val context: Context, private val sound: DistanceProcessor) {
    private var watch: LampWatch? = null

    fun awake() {
        watch?.awake(SystemClock.elapsedRealtime())
        sound.away = 0f
    }

    /** Lasts as long as something plays. [here] is what plays now, [stop] ends it. */
    suspend fun follow(here: () -> Mark?, silent: () -> Boolean, stop: () -> Unit) {
        val began = SystemClock.elapsedRealtime()
        val watch = LampWatch(began, here())
        this.watch = watch
        sound.away = 0f
        val sensors = context.getSystemService(SensorManager::class.java)
        val stillness = Stillness()
        val sensing = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                watch.sensed(SystemClock.elapsedRealtime())
                if (stillness.moves(event.values)) awake()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val using = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = awake()
        }
        sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(sensing, it, SENSE_EVERY_US, Handler(Looper.getMainLooper()))
        }
        val signs = IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(VOLUME_CHANGED) }
        ContextCompat.registerReceiver(context, using, signs, ContextCompat.RECEIVER_EXPORTED)
        try {
            var last = began
            while (true) {
                val now = SystemClock.elapsedRealtime()
                // Whoever has the picture on is watching.
                if (Playback.videoVisible.value) watch.awake(now)
                watch.tick(now, now - last, here(), silent())
                last = now
                val away = watch.away(now)
                sound.away = away
                if (away >= 1f) {
                    delay(LAST_SOUND_MS)
                    // Someone may have moved at the last moment.
                    if (watch.away(SystemClock.elapsedRealtime()) >= 1f) stop()
                }
                delay(if (away > 0) 250 else 1000)
            }
        } finally {
            sensors?.unregisterListener(sensing)
            context.unregisterReceiver(using)
        }
    }

    /** The sound has stopped. Gives the place where the listener fell asleep, if that is why. */
    fun ended(): Mark? {
        val watch = watch ?: return null
        this.watch = null
        return watch.place?.takeIf { watch.asleep(SystemClock.elapsedRealtime()) }
    }

    companion object {
        private const val SENSE_EVERY_US = 60_000
        private const val LAST_SOUND_MS = 1500L
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

        /** The last words before sleep are often not remembered. */
        const val BEFORE_MS = 15_000L
    }
}

/** Makes the sound walk away: softer, duller, and with more of the room in it. */
@UnstableApi
class DistanceProcessor : BaseAudioProcessor() {
    /** 0 is near, 1 is gone. Safe to change from any thread while playing. */
    @Volatile var away = 0f

    private var now = 0f
    private var step = 0f
    private var rate = 44_100
    private var low = Array(0) { DoubleArray(2) }
    private var rooms = emptyList<Room>()

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        rate = inputAudioFormat.sampleRate
        step = 1f / (rate * COMES_BACK_IN)
        low = Array(inputAudioFormat.channelCount) { DoubleArray(2) }
        rooms = emptyList()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        if (away == 0f && now == 0f) {
            rooms = emptyList()
            low.forEach { it.fill(0.0) }
            output.put(inputBuffer)
            output.flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        if (rooms.isEmpty()) rooms = List(channels) { Room(rate, it) }
        while (inputBuffer.remaining() >= channels * 2) {
            // The distance changes slowly, so it is enough to look at it now and then.
            val target = away
            val z = now.toDouble()
            val dull = 1 - exp(-2 * PI * 11_000 * 0.055.pow(z) / rate)
            val filtered = (z * 10).coerceAtMost(1.0)
            val near = (1 - z).pow(1.7)
            val room = 0.9 * z * (1 - z).pow(1.1)
            var left = minOf(BLOCK, inputBuffer.remaining() / (channels * 2))
            now += (target - now).coerceIn(-step * left, step * left)
            while (left-- > 0) {
                for (c in 0 until channels) {
                    val x = inputBuffer.short.toDouble()
                    val state = low[c]
                    state[0] += (x - state[0]) * dull
                    state[1] += (state[0] - state[1]) * dull
                    val far = x + (state[1] - x) * filtered
                    val y = far * near + rooms[c].run(state[1]) * room
                    output.putShort(y.roundToInt().coerceIn(-32_768, 32_767).toShort())
                }
            }
        }
        output.flip()
    }

    /** The echo of a small room, after Schroeder. */
    private class Room(rate: Int, side: Int) {
        private val combs = COMBS.map { DoubleArray((it + side * 0.0005).times(rate).roundToInt()) }
        private val spread = DoubleArray((0.005 * rate).roundToInt())
        private val at = IntArray(COMBS.size + 1)

        fun run(x: Double): Double {
            var sum = 0.0
            for (i in combs.indices) {
                val line = combs[i]
                val old = line[at[i]]
                line[at[i]] = x + old * 0.77
                if (++at[i] == line.size) at[i] = 0
                sum += old
            }
            sum *= 0.25
            val i = combs.size
            val old = spread[at[i]]
            val y = old - 0.6 * sum
            spread[at[i]] = sum + 0.6 * y
            if (++at[i] == spread.size) at[i] = 0
            return y
        }

        private companion object {
            val COMBS = listOf(0.0297, 0.0371, 0.0411, 0.0437)
        }
    }

    private companion object {
        const val COMES_BACK_IN = 1.2f // Seconds
        const val BLOCK = 64
    }
}
