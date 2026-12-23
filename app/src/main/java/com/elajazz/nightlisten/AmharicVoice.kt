package com.elajazz.nightlisten

import android.content.Context
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The Amharic voice inside the app (eSpeak NG), because most phones have none. Works offline. */
object AmharicVoice {
    private const val DATA = "espeak-ng-data"
    private const val WORDS_PER_MINUTE = 160
    private const val WORD_GAP = 1
    private const val WAV_HEADER = 44
    private var rate = 0

    private external fun open(folder: String, wordsPerMinute: Int, wordGap: Int): Int
    private external fun speak(text: ByteArray): ShortArray?

    /** Only one thread at a time may call this; [Speaker] takes care of that. */
    fun write(context: Context, text: String, file: File) {
        if (rate == 0) start(context)
        val sound = speak((AmharicText.spoken(text) + "\u0000").encodeToByteArray())
            ?: throw IOException("The Amharic voice said nothing")
        file.writeBytes(wav(sound))
    }

    private fun start(context: Context) {
        System.loadLibrary("amharic")
        // The voice reads its data from real files, and an update of the app may bring newer ones.
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val folder = File(context.noBackupFilesDir, "$DATA-$version")
        if (!folder.exists()) {
            context.noBackupFilesDir.listFiles().orEmpty().filter { it.name.startsWith(DATA) }.forEach { it.deleteRecursively() }
            val partial = File(context.noBackupFilesDir, "$DATA-partial")
            copy(context, DATA, partial)
            if (!partial.renameTo(folder)) throw IOException("Could not unpack the Amharic voice")
        }
        rate = open(folder.path, WORDS_PER_MINUTE, WORD_GAP)
        if (rate == 0) throw IOException("The Amharic voice did not start")
    }

    private fun copy(context: Context, from: String, to: File) {
        val names = context.assets.list(from).orEmpty()
        if (names.isEmpty()) {
            context.assets.open(from).use { input -> to.outputStream().use(input::copyTo) }
        } else {
            to.mkdirs()
            names.forEach { copy(context, "$from/$it", File(to, it)) }
        }
    }

    private fun wav(sound: ShortArray): ByteArray {
        val size = sound.size * 2
        val bytes = ByteBuffer.allocate(WAV_HEADER + size).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".encodeToByteArray()).putInt(WAV_HEADER - 8 + size).put("WAVEfmt ".encodeToByteArray())
        bytes.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        bytes.put("data".encodeToByteArray()).putInt(size)
        bytes.asShortBuffer().put(sound)
        return bytes.array()
    }
}

/**
 * Turns written Amharic into sounds for eSpeak NG. The sixth form of a letter (ብ, ር …) is written
 * the same with and without its short vowel. eSpeak NG always says the vowel, which sounds like
 * spelling; here it is left out where Amharic syllables do not need it: ብርሃን is bɨrhan, not bɨrɨhan.
 */
internal object AmharicText {
    private const val FIRST = 'ሀ'
    private const val SIXTH = 5
    private val vowels = arrayOf("@", "u", "i", "a", "e", "y", "o", "wa")

    /** One for each row of eight letters in Unicode. An empty one is left to eSpeak NG. */
    private val consonants = (
        "h l h m s r s S k` k`w - - b v t tS h hw n n^ ? k kw h hw w ? z Z j d dd dZ g gw N t` tS` p` ts ts f p"
        ).split(' ')
    private val ending = Regex("^(?:[rlnm](?:t`?|d|k`?|g|b|p|s|z|S|ts|f|tS`?|dZ)|st)$")
    private val word = Regex("[ሀ-ፗ]+")
    private val number = Regex("[፩-፼]+")
    private val short = listOf(
        "እ.ኤ.አ" to "እንደ ኤሮፓ አቆጣጠር", "ዓ.ም" to "ዓመተ ምሕረት", "ዓ.ዓ" to "ዓመተ ዓለም",
        "ት/ቤት" to "ትምህርት ቤት", "መ/ቤት" to "መሥሪያ ቤት", "ቤ/ክ" to "ቤተ ክርስቲያን",
        "ወ/ሮ" to "ወይዘሮ", "ወ/ሪት" to "ወይዘሪት", "ዶ/ር" to "ዶክተር", "ፕ/ር" to "ፕሮፌሰር"
    )

    fun spoken(text: String): String {
        // Double brackets mean "these are sounds" to eSpeak NG, so the book's own must go.
        var words = text.replace('[', '(').replace(']', ')')
        for ((written, full) in short) words = words.replace("$written.", "$full ").replace(written, full)
        words = number.replace(words) { " ${value(it.value)} " }
        return word.replace(words) { match -> sounds(match.value)?.let { "[[$it]]" } ?: match.value }
    }

    private class Letter(val consonant: String, val vowel: String, val sixth: Boolean) {
        var silent = false
    }

    /** Null when the word has a letter that is not in the table. */
    fun sounds(word: String): String? {
        val letters = word.map { letter(it) ?: return null }
        val last = letters.lastIndex
        if (last > 0) {
            letters[last].silent = letters[last].sixth
            // From the end: a vowel can go when a vowel follows, and then the letter before keeps its own.
            var keep = false
            for (i in last - 1 downTo 1) {
                val next = letters[i + 1]
                val atEnd = i == last - 1 && next.silent && i > 0 && ending.matches(letters[i].consonant + next.consonant)
                letters[i].silent = letters[i].sixth && !keep && (!next.silent || atEnd)
                keep = letters[i].silent
            }
        }
        return letters.withIndex().joinToString("", "'") { (i, letter) ->
            when {
                !letter.silent -> letter.consonant + letter.vowel
                i == last && letter.consonant == "h" -> "x"
                else -> letter.consonant
            }
        }
    }

    private fun letter(char: Char): Letter? {
        val place = char - FIRST
        val consonant = consonants.getOrNull(place / 8)?.takeIf { it != "-" } ?: return null
        val form = place % 8
        val vowel = when {
            // ሀ, ሐ, ኀ, አ and ዐ are said with a, and ኧ is the one with @.
            form == 0 && (consonant == "?" || consonant == "h" && char != 'ኸ') -> "a"
            char == 'ኧ' -> "@"
            else -> vowels[form]
        }
        return Letter(consonant, vowel, form == SIXTH)
    }

    /** ፲፱፻፺ is 1990. */
    fun value(number: String): Long {
        var total = 0L
        var part = 0L
        for (sign in number) {
            val place = sign - '፩'
            when {
                place < 9 -> part += place + 1
                place < 18 -> part += (place - 8) * 10
                sign == '፻' -> part = part.coerceAtLeast(1) * 100
                else -> {
                    total = (total + part).coerceAtLeast(1) * 10_000
                    part = 0
                }
            }
        }
        return total + part
    }
}
