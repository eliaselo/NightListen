package com.elajazz.nightlisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTest {
    /** What 0.5.0 wrote on a phone. The update must open it with everything still there. */
    private val older = """
        {"songs":{"41":{"favourite":true,"pitch":0,"speed":1.25,"position":900000,
          "parts":[{"name":"Second verse","a":48000,"b":72000}]}},
         "playlists":[{"name":"Sleep","ids":["41","42"]}],
         "videos":[{"url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"Worship","author":"Church",
          "duration":3130000,"position":1240000,"speed":1}],
         "queue":{"ids":["41","42"],"index":1,"position":5000,"shuffle":true,"repeatSong":false},
         "equalizer":[0,0,0,0,0],"tipShown":true,"bookTipShown":true,
         "books":[{"id":"b1","title":"Psalms","author":"King James","pieces":120,"piece":40,"speed":1}],
         "searches":["choir"],"voice":"engine|voice",
         "videoQueue":{"name":"Evening","source":"","videos":[{"url":"u","title":"t","author":"a","duration":1}]},
         "lists":[{"url":"l","name":"Evening","author":"Choir","count":12,"picture":""}]}
    """

    @Test
    fun opensWhatTheOlderVersionSaved() {
        val saved = Store.read(older)
        val notes = saved.songs.getValue("41")
        assertTrue(notes.favourite)
        assertEquals(1.25f, notes.speed)
        assertEquals(listOf(Part("Second verse", 48_000, 72_000)), notes.parts)
        assertEquals(mapOf("Sleep" to listOf("41", "42")), saved.playlists)
        assertEquals(1_240_000L, saved.videos.single().position)
        assertEquals(Queue(listOf("41", "42"), 1, 5000, shuffle = true), saved.queue)
        assertEquals(40, saved.books.single().piece)
        assertEquals("engine|voice", saved.voice)
        assertEquals("Evening", saved.lists.single().name)
        assertEquals(1, saved.videoQueue.videos.size)
        assertEquals(emptyList<String>(), saved.recent)
        assertEquals(saved, Store.read(Store.write(saved)))
    }

    @Test
    fun remembersWhatWasPlayedLast() {
        val saved = Saved().withRecent("a").withRecent("b").withRecent("a")
        assertEquals(listOf("a", "b"), saved.recent)
        assertEquals(saved.recent, Store.read(Store.write(saved)).recent)
        assertEquals(20, (1..30).fold(Saved()) { all, it -> all.withRecent("$it") }.recent.size)
    }

    @Test
    fun fillsTheTilesInPairsWithoutRepeating() {
        val books = List(3) { Book("b$it", "Book $it", "", 10, 0, 1f) }
        val saved = Saved(books = books, recent = listOf(books[2].key, "gone", books[0].key))
        val find = { key: String -> books.find { it.key == key } }
        assertEquals(listOf(books[2], books[0]), tiles(saved, emptyList(), emptyList(), find))
        assertEquals(listOf(books[2], books[1]), tiles(saved, emptyList(), listOf(books[0]), find))
    }

    @Test
    fun writesTheGreetingAndTheTimeLeft() {
        assertEquals(listOf("Good night", "Good morning", "Good afternoon", "Good evening"), listOf(2, 8, 14, 21).map(::greeting))
        assertEquals(listOf("1 min left", "3 min left", "1 h left", "1 h 59 min left"),
            listOf(1_000L, 167_000L, 3_600_000L, 7_140_000L).map(::minutesLeft))
        assertEquals("1×", timesText(1f))
    }

    @Test
    fun neighbouringSongsGetDifferentColours() {
        val tints = (1000..1059).map { Covers.tint("$it") }
        assertEquals(6, tints.distinct().size)
        assertTrue(tints.zipWithNext().count { (a, b) -> a == b } < 20)
        assertNotEquals(tints[0], tints.first { it != tints[0] })
    }
}
