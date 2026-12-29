package com.elajazz.nightlisten

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** One of the ten voices that come with the download. [sample] is a sentence it spoke, inside the app. */
data class NaturalVoice(val number: Int, val name: String, val about: String, val sample: Int) {
    val woman get() = number < 5
    val id get() = NaturalVoices.PREFIX + number
}

/** How far the download is. */
sealed interface NaturalState {
    /** [problem] says why the last try stopped, if there was one. [part] is what is already here. */
    data class Away(val problem: String = "", val part: Float = 0f) : NaturalState
    data class Loading(val part: Float) : NaturalState
    data object Unpacking : NaturalState
    data object Ready : NaturalState
}

/**
 * Voices that sound more like people than those of most phones: Supertonic 3, run on the phone by
 * sherpa-onnx. They are too big for the app itself, so they are downloaded once, when asked for.
 */
object NaturalVoices {
    const val PREFIX = "natural|"
    const val LICENCE = "https://huggingface.co/supertone-oss-archive/supertonic-3/blob/main/LICENSE"
    const val DOWNLOAD_MB = 129
    const val FOLDER_MB = 146

    val all = listOf(
        NaturalVoice(0, "Grace", "high and unhurried", R.raw.natural_0),
        NaturalVoice(1, "Ruth", "the highest", R.raw.natural_1),
        NaturalVoice(2, "Naomi", "high and slow", R.raw.natural_2),
        NaturalVoice(3, "Clara", "high and quick", R.raw.natural_3),
        NaturalVoice(4, "Lydia", "the lowest", R.raw.natural_4),
        NaturalVoice(5, "Daniel", "the highest", R.raw.natural_5),
        NaturalVoice(6, "Samuel", "deep and unhurried", R.raw.natural_6),
        NaturalVoice(7, "Thomas", "deep and quick", R.raw.natural_7),
        NaturalVoice(8, "Caleb", "in the middle", R.raw.natural_8),
        NaturalVoice(9, "Elijah", "the deepest", R.raw.natural_9)
    )

    private const val TAG = "NightListen"
    private const val ADDRESS = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
        "sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
    private const val BYTES = 128_774_318L
    private const val SHA_256 = "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427"

    /** The engine stops the whole app when a file is broken, so their sizes are checked before. */
    private val files = mapOf(
        "duration_predictor.int8.onnx" to 3_700_147L,
        "text_encoder.int8.onnx" to 36_416_150L,
        "vector_estimator.int8.onnx" to 78_400_833L,
        "vocoder.int8.onnx" to 25_991_073L,
        "tts.json" to 8_253L,
        "unicode_indexer.bin" to 262_144L,
        "voice.bin" to 517_168L
    )
    private const val TRIES = 4
    private const val RETRY_MS = 2_000L

    /** Better first, quicker second. The makers advise 5 to 12. */
    private const val STEPS = 8
    private const val QUICK_STEPS = 5

    /** Work time for a second of sound. Above the first, use fewer steps. Above the second, it can't keep up. */
    private const val BUSY = 0.6
    private const val TOO_SLOW = 0.95

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var archive: File
    private lateinit var folder: File
    private var job: Job? = null

    @Volatile
    private var call: Call? = null
    private var engine: OfflineTts? = null
    private var steps = STEPS

    /** The engine does not run on this phone, so the phone's own voice reads instead. */
    @Volatile
    private var broken = false

    val state = MutableStateFlow<NaturalState>(NaturalState.Away())

    /** This phone needs longer to make the sound than to play it. */
    val slow = MutableStateFlow(false)

    fun start(context: Context) {
        folder = File(context.noBackupFilesDir, "natural")
        archive = File(context.noBackupFilesDir, "natural.tar.bz2")
        state.value = if (complete(folder)) NaturalState.Ready else NaturalState.Away(part = part())
    }

    fun find(choice: String) = all.find { it.id == choice }

    /** The voice to read with, when it was chosen and can speak. */
    fun ready(choice: String) = find(choice)?.takeIf { state.value == NaturalState.Ready && !broken }

    private fun complete(folder: File) = files.all { (name, size) -> File(folder, name).length() == size }
    private fun part() = archive.length().toFloat() / BYTES

    // Download

    @Synchronized
    fun fetch() {
        if (job?.isActive == true || state.value == NaturalState.Ready) return
        state.value = NaturalState.Loading(part())
        val before = job
        job = scope.launch {
            before?.join() // Two at once would spoil the file
            state.value = try {
                load()
                state.value = NaturalState.Unpacking
                unpack()
                NaturalState.Ready
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                Log.w(TAG, "The voices did not arrive", e)
                NaturalState.Away(if (e is Told) e.message.orEmpty() else NO_INTERNET, part())
            }
        }
    }

    /** What has arrived is kept, and the next [fetch] goes on from there. */
    @Synchronized
    fun pause() {
        job?.cancel()
        call?.let { scope.launch { it.cancel() } }
        if (state.value != NaturalState.Ready) state.value = NaturalState.Away(part = part())
    }

    /** Frees the space. Takes a moment while a sentence is being spoken. */
    fun remove() {
        pause()
        state.value = NaturalState.Away()
        letGo()
        folder.deleteRecursively()
        archive.delete()
    }

    private class Told(message: String) : IOException(message)

    private suspend fun load() {
        val free = StatFs(archive.parentFile!!.path).availableBytes
        val needed = BYTES - archive.length() + files.values.sum() + 20_000_000
        if (free < needed) throw Told("Not enough space. Free ${(needed - free) / 1_000_000 + 1} MB on your phone first.")
        var tries = 0
        while (archive.length() < BYTES) {
            val before = archive.length()
            try {
                loadRest(before)
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                // Every bit of progress earns new tries, so a weak connection gets there too.
                if (archive.length() > before) tries = 0
                if (e is Told || ++tries >= TRIES) throw e
                delay(RETRY_MS * tries)
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        archive.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != SHA_256) {
            archive.delete()
            throw Told("The download was damaged on the way. Please try again.")
        }
    }

    private suspend fun loadRest(from: Long) {
        val request = Request.Builder().url(ADDRESS).apply { if (from > 0) header("Range", "bytes=$from-") }.build()
        client.newCall(request).also { call = it }.execute().use { response ->
            if (!response.isSuccessful) throw IOException("The answer was ${response.code}")
            // Some networks ignore the range and start again.
            val more = response.code == 206
            var size = if (more) from else 0
            FileOutputStream(archive, more).use { out ->
                val input = response.body.byteStream()
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    if (size > BYTES) {
                        archive.delete()
                        throw Told("This network sent something else. Please try another connection.")
                    }
                    out.write(buffer, 0, count)
                    val part = size.toFloat() / BYTES
                    val shown = (state.value as? NaturalState.Loading)?.part ?: 0f
                    if (part - shown >= 0.002f || part < shown) {
                        coroutineContext.ensureActive()
                        state.value = NaturalState.Loading(part)
                    }
                }
            }
            if (size < BYTES) throw IOException("The connection ended early")
        }
    }

    private suspend fun unpack() {
        val partial = File(folder.path + ".partial").apply { deleteRecursively() }
        partial.mkdirs()
        unpack(archive, partial, files.keys) { coroutineContext.ensureActive() }
        if (!complete(partial)) throw Told("The voices could not be unpacked. Please try again.")
        folder.deleteRecursively()
        if (!partial.renameTo(folder)) throw Told("The voices could not be unpacked. Please try again.")
        archive.delete()
    }

    /** Writes only the files in [names], wherever they are in the archive. */
    internal suspend fun unpack(archive: File, folder: File, names: Set<String>, onStep: suspend () -> Unit) {
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered(1 shl 16))).use { tar ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val name = (tar.nextTarEntry ?: break).name.substringAfterLast('/')
                if (name !in names) continue
                File(folder, name).outputStream().use { out ->
                    while (true) {
                        onStep()
                        val count = tar.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                }
            }
        }
    }

    // Speaking

    /**
     * Lets [voice] speak [text] into [file]. False when the engine does not run on this phone.
     * Only [Speaker] calls this, and never on the main thread.
     */
    @Synchronized
    fun write(voice: NaturalVoice, text: String, file: File): Boolean {
        val engine = try {
            engine ?: connect().also { engine = it }
        } catch (e: LinkageError) {
            Log.w(TAG, "The natural voices do not run on this phone", e)
            broken = true
            return false
        }
        val thread = Thread.currentThread()
        val start = System.nanoTime()
        val sound = engine.generateWithConfigAndCallback(
            text,
            GenerationConfig(
                sid = voice.number,
                numSteps = steps,
                // Shorter parts, so that a jump to another place does not have to wait long.
                extra = mapOf("lang" to "en", "max_len" to "200")
            )
        ) { if (thread.isInterrupted) 0 else 1 }
        if (thread.isInterrupted) throw InterruptedIOException()
        if (sound.samples.isEmpty()) throw IOException("The voice said nothing")
        file.writeBytes(wav(sound.samples, sound.sampleRate))
        adapt((System.nanoTime() - start) / 1e9 / (sound.samples.size.toDouble() / sound.sampleRate))
        return true
    }

    /** A simple phone gets the quicker way, so that the reading does not pause. */
    private fun adapt(pace: Double) {
        Log.i(TAG, "Natural voice: %.2f s of work for a second of sound, %d steps".format(pace, steps))
        if (steps == STEPS) {
            if (pace > BUSY) steps = QUICK_STEPS
        } else {
            slow.value = pace > TOO_SLOW
        }
    }

    private fun connect(): OfflineTts {
        fun path(name: String) = File(folder, name).path
        if (!complete(folder)) {
            state.value = NaturalState.Away()
            throw IOException("The voices are gone")
        }
        return OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = path("duration_predictor.int8.onnx"),
                        textEncoder = path("text_encoder.int8.onnx"),
                        vectorEstimator = path("vector_estimator.int8.onnx"),
                        vocoder = path("vocoder.int8.onnx"),
                        ttsJson = path("tts.json"),
                        unicodeIndexer = path("unicode_indexer.bin"),
                        voiceStyle = path("voice.bin")
                    ),
                    numThreads = 2
                )
            )
        )
    }

    /** Gives back the memory, for when a voice of the phone reads. */
    @Synchronized
    fun letGo() {
        engine?.release()
        engine = null
        slow.value = false
    }

    internal fun wav(samples: FloatArray, rate: Int): ByteArray {
        val size = samples.size * 2
        val data = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(size)
        samples.forEach { data.putShort((it.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()) }
        return data.array()
    }

    private const val NO_INTERNET = "The download stopped. Check your internet and go on from here."
}
