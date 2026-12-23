package com.elajazz.nightlisten

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest {
    private val video = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val list = "https://www.youtube.com/playlist?list=PLabc_123-XYZ"

    @Test
    fun findsThePlaylistInEveryKindOfLink() {
        listOf(
            list, "Listen: $list&si=abc", "https://m.youtube.com/playlist?si=x&list=PLabc_123-XYZ",
            "$video&list=PLabc_123-XYZ&index=2", "https://youtu.be/dQw4w9WgXcQ?list=PLabc_123-XYZ",
            "https://music.youtube.com/playlist?list=PLabc_123-XYZ"
        ).forEach { assertEquals(it, list, YouTubeLink.findList(it)) }
        assertEquals("$video&list=RDdQw4w9WgXcQ", YouTubeLink.findList("https://youtu.be/dQw4w9WgXcQ?list=RDdQw4w9WgXcQ"))
        listOf(video, "", "list=PLabc", "https://example.com/playlist?list=PLabc", "songs").forEach {
            assertNull(it, YouTubeLink.findList(it))
        }
        assertTrue(YouTubeLink.isPersonal(YouTubeLink.findList("https://www.youtube.com/playlist?list=WL")!!))
    }

    @Test
    fun knowsWhatComesNext() {
        val videos = listOf("a", "b", "c").map { Hit(it, it, "", 1) }
        val queue = VideoQueue("", "", videos)
        assertEquals(videos.drop(2), queue.after("b"))
        assertEquals(emptyList<Hit>(), queue.after("c"))
        assertEquals(emptyList<Hit>(), queue.after("x"))
        assertEquals(emptyList<Hit>(), queue.after(null))
        assertTrue("a" in queue && "x" !in queue)
    }

    /** A buzz with many overtones, as a voice has, with quiet between the words. */
    private fun voice(hertz: Double, rate: Int) = ShortArray(rate * 2) { i ->
        val time = i / rate.toDouble()
        val loud = if (time % 0.5 < 0.35) 1.0 else 0.0
        ((1..8).sumOf { sin(2 * PI * hertz * it * time) * if (it == 3) 1.5 else 1.0 / it } * loud * 4000).toInt().toShort()
    }

    @Test
    fun hearsHowHighAVoiceIs() {
        for (rate in listOf(16_000, 22_050, 24_000)) for (hertz in listOf(95.0, 120.0, 190.0, 225.0)) {
            assertEquals(hertz, Narrator.pitch(voice(hertz, rate), rate)!!, hertz * 0.03)
        }
        assertNull(Narrator.pitch(ShortArray(16_000), 16_000))
    }
}
