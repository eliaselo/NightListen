package com.elajazz.nightlisten

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightListenTest {
    private val watch = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    @Test
    fun findsTheVideoInEveryKindOfLink() {
        listOf(
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ&t=5s",
            "youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ?feature=share",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "Sunday sermon https://youtu.be/dQw4w9WgXcQ"
        ).forEach { assertEquals(it, watch, YouTubeLink.find(it)) }
    }

    @Test
    fun rejectsOtherText() {
        listOf("", "hello", "https://example.com/watch?v=dQw4w9WgXcQ", "https://notyoutube.com/watch?v=dQw4w9WgXcQ")
            .forEach { assertNull(it, YouTubeLink.find(it)) }
    }

    @Test
    fun writesByteRanges() {
        assertEquals("100-149", YouTubeData.byteRange(100, 50))
        assertEquals("100-", YouTubeData.byteRange(100, C.LENGTH_UNSET.toLong()))
        assertNull(YouTubeData.byteRange(0, C.LENGTH_UNSET.toLong()))
    }

    @Test
    fun writesTimes() {
        assertEquals("1:05", clock(65_000))
        assertEquals("1:01:05", clock(3_665_000))
    }

    @Test
    fun writesPitchAndSpeed() {
        assertEquals("Pitch +2, 1.25×", changesText(SongNotes(pitch = 2, speed = 1.25f)))
        assertEquals("Pitch −3", changesText(SongNotes(pitch = -3)))
        assertEquals("", changesText(SongNotes()))
        assertEquals("2×", speedText(2f))
    }

    @Test
    fun keepsEverythingThatWasSaved() {
        val saved = Saved(
            songs = mapOf("/Music/a \"b\".mp3" to SongNotes(true, -2, 0.85f, 754_000, listOf(Part("ጸሎት", 1, 2)))),
            playlists = mapOf("Sunday" to listOf("x", "y"), "Empty" to emptyList()),
            videos = listOf(Video(watch, "Title", "Author", 5, 3, 1.5f)),
            queue = Queue(listOf("x", "y"), 1, 42, shuffle = true, repeatSong = true),
            equalizer = listOf(3, 1, -1, 2, 3),
            tipShown = true,
            bookTipShown = true,
            voice = "engine|en-us-x",
            videoQueue = VideoQueue("Worship", "list", listOf(Hit(watch, "One", "Choir", 7), Hit("u2", "Two", "", 0))),
            lists = listOf(VideoList("list", "Worship", "Choir", 24, "picture")),
            hidden = listOf("/storage/emulated/0/Recordings", ADDED_SONGS),
            buttons = listOf(View.Albums) + (View.entries - View.Albums),
            off = setOf(View.Parts, View.Artists),
            looks = mapOf(View.Albums to Look.Small, View.Playlists to Look.Thumbnails),
            byHand = setOf(View.Albums),
            orders = mapOf("Albums" to listOf("b", "a"), "Albums b" to listOf("/2", "/1"))
        )
        assertEquals(saved, Store.read(Store.write(saved)))
        assertEquals(Saved(), Store.read(Store.write(Saved())))
    }

    @Test
    fun resumesOnlyLongRecordings() {
        val hour = 3_600_000L
        assertEquals(754_000, Playback.resumeAt(754_000, hour))
        assertEquals(0, Playback.resumeAt(60_000, 200_000))
        assertEquals(0, Playback.resumeAt(hour - 1000, hour))
        assertEquals(0, Playback.resumeAt(1000, hour))
        assertEquals(0, Playback.resumeAt(1000, 0))
    }

    @Test
    fun showsTheSecondsAroundAandB() {
        assertEquals(7_000L..23_000L, closeUp(Loop("x", 10_000, 20_000), 0, 60_000))
        assertEquals(0L..30_000L, closeUp(Loop("x", 0, null), 0, 30_000).let { it.first..maxOf(it.last, 30_000) })
        assertEquals(5_000L..45_000L, closeUp(Loop("x", 10_000, null), 40_000, 60_000))
    }

    /** Each band must change its own part of the sound by the chosen amount, and little else. */
    @Test
    fun equalizerBandsDoWhatTheySay() {
        val rate = 48_000.0
        fun decibels(filter: Biquad, hertz: Double): Double {
            val state = DoubleArray(2)
            var peak = 0.0
            for (i in 0 until 96_000) {
                val y = filter.run(sin(2 * PI * hertz * i / rate), state, 0)
                if (i > 48_000) peak = max(peak, abs(y))
            }
            return 20 * log10(peak)
        }
        for (gain in listOf(-8.0, 6.0)) {
            val low = Biquad.of(0, gain, rate)
            assertEquals(gain, decibels(low, 20.0), 0.5)
            assertEquals(gain / 2, decibels(low, 80.0), 0.2)
            assertEquals(0.0, decibels(low, 2000.0), 0.2)
            for (band in 1..3) {
                val hill = Biquad.of(band, gain, rate)
                val middle = EqualizerProcessor.BANDS[band].toDouble()
                assertEquals(gain, decibels(hill, middle), 0.1)
                assertEquals(0.0, decibels(hill, middle / 12), 0.5)
            }
            val high = Biquad.of(4, gain, rate)
            assertEquals(gain, decibels(high, 22_000.0), 0.5)
            assertEquals(gain / 2, decibels(high, 10_000.0), 0.2)
            assertEquals(0.0, decibels(high, 500.0), 0.2)
        }
    }

    /** A boost on a song that is already as loud as it can be must not distort. */
    @Test
    fun loudSongsStayBelowTheTop() {
        val processor = EqualizerProcessor()
        processor.gains = listOf(6, 4, 0, 0, 0)
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val input = ByteBuffer.allocateDirect(44_100 * 4).order(ByteOrder.nativeOrder())
        repeat(44_100) { i ->
            val x = (sin(2 * PI * 60 * i / 44_100) * 32_767).toInt().toShort()
            input.putShort(x).putShort(x)
        }
        input.flip()
        processor.queueInput(input)
        val output = processor.output
        assertEquals(44_100 * 4, output.remaining())
        var peak = 0
        while (output.hasRemaining()) peak = max(peak, abs(output.short.toInt()))
        assertTrue("$peak", peak in 25_000..32_200)
    }

    @Test
    fun groupsTheSongs() {
        fun song(id: String, artist: String) =
            Song(id, "", "Title $id", artist, "Album", 1000)
        val songs = listOf(song("1", "b"), song("2", "A"), song("3", "b"))
        val saved = Saved(
            songs = mapOf("3" to SongNotes(favourite = true)),
            playlists = mapOf("Mine" to listOf("3", "gone", "1"))
        )
        fun names(view: View, search: String = "") =
            groups(songs, view, search, saved).map { g -> g.name to g.songs.map { it.id } }
        assertEquals(listOf(null to listOf("1", "2", "3")), names(View.Songs))
        assertEquals(listOf(null to listOf("2")), names(View.Songs, " title 2"))
        assertEquals(listOf(null to listOf("3")), names(View.Favourites))
        assertEquals(listOf("A" to listOf("2"), "b" to listOf("1", "3")), names(View.Artists))
        assertEquals(listOf("Mine" to listOf("3", "1")), names(View.Playlists))
    }

    private fun file(path: String, title: String, artist: String = "a", album: String = "x") =
        Song(path, "", title, artist, album, 60_000)

    private val phone = "/storage/emulated/0"
    private val library = listOf(
        file("$phone/Music/Worship/1.mp3", "Hold On", "Selam", "Morning"),
        file("/storage/1A2B-3C4D/Music/Worship/1.mp3", "Come Near", "SELAM", "Still"),
        file("$phone/Download/Sunday/a.mp3", "Part 10"),
        file("$phone/Download/Sunday/b.mp3", "Part 2"),
        file("$phone/top.mp3", "Top"),
        Song("/data/app/songs/z.mp3", "", "Rain", "b", "x", 60_000, added = true)
    ).sortedWith(compareBy(NameOrder) { it.title })

    @Test
    fun keepsFoldersWithTheSameNameApart() {
        val all = groups(library, View.Folders, "", Saved())
        assertEquals(
            listOf(
                "Added songs" to "Copied into NightListen", "Phone" to "Not in a folder",
                "Sunday" to "Phone, Download", "Worship" to "Phone, Music", "Worship" to "SD card, Music"
            ),
            all.map { it.name to it.about }
        )
        assertEquals(all.size, all.map { it.key }.toSet().size)
        assertEquals(listOf("Part 2", "Part 10"), all[2].songs.map { it.title })
        assertEquals("2 songs, 2 min", all[2].length)
    }

    @Test
    fun findsFolders() {
        fun found(words: String) = groups(library, View.Folders, words, Saved()).map { it.name }
        assertEquals(listOf("Worship", "Worship"), found(" worSHIP"))
        assertEquals(listOf("Sunday"), found("download"))
        assertEquals(emptyList<String>(), found("nothing"))
    }

    @Test
    fun putsArtistsTogetherWhateverTheCapitals() {
        val selam = groups(library, View.Artists, "", Saved()).single { it.key == "selam" }
        assertEquals(2, selam.songs.size)
        assertEquals("2 albums", selam.about)
        assertEquals("Several artists", groups(library, View.Albums, "", Saved()).single { it.name == "x" }.about)
    }

    @Test
    fun leavesOutHiddenFolders() {
        val left = visible(library, listOf("$phone/Music/Worship", ADDED_SONGS)).map { it.title }
        assertEquals(listOf("Come Near", "Part 2", "Part 10", "Top"), left)
    }

    @Test
    fun ordersNamesAsPeopleCount() {
        val right = listOf("1 a", "2", "02 b", "10", "part 1", "Part 2", "part 2b", "Part 10", "ጸሎት 2", "ጸሎት 10")
        assertEquals(right, right.reversed().sortedWith(NameOrder))
        assertEquals("1 min", lengthText(5_000))
        assertEquals("1 h", lengthText(3_600_000))
        assertEquals("7 h 30 min", lengthText(27_000_000))
    }

    @Test
    fun readsWhatOlderVersionsSaved() {
        val old = org.json.JSONObject(Store.write(Saved(playlists = mapOf("Sunday" to listOf("x")))))
        old.remove("hidden")
        assertEquals(mapOf("Sunday" to listOf("x")), Store.read(old.toString()).playlists)
    }
}
