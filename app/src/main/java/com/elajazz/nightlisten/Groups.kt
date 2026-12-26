package com.elajazz.nightlisten

/** How [MusicPage] shows the music. The most used ones come first. */
enum class View(val label: String) {
    Songs("Songs"), Folders("Folders"), Artists("Artists"), Albums("Albums"),
    Playlists("Playlists"), Favourites("Favourites"), Parts("A-B")
}

/**
 * Songs that belong together: a folder, an artist, an album or a playlist. The list without a
 * heading is one group with no name. The [key] tells apart two folders with the same name.
 */
data class Group(
    val name: String?,
    val songs: List<Song>,
    val view: View = View.Songs,
    val key: String = "",
    /** Where a folder is, whose album it is, or which album an artist has. */
    val about: String = ""
) {
    val length get() = "${countText(songs.size)}, ${lengthText(songs.sumOf { it.duration })}"
}

internal fun groups(songs: List<Song>, view: View, search: String, saved: Saved): List<Group> {
    val words = search.trim().lowercase()
    val found = songs.filter { "${it.title} ${it.artist} ${it.album}".lowercase().contains(words) }
    fun by(key: (Song) -> String, about: (List<Song>) -> String) =
        found.groupBy { key(it).lowercase() }
            .map { (key, all) -> Group(key(all[0]), all, view, key, about(all)) }
            .sortedWith(compareBy(NameOrder) { it.name.orEmpty() })
    return when (view) {
        View.Songs -> listOf(Group(null, found))
        View.Favourites -> listOf(Group(null, found.filter { saved.notes(it.id).favourite }))
        View.Parts -> listOf(Group(null, found.filter { saved.notes(it.id).parts.isNotEmpty() }))
        View.Artists -> by({ it.artist }) { all ->
            val albums = all.distinctBy { it.album.lowercase() }
            albums.singleOrNull()?.album ?: "${albums.size} albums"
        }
        View.Albums -> by({ it.album }) { all ->
            all.distinctBy { it.artist.lowercase() }.singleOrNull()?.artist ?: "Several artists"
        }
        View.Folders -> folders(songs).filter { words in it.name.orEmpty().lowercase() || words in inside(it.key) }
        View.Playlists -> {
            val byId = found.associateBy { it.id }
            saved.playlists.map { (name, ids) -> Group(name, ids.mapNotNull(byId::get), view, name) }
        }
    }
}

private fun folders(songs: List<Song>) = songs.groupBy { it.place }
    .map { (place, all) -> Group(folderName(place), all, View.Folders, place, folderAbout(place)) }
    .sortedWith(compareBy<Group, String>(NameOrder) { it.name.orEmpty() }.thenBy(NameOrder) { it.about })

/** The [Song.place] of the songs that were copied into the app. */
const val ADDED_SONGS = "added"

private val PHONE = Regex("^/storage/emulated/\\d+")
private val CARD = Regex("^/storage/[^/]+")

/** The memory that [place] is in, and the folders from there. */
private fun parts(place: String): Pair<String, List<String>> {
    val phone = PHONE.find(place)
    val root = phone ?: CARD.find(place)
    val memory = if (phone != null) "Phone" else if (root != null) "SD card" else ""
    return memory to place.drop(root?.value?.length ?: 0).split('/').filter { it.isNotEmpty() }
}

internal fun folderName(place: String): String {
    if (place == ADDED_SONGS) return "Added songs"
    val (memory, folders) = parts(place)
    return folders.lastOrNull() ?: memory.ifEmpty { "Other songs" }
}

internal fun folderAbout(place: String): String {
    if (place == ADDED_SONGS) return "Copied into NightListen"
    val (memory, folders) = parts(place)
    if (folders.isEmpty()) return "Not in a folder"
    return (listOf(memory) + folders.dropLast(1)).filter { it.isNotEmpty() }.joinToString()
}

/** The folders around [place]. Without the word "Phone", which would be found for nearly all. */
private fun inside(place: String) =
    if (place == ADDED_SONGS) "" else parts(place).second.dropLast(1).joinToString().lowercase()

/** "7 h 30 min" */
internal fun lengthText(ms: Long): String {
    val minutes = ((ms + 30_000) / 60_000).coerceAtLeast(1)
    val hours = minutes / 60
    return listOfNotNull(
        "$hours h".takeIf { hours > 0 },
        "${minutes % 60} min".takeIf { hours == 0L || minutes % 60 > 0 }
    ).joinToString(" ")
}

/** Names as people count: Part 2 comes before Part 10. Capital letters make no difference. */
internal object NameOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i] in '0'..'9' && b[j] in '0'..'9') {
                val one = number(a, i)
                val two = number(b, j)
                i += one.length
                j += two.length
                val x = one.trimStart('0')
                val y = two.trimStart('0')
                val order = if (x.length != y.length) x.length - y.length else x.compareTo(y)
                if (order != 0) return order
            } else {
                val order = a[i++].lowercaseChar().compareTo(b[j++].lowercaseChar())
                if (order != 0) return order
            }
        }
        return (a.length - i) - (b.length - j)
    }

    private fun number(text: String, from: Int): String {
        var end = from
        while (end < text.length && text[end] in '0'..'9') end++
        return text.substring(from, end)
    }
}

/** The songs without those in folders the listener has hidden. */
internal fun visible(songs: List<Song>, hidden: List<String>) =
    if (hidden.isEmpty()) songs else songs.filter { it.place !in hidden }

/** What plays with [song] when it was not started from a list: everything, or else its own folder. */
internal fun songsAround(song: Song): List<Song> {
    val shown = visible(Library.songs, Store.data.hidden)
    return if (song in shown) shown else Library.songs.filter { it.place == song.place }
}
