package com.elajazz.nightlisten

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderTest {
    private fun song(id: String, album: String) = Song(id, "", id, "Choir", album, 1)

    private val music = listOf(song("1", "Dawn"), song("2", "Dawn"), song("3", "Lake"), song("4", "Rain"))

    private fun Saved.albums(from: List<Song> = music) = groups(from, View.Albums, "", this)

    @Test
    fun keepsTheOrderMadeByHand() {
        val hand = Hand.Groups(View.Albums)
        val saved = Saved().arranged(hand, listOf("rain", "dawn", "lake"))
        assertEquals(listOf("Dawn", "Lake", "Rain"), Saved().albums().map { it.name })
        assertEquals(listOf("Rain", "Dawn", "Lake"), saved.albums().map { it.name })
        // A new album comes last, wherever it is in the alphabet
        assertEquals(listOf("Rain", "Dawn", "Lake", "A new one"), saved.albums(music + song("5", "A new one")).map { it.name })
        // From A to Z again, without forgetting the own order
        val sorted = saved.copy(byHand = saved.byHand - View.Albums)
        assertEquals(listOf("Dawn", "Lake", "Rain"), sorted.albums().map { it.name })
        assertEquals(saved, sorted.copy(byHand = saved.byHand))
        assertEquals(Saved(), Saved().orderBack(saved, hand, listOf("dawn", "lake", "rain")))
    }

    @Test
    fun songsKeepTheirOrderInTheirAlbum() {
        val dawn = Saved().albums()[0]
        val saved = Saved().arranged(Hand.Songs(dawn), listOf("2", "1"))
        assertEquals(listOf("2", "1"), saved.albums()[0].songs.map { it.id })
        assertEquals(listOf("1", "2", "3", "4"), groups(music, View.Folders, "", saved)[0].songs.map { it.id })
    }

    @Test
    fun whatIsNotShownKeepsItsPlace() {
        assertEquals(listOf("c", "hidden", "a", "new"), reorder(listOf("a", "hidden", "c"), listOf("c", "a", "new")))
        assertEquals(listOf("b", "a"), reorder(emptyList(), listOf("b", "a")))
        // A song on a memory card that was taken out stays in the playlist
        val saved = Saved(playlists = mapOf("Night" to listOf("1", "gone", "2")))
        val group = groups(music, View.Playlists, "", saved)[0]
        val moved = saved.arranged(Hand.Songs(group), listOf("2", "1"))
        assertEquals(listOf("2", "gone", "1"), moved.playlists["Night"])
        assertEquals(saved, saved.orderBack(moved, Hand.Songs(group), listOf("1", "2")))
    }

    @Test
    fun playlistsAreMovedAndSorted() {
        val saved = Saved(playlists = mapOf("Sunday" to listOf("1"), "Night" to listOf("2"), "Work" to emptyList()))
        val hand = Hand.Groups(View.Playlists)
        val moved = saved.arranged(hand, listOf("Work", "Sunday", "Night"))
        assertEquals(listOf("Sunday", "Night", "Work"), saved.playlistNames)
        assertEquals(listOf("Work", "Sunday", "Night"), moved.playlistNames)
        assertEquals(listOf("Work", "Sunday", "Night"), Store.read(Store.write(moved)).playlistNames)
        assertEquals(listOf("Night", "Sunday", "Work"), moved.copy(byHand = emptySet()).playlistNames)
        // Taking it back keeps a song that was added in the meantime
        val later = moved.copy(playlists = moved.playlists + ("Night" to listOf("2", "3")))
        val back = saved.orderBack(later, hand, saved.playlistNames)
        assertEquals(listOf("Sunday", "Night", "Work"), back.playlistNames)
        assertEquals(listOf("2", "3"), back.playlists["Night"])
    }

    @Test
    fun oneButtonIsAlwaysThere() {
        val row = listOf(View.Albums) + (View.entries - View.Albums)
        val saved = Saved().arranged(Hand.Buttons, row.map { it.name }).copy(off = setOf(View.Songs))
        assertEquals(View.Albums, saved.shown.first())
        assertEquals(false, View.Songs in saved.shown)
        assertEquals(View.entries.toList(), Saved(off = View.entries.toSet()).shown)
    }

    @Test
    fun startsLikeBeforeAfterTheUpdate() {
        val old = JSONObject(Store.write(Saved(playlists = mapOf("Night" to listOf("1")))))
        listOf("buttons", "off", "looks", "byHand", "orders").forEach(old::remove)
        val saved = Store.read(old.toString())
        assertEquals(Saved(playlists = mapOf("Night" to listOf("1"))), saved)
        assertEquals(Look.Large, saved.look(View.Playlists))
        assertEquals(Look.Thumbnails, saved.look(View.Albums))
        // A button that this version doesn't know is left out, one that is new comes last
        val other = Store.read(old.put("buttons", org.json.JSONArray(listOf("Later", "Albums", "Songs"))).toString())
        assertEquals(listOf(View.Albums, View.Songs, View.Folders), other.buttons.take(3))
        assertEquals(View.entries.size, other.buttons.size)
    }
}
