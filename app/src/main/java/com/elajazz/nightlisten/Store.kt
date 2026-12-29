package com.elajazz.nightlisten

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A named A to B section. Times are in milliseconds, here and everywhere else. */
data class Part(val name: String, val a: Long, val b: Long)

/** A song, a video or a book. The [key] is its place in [Saved.recent] and [Saved.songs]. */
sealed interface Playable {
    val key: String
    val title: String
    val by: String
}

/** What the app remembers about one song. The heart is also kept for videos and books. */
data class SongNotes(
    val favourite: Boolean = false,
    val pitch: Int = 0,
    val speed: Float = 1f,
    val position: Long = 0,
    val parts: List<Part> = emptyList()
)

data class Video(
    val url: String,
    override val title: String,
    val author: String,
    val duration: Long,
    val position: Long = 0,
    val speed: Float = 1f
) : Playable {
    override val key get() = url
    override val by get() = author
}

/** Where the words are is up to [BookShelf]. [piece] is the place in the book, counted in pieces. */
data class Book(
    val id: String,
    override val title: String,
    val author: String,
    val pieces: Int,
    val piece: Int = 0,
    val speed: Float = 1f
) : Playable {
    override val key get() = Playback.bookKey(id)
    override val by get() = author
}

/** YouTube videos that play one after the other. [source] is the playlist they came from, if any. */
data class VideoQueue(val name: String = "", val source: String = "", val videos: List<Hit> = emptyList()) {
    fun indexOf(url: String?) = videos.indexOfFirst { it.url == url }
    operator fun contains(url: String?) = indexOf(url) >= 0

    /** Everything that comes after [url]. Nothing, when it is not in the queue. */
    fun after(url: String?) = indexOf(url).let { if (it < 0) emptyList() else videos.drop(it + 1) }
}

/** A YouTube playlist that was played before. */
data class VideoList(val url: String, val name: String, val author: String, val count: Long, val picture: String = "")

data class Queue(
    val ids: List<String> = emptyList(),
    val index: Int = 0,
    val position: Long = 0,
    val shuffle: Boolean = false,
    val repeatSong: Boolean = false
) {
    val repeatMode get() = if (repeatSong) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
}

data class Saved(
    val songs: Map<String, SongNotes> = emptyMap(),
    val playlists: Map<String, List<String>> = emptyMap(),
    val videos: List<Video> = emptyList(),
    val queue: Queue = Queue(),
    val equalizer: List<Int> = List(5) { 0 },
    val tipShown: Boolean = false,
    val bookTipShown: Boolean = false,
    val books: List<Book> = emptyList(),
    /** The last things searched for on YouTube, newest first. */
    val searches: List<String> = emptyList(),
    /** The [Narrator] or [NaturalVoice] for all books. Empty for the phone's own choice. */
    val voice: String = "",
    val videoQueue: VideoQueue = VideoQueue(),
    val lists: List<VideoList> = emptyList(),
    /** What was played last, newest first: ids of songs, addresses of videos and [Playback.bookKey]s. */
    val recent: List<String> = emptyList(),
    val lamp: Boolean = false,
    /** Where the listener last fell asleep, until they have carried on from there. */
    val mark: Mark? = null,
    /** Folders that are left out of the music, as in [Song.place]. */
    val hidden: List<String> = emptyList(),
    /** The row of buttons in Music, in the listener's order, and the ones that are switched off. */
    val buttons: List<View> = View.entries,
    val off: Set<View> = emptySet(),
    val looks: Map<View, Look> = emptyMap(),
    /** The lists that are in the listener's own order. The others go from A to Z. */
    val byHand: Set<View> = setOf(View.Playlists),
    /**
     * Own orders, by [Hand.name]. What is new is not in them. The songs in [playlists] are in their
     * order already, but the playlists are not: a map with another order counts as the same map.
     */
    val orders: Map<String, List<String>> = emptyMap()
) {
    /** The buttons to show. The first one is the list that Music opens with. */
    val shown get() = buttons.filter { it !in off }.ifEmpty { View.entries }

    fun look(view: View) = looks[view] ?: if (view == View.Playlists) Look.Large else Look.Thumbnails

    val playlistNames get() =
        if (View.Playlists in byHand) playlists.keys.toList().inOrder(orders[View.Playlists.name]) { it }
        else playlists.keys.sortedWith(NameOrder)

    fun notes(id: String?) = songs[id] ?: SongNotes()

    fun withNotes(id: String, change: (SongNotes) -> SongNotes) =
        copy(songs = songs + (id to change(notes(id))))

    fun withRecent(id: String) = copy(recent = (listOf(id) + (recent - id)).take(MOST_RECENT))

    fun withVideo(url: String, change: (Video) -> Video) =
        copy(videos = videos.map { if (it.url == url) change(it) else it })

    fun withBook(id: String, change: (Book) -> Book) =
        copy(books = books.map { if (it.id == id) change(it) else it })

    private companion object {
        const val MOST_RECENT = 20
    }
}

/** Keeps everything in one small file on the phone. Use it from the main thread only. */
object Store {
    var data by mutableStateOf(Saved())
        private set

    private const val TAG = "NightListen"
    private const val DELAY_MS = 1000L
    private val main = Handler(Looper.getMainLooper())
    private val disk = Executors.newSingleThreadExecutor()
    private var file: AtomicFile? = null
    private val write = Runnable {
        val now = data
        disk.execute { save(now) }
    }

    fun load(context: Context) {
        val source = AtomicFile(File(context.filesDir, "nightlisten.json"))
        file = source
        data = try {
            read(String(source.readFully()))
        } catch (_: IOException) {
            Saved() // First start
        } catch (e: JSONException) {
            Log.w(TAG, "Could not read the saved settings", e)
            Saved()
        }
    }

    fun edit(change: (Saved) -> Saved) {
        data = change(data)
        main.removeCallbacks(write)
        main.postDelayed(write, DELAY_MS)
    }

    private fun save(saved: Saved) {
        val target = file ?: return
        try {
            val stream = target.startWrite()
            try {
                stream.write(write(saved).toByteArray())
                target.finishWrite(stream)
            } catch (e: IOException) {
                target.failWrite(stream)
                throw e
            }
        } catch (e: IOException) {
            Log.w(TAG, "Could not save the settings", e)
        }
    }

    internal fun write(saved: Saved): String = JSONObject()
        .put("songs", JSONObject().also { all ->
            saved.songs.filterValues { it != SongNotes() }.forEach { (id, n) ->
                all.put(id, JSONObject()
                    .put("favourite", n.favourite)
                    .put("pitch", n.pitch)
                    .put("speed", n.speed.toDouble())
                    .put("position", n.position)
                    .put("parts", JSONArray(n.parts.map {
                        JSONObject().put("name", it.name).put("a", it.a).put("b", it.b)
                    })))
            }
        })
        .put("playlists", JSONArray(saved.playlists.map { (name, ids) ->
            JSONObject().put("name", name).put("ids", JSONArray(ids))
        }))
        .put("videos", JSONArray(saved.videos.map {
            JSONObject().put("url", it.url).put("title", it.title).put("author", it.author)
                .put("duration", it.duration).put("position", it.position)
                .put("speed", it.speed.toDouble())
        }))
        .put("queue", JSONObject().put("ids", JSONArray(saved.queue.ids))
            .put("index", saved.queue.index).put("position", saved.queue.position)
            .put("shuffle", saved.queue.shuffle).put("repeatSong", saved.queue.repeatSong))
        .put("equalizer", JSONArray(saved.equalizer))
        .put("tipShown", saved.tipShown)
        .put("bookTipShown", saved.bookTipShown)
        .put("books", JSONArray(saved.books.map {
            JSONObject().put("id", it.id).put("title", it.title).put("author", it.author)
                .put("pieces", it.pieces).put("piece", it.piece).put("speed", it.speed.toDouble())
        }))
        .put("searches", JSONArray(saved.searches))
        .put("voice", saved.voice)
        .put("videoQueue", JSONObject().put("name", saved.videoQueue.name).put("source", saved.videoQueue.source)
            .put("videos", JSONArray(saved.videoQueue.videos.map {
                JSONObject().put("url", it.url).put("title", it.title).put("author", it.author)
                    .put("duration", it.duration)
            })))
        .put("lists", JSONArray(saved.lists.map {
            JSONObject().put("url", it.url).put("name", it.name).put("author", it.author)
                .put("count", it.count).put("picture", it.picture)
        }))
        .put("recent", JSONArray(saved.recent))
        .put("lamp", saved.lamp)
        .put("mark", saved.mark?.let {
            JSONObject().put("id", it.id).put("position", it.position).put("at", it.at).put("shown", it.shown)
        })
        .put("hidden", JSONArray(saved.hidden))
        .put("buttons", JSONArray(saved.buttons.map { it.name }))
        .put("off", JSONArray(saved.off.map { it.name }))
        .put("looks", JSONObject().also { all -> saved.looks.forEach { (view, look) -> all.put(view.name, look.name) } })
        .put("byHand", JSONArray(saved.byHand.map { it.name }))
        .put("orders", JSONObject().also { all -> saved.orders.forEach { (name, keys) -> all.put(name, JSONArray(keys)) } })
        .toString()

    internal fun read(text: String): Saved {
        val json = JSONObject(text)
        val songs = json.getJSONObject("songs")
        val queue = json.getJSONObject("queue")
        return Saved(
            songs = songs.keys().asSequence().associateWith { id ->
                val n = songs.getJSONObject(id)
                SongNotes(
                    n.getBoolean("favourite"),
                    n.getInt("pitch"),
                    n.getDouble("speed").toFloat(),
                    n.getLong("position"),
                    n.getJSONArray("parts").objects().map {
                        Part(it.getString("name"), it.getLong("a"), it.getLong("b"))
                    }
                )
            },
            playlists = json.getJSONArray("playlists").objects()
                .associate { it.getString("name") to it.getJSONArray("ids").strings() },
            videos = json.getJSONArray("videos").objects().map {
                Video(
                    it.getString("url"), it.getString("title"), it.getString("author"),
                    it.getLong("duration"), it.getLong("position"),
                    it.getDouble("speed").toFloat()
                )
            },
            queue = Queue(
                queue.getJSONArray("ids").strings(),
                queue.getInt("index"),
                queue.getLong("position"),
                queue.getBoolean("shuffle"),
                queue.getBoolean("repeatSong")
            ),
            equalizer = json.getJSONArray("equalizer").let { a -> List(a.length(), a::getInt) },
            tipShown = json.getBoolean("tipShown"),
            bookTipShown = json.optBoolean("bookTipShown"),
            // Not there in files from before 0.3.0
            books = json.optJSONArray("books")?.objects().orEmpty().map {
                Book(
                    it.getString("id"), it.getString("title"), it.getString("author"),
                    it.getInt("pieces"), it.getInt("piece"), it.getDouble("speed").toFloat()
                )
            },
            searches = json.optJSONArray("searches")?.strings().orEmpty(),
            // Not there in files from before 0.5.0
            voice = json.optString("voice"),
            videoQueue = json.optJSONObject("videoQueue")?.let { q ->
                VideoQueue(q.getString("name"), q.getString("source"), q.getJSONArray("videos").objects().map {
                    Hit(it.getString("url"), it.getString("title"), it.getString("author"), it.getLong("duration"))
                })
            } ?: VideoQueue(),
            lists = json.optJSONArray("lists")?.objects().orEmpty().map {
                VideoList(
                    it.getString("url"), it.getString("name"), it.getString("author"),
                    it.getLong("count"), it.getString("picture")
                )
            },
            // Not there in files from before 0.6.0
            recent = json.optJSONArray("recent")?.strings().orEmpty(),
            // Not there in files from before 0.7.0
            lamp = json.optBoolean("lamp"),
            mark = json.optJSONObject("mark")?.let {
                Mark(it.getString("id"), it.getLong("position"), it.getLong("at"), it.getBoolean("shown"))
            },
            // Not there in files from before 0.7.1
            hidden = json.optJSONArray("hidden")?.strings().orEmpty(),
            // Not there in files from before 0.8.0
            buttons = (json.optJSONArray("buttons")?.views().orEmpty() + View.entries).distinct(),
            off = json.optJSONArray("off")?.views().orEmpty().toSet(),
            looks = json.optJSONObject("looks")?.let { all ->
                View.entries.mapNotNull { view ->
                    Look.entries.find { it.name == all.optString(view.name) }?.let { view to it }
                }.toMap()
            }.orEmpty(),
            byHand = json.optJSONArray("byHand")?.views()?.toSet() ?: Saved().byHand,
            orders = json.optJSONObject("orders")?.let { all ->
                all.keys().asSequence().associateWith { all.getJSONArray(it).strings() }
            }.orEmpty()
        )
    }

    private fun JSONArray.objects() = List(length(), ::getJSONObject)
    private fun JSONArray.strings() = List(length(), ::getString)
    private fun JSONArray.views() = strings().mapNotNull { name -> View.entries.find { it.name == name } }
}
