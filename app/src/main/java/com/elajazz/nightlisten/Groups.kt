package com.elajazz.nightlisten

/** How [MusicPage] shows the music. The most used ones come first. */
enum class View(val label: String) {
    Songs("Songs"), Folders("Folders"), Artists("Artists"), Albums("Albums"),
    Playlists("Playlists"), Favourites("Favourites"), Parts("A-B")
}

/** How big the pictures in a list are, and how many are next to each other. */
enum class Look(val label: String, val across: Int, val icon: Int) {
    Large("Large icons", 2, R.drawable.ic_large_icons),
    Small("Small icons", 3, R.drawable.ic_small_icons),
    Thumbnails("Thumbnails", 1, R.drawable.ic_thumbnails)
}

/** Something that can be put in order by hand. */
sealed interface Hand {
    /** For [Saved.orders]. */
    val name: String

    data object Buttons : Hand {
        override val name get() = ""
    }

    /** The folders, artists, albums or playlists. */
    data class Groups(val view: View) : Hand {
        override val name get() = view.name
    }

    /** The songs in one of them. */
    data class Songs(val group: Group) : Hand {
        override val name get() = songsName(group.view, group.key)
    }
}

private fun songsName(view: View, key: String) = "${view.name} $key"

/** These things in the order of [keys]. New ones, which are not in there, come after them. */
internal fun <T> List<T>.inOrder(keys: List<String>?, key: (T) -> String): List<T> {
    if (keys == null) return this
    val places = keys.withIndex().associate { (i, it) -> it to i }
    return sortedBy { places[key(it)] ?: Int.MAX_VALUE }
}

/**
 * [all] after the ones that were on the screen were put in the order of [moved]. The others, such as
 * hidden folders and songs on a memory card that is not in the phone, keep their places.
 */
internal fun reorder(all: List<String>, moved: List<String>): List<String> {
    val places = moved.toSet()
    val next = moved.distinct().iterator()
    return (all.distinct() + (places - all.toSet())).map { if (it in places) next.next() else it }
}

/** What to remember after [hand] was put in the order of [keys]. */
internal fun Saved.arranged(hand: Hand, keys: List<String>): Saved = when (hand) {
    Hand.Buttons -> copy(buttons = keys.map(View::valueOf))
    is Hand.Groups -> copy(
        orders = orders + (hand.name to reorder(orders[hand.name].orEmpty(), keys)), byHand = byHand + hand.view
    )
    is Hand.Songs -> {
        val list = hand.group.key
        if (hand.group.view != View.Playlists) {
            copy(orders = orders + (hand.name to reorder(orders[hand.name].orEmpty(), keys)))
        } else if (list in playlists) {
            val ids = playlists.getValue(list)
            copy(playlists = playlists + (list to reorder(ids, keys.filter { it in ids })))
        } else this
    }
}

/** [now] with the orders and buttons as they were in this one, [keys] being the order of [hand] then. */
internal fun Saved.orderBack(now: Saved, hand: Hand, keys: List<String>): Saved =
    (if (hand is Hand.Songs) now.arranged(hand, keys) else now)
        .copy(buttons = buttons, off = off, byHand = byHand, orders = orders)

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
    val all = found(songs, view, search, saved)
    if (view == View.Playlists) return all
    val own = if (view in saved.byHand) all.inOrder(saved.orders[view.name]) { it.key } else all
    return own.map { group ->
        val order = saved.orders[songsName(view, group.key)]
        if (order == null) group else group.copy(songs = group.songs.inOrder(order) { it.id })
    }
}

private fun found(songs: List<Song>, view: View, search: String, saved: Saved): List<Group> {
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
            saved.playlistNames.map { name ->
                Group(name, saved.playlists.getValue(name).mapNotNull(byId::get), view, name)
            }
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
