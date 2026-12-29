package com.elajazz.nightlisten

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.flow.MutableStateFlow

/** There is no voice for this language. */
class NoVoice(val speech: Speech) : IOException("No voice for ${speech.name}")

/**
 * The phone's own English voice, the [NaturalVoices] and the app's Amharic one, written to small sound
 * files. The player plays those like songs, so the lock screen, speed, sleep timer and headphone buttons work for books too.
 */
object Speaker {
    /** Paused for now. The voice works, but is still robotic. True turns it on. */
    const val AMHARIC_VOICE = false

    private const val GOOGLE = "com.google.android.tts"
    private const val KEPT_FILES = 12
    private const val SAMPLE = "Good evening. Shall I read to you for a while?"
    private const val START_SECONDS = 15L
    private const val PIECE_SECONDS = 180L
    private lateinit var context: Context
    private lateinit var folder: File
    private var voice: TextToSpeech? = null

    /** The choice that [voice] was made for. */
    private var chosen = ""
    private val listening = Any()

    /** An English voice was looked for and not found. The screen explains what to do. */
    val missing = MutableStateFlow(false)

    fun start(context: Context) {
        this.context = context
        folder = File(context.cacheDir, "voice").apply { mkdirs() }
    }

    /** The sound of a piece. Takes a moment, and never runs on the main thread. */
    @Synchronized
    fun sound(uri: Uri): Uri {
        val book = uri.host.orEmpty()
        val number = uri.lastPathSegment.orEmpty().toInt()
        // Until a natural voice has arrived, the phone's own reads.
        val choice = Store.data.voice.takeIf { NaturalVoices.find(it) == null || NaturalVoices.ready(it) != null }.orEmpty()
        val file = File(folder, "$book-$number-${Integer.toHexString(choice.hashCode())}.wav")
        if (!file.exists()) speak(BookShelf.text(book).pieces[number], file)
        file.setLastModified(System.currentTimeMillis())
        folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEPT_FILES).forEach { it.delete() }
        return file.toUri()
    }

    private fun speak(text: String, file: File) {
        val partial = File(folder, "partial.wav")
        if (BookText.speechOf(text) == Speech.Amharic) {
            if (!AMHARIC_VOICE) throw NoVoice(Speech.Amharic)
            AmharicVoice.write(context, text, partial)
            if (!partial.renameTo(file)) throw IOException("Could not keep the sound")
            return
        }
        val natural = NaturalVoices.ready(Store.data.voice)
        if (natural == null) {
            NaturalVoices.letGo()
        } else if (NaturalVoices.write(natural, text, partial)) {
            missing.value = false
            if (!partial.renameTo(file)) throw IOException("Could not keep the sound")
            return
        }
        val voice = english() ?: throw NoVoice(Speech.English)
        try {
            write(voice, text, partial, file.name)
        } catch (e: IOException) {
            // The voice app may have been updated or stopped, so connect again next time.
            if (e !is InterruptedIOException) {
                voice.shutdown()
                this.voice = null
            }
            throw e
        }
        if (!partial.renameTo(file)) throw IOException("Could not keep the sound")
    }

    /** Waits until [voice] has spoken [text] into [file]. */
    private fun write(voice: TextToSpeech, text: String, file: File, name: String) {
        val done = CompletableFuture<Unit>()
        voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                if (id == name) done.complete(Unit)
            }

            @Deprecated("Still called by old voices")
            override fun onError(id: String?) = onError(id, TextToSpeech.ERROR)
            override fun onError(id: String?, code: Int) {
                if (id == name) done.completeExceptionally(IOException("The voice failed ($code)"))
            }
        })
        try {
            if (voice.synthesizeToFile(text, Bundle(), file, name) != TextToSpeech.SUCCESS) {
                throw IOException("The voice did not start")
            }
            done.get(PIECE_SECONDS, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            voice.stop()
            throw InterruptedIOException().initCause(e)
        } catch (e: ExecutionException) {
            throw IOException(e.cause)
        } catch (e: TimeoutException) {
            throw IOException("The voice took too long", e)
        }
    }

    /** Looks again, for example after the person has added a voice. */
    @Synchronized
    fun check() {
        if (NaturalVoices.ready(Store.data.voice) != null) missing.value = false else english()
    }

    /**
     * Lets every English voice on the phone speak a sentence, and tells [onFound] about each. Takes
     * some seconds the first time. Never runs on the main thread.
     */
    fun narrators(onFound: (Narrator) -> Unit): Unit = synchronized(listening) {
        val samples = File(context.cacheDir, "samples").apply { mkdirs() }
        val first = connect(null) ?: return
        val engines = first.engines.map { it.name }.sortedByDescending { it == first.defaultEngine }
        first.shutdown()
        val heard = mutableSetOf<Int>()
        for (engine in engines) {
            val voice = connect(engine) ?: continue
            try {
                for (each in voice.englishVoices()) {
                    val id = Narrator.id(engine, each.name)
                    val file = File(samples, "${Integer.toHexString(id.hashCode())}.wav")
                    try {
                        if (!file.exists()) {
                            if (voice.setVoice(each) != TextToSpeech.SUCCESS) continue
                            val partial = File(samples, "partial.wav")
                            write(voice, SAMPLE, partial, file.name)
                            partial.renameTo(file)
                        }
                        // Some voices are there twice, under two names.
                        if (!heard.add(file.readBytes().contentHashCode())) continue
                        val woman = Narrator.isWoman(file) ?: continue
                        onFound(Narrator(id, woman, each.accent(), file))
                    } catch (e: InterruptedIOException) {
                        throw e
                    } catch (e: IOException) {
                        Log.w("NightListen", "The voice $id does not work", e)
                    }
                }
            } finally {
                voice.shutdown()
            }
        }
    }

    /** The voice the person chose, if the phone still has it. */
    private fun chosenVoice(): TextToSpeech? {
        if (NaturalVoices.find(chosen) != null) return null
        val name = Narrator.voiceOf(chosen).ifEmpty { return null }
        val engine = connect(Narrator.engineOf(chosen)) ?: return null
        val wanted = runCatching { engine.voices }.getOrNull()?.find { it.name == name }
        if (wanted != null && engine.setVoice(wanted) == TextToSpeech.SUCCESS) return engine
        engine.shutdown()
        return null
    }

    /** The chosen voice, else the one in the phone's settings, or another when that does not know the language. */
    private fun english(): TextToSpeech? {
        val choice = Store.data.voice
        if (choice != chosen) {
            voice?.shutdown()
            voice = null
            chosen = choice
        }
        voice?.let { return it }
        chosenVoice()?.let {
            missing.value = false
            voice = it
            return it
        }
        val locale = Locale.getDefault().takeIf { it.language == "en" } ?: Locale.US
        val first = connect(null)
        val others = first?.engines.orEmpty().map { it.name }.filter { it != first?.defaultEngine }
        var found = first?.takeIf { it.speaks(locale) }
        if (found == null) {
            first?.shutdown()
            for (name in others) {
                val other = connect(name) ?: continue
                if (other.speaks(locale)) {
                    found = other
                    break
                }
                other.shutdown()
            }
        }
        missing.value = found == null
        voice = found
        return found
    }

    private fun connect(engine: String?): TextToSpeech? {
        val ready = CompletableFuture<Int>()
        val voice = TextToSpeech(context, { ready.complete(it) }, engine)
        val works = try {
            ready.get(START_SECONDS, TimeUnit.SECONDS) == TextToSpeech.SUCCESS
        } catch (_: TimeoutException) {
            false
        } catch (e: InterruptedException) {
            voice.shutdown()
            throw InterruptedIOException().initCause(e)
        }
        if (works) return voice
        voice.shutdown()
        return null
    }

    private fun TextToSpeech.speaks(locale: Locale) = setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE

    /** Screens where a voice can be added, the best one first. */
    fun waysToAddVoice(): List<Intent> {
        val google = runCatching { context.packageManager.getPackageInfo(GOOGLE, 0) }.isSuccess
        val store = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$GOOGLE".toUri())
        val settings = Intent("com.android.settings.TTS_SETTINGS")
        val list = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(GOOGLE)
        return if (google) listOf(list, settings, store) else listOf(store, settings)
    }
}
