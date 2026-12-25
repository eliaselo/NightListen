package com.elajazz.nightlisten

import android.os.SystemClock
import kotlin.math.pow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** The part of song [id] being repeated. Without [b], the person is still choosing the end. */
data class Loop(val id: String, val a: Long, val b: Long? = null)

sealed interface Sleep {
    data object Off : Sleep
    data object EndOfSong : Sleep

    /** Stops at [end], measured with [SystemClock.elapsedRealtime]. */
    data class At(val end: Long, val minutes: Int) : Sleep
}

/** Wishes of the screen that the player itself has no words for. The service carries them out. */
object Playback {
    val loop = MutableStateFlow<Loop?>(null)
    val sleep = MutableStateFlow<Sleep>(Sleep.Off)

    /** Whether the sound may walk away from someone who falls asleep. See [Lamp]. */
    val lamp = MutableStateFlow(false)

    /** The screen was touched. */
    val touched = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** False when the phone is locked or the picture is not on the screen. Then only the sound is loaded. */
    val videoVisible = MutableStateFlow(false)

    /** Decibels for each band of [EqualizerProcessor]. */
    val equalizer = MutableStateFlow(List(5) { 0 })

    /** Finished, but left out for now. */
    const val PITCH_CHANGER = false

    const val SKIP_MS = 10_000L
    private const val FADE_MS = 30_000f

    /** Longer recordings carry on where they stopped. */
    private const val LONG_MS = 10 * 60_000L

    fun isVideo(id: String?) = id != null && id.startsWith("https://")

    // A piece of a book is called "book:<book>#<number>" in the player.
    private const val BOOK = "book:"

    /** Addresses that [Speaker] turns into sound. */
    const val VOICE = "voice"
    fun isBook(id: String?) = id != null && id.startsWith(BOOK)
    fun isSong(id: String?) = id != null && !isVideo(id) && !isBook(id)
    fun pieceId(book: String, piece: Int) = "$BOOK$book#$piece"
    fun bookOf(id: String?) = id?.takeIf(::isBook)?.removePrefix(BOOK)?.substringBefore('#')

    /** A whole book, wherever it is open. */
    fun bookKey(book: String) = BOOK + book
    fun pieceOf(id: String?) = id?.takeIf(::isBook)?.substringAfter('#')?.toIntOrNull() ?: 0

    /** Volume while the sleep timer runs out. */
    fun volume(millisecondsLeft: Long) = (millisecondsLeft / FADE_MS).coerceIn(0f, 1f)

    fun pitchFactor(semitones: Int) = 2f.pow(semitones / 12f)

    /** Where to start next time, for something that stopped at [position]. */
    fun resumeAt(position: Long, duration: Long) =
        if (duration > LONG_MS && position in 5_000..duration - 5_000) position else 0L
}
