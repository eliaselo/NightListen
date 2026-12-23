package com.elajazz.nightlisten

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * A video that YouTube knows. [duration] is 0 for a live stream. When it has [videos], it is a
 * playlist instead, and [picture] is where its picture is.
 */
data class Hit(
    val url: String,
    val title: String,
    val author: String,
    val duration: Long,
    val about: String = "",
    val videos: Long? = null,
    val picture: String = ""
)

/** The search box of the Video tab. It stays as it was when the person comes back to it. */
class VideoSearch(private val scope: CoroutineScope) {
    /** True while the ideas or results cover the page. */
    var open by mutableStateOf(false)
    var text by mutableStateOf("")
        private set
    var ideas by mutableStateOf(emptyList<String>())
        private set
    var hits by mutableStateOf(emptyList<Hit>())
        private set
    var loading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    /** The words that [hits] belong to. */
    var asked by mutableStateOf("")
        private set
    val showsResults get() = asked.isNotEmpty() && text == asked

    /** Looks for playlists instead of videos. */
    var lists by mutableStateOf(false)
        private set
    private var next: Page? = null
    private var job: Job? = null

    fun type(new: String) {
        text = new
        open = true
        job?.cancel()
        loading = false
        val words = new.trim()
        if (words.isEmpty() || YouTubeLink.find(words) != null) {
            ideas = emptyList()
            return
        }
        job = scope.launch {
            delay(250)
            // Without ideas the search itself still works, so say nothing.
            ideas = quietly { ServiceList.YouTube.suggestionExtractor.suggestionList(words) }.orEmpty().take(8)
        }
    }

    fun clear() {
        type("")
        asked = ""
        hits = emptyList()
        problem = null
    }

    fun search(words: String) {
        val wanted = words.trim()
        if (wanted.isEmpty()) return
        text = wanted
        asked = wanted
        open = true
        hits = emptyList()
        next = null
        Store.edit { it.copy(searches = (listOf(wanted) + (it.searches - wanted)).take(MOST_REMEMBERED)) }
        load {
            val info = SearchInfo.getInfo(ServiceList.YouTube, handler(wanted))
            info.relatedItems to info.nextPage
        }
    }

    fun look(forLists: Boolean) {
        if (lists == forLists) return
        lists = forLists
        search(asked)
    }

    fun more() {
        val page = next ?: return
        if (loading || problem != null) return
        val wanted = asked
        load {
            val found = SearchInfo.getMoreItems(ServiceList.YouTube, handler(wanted), page)
            found.items to found.nextPage
        }
    }

    fun again() {
        if (hits.isEmpty()) search(asked) else {
            problem = null
            more()
        }
    }

    private fun handler(words: String) = ServiceList.YouTube.searchQHFactory
        .fromQuery(words, listOf(if (lists) YoutubeSearchQueryHandlerFactory.PLAYLISTS else YoutubeSearchQueryHandlerFactory.VIDEOS), "")

    private fun load(ask: () -> Pair<List<InfoItem>, Page?>) {
        job?.cancel()
        loading = true
        problem = null
        job = scope.launch {
            try {
                val (items, page) = withContext(Dispatchers.IO) { ask() }
                hits = (hits + items.mapNotNull(::hit)).distinctBy { it.url }
                next = page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NightListen", "Search failed", e)
                problem =
                    if (e is IOException) "YouTube did not answer. Check the internet and try again."
                    else "YouTube did not give any results. Try again in a while."
            }
            loading = false
        }
    }

    private suspend fun <T> quietly(ask: () -> T): T? = try {
        withContext(Dispatchers.IO) { ask() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val MOST_REMEMBERED = 8

        internal fun hit(item: InfoItem): Hit? = when (item) {
            is StreamInfoItem -> video(item)
            is PlaylistInfoItem -> YouTubeLink.findList(item.url)?.let {
                val count = item.streamCount.coerceAtLeast(0)
                val picture = item.thumbnails.maxByOrNull { image -> image.height }?.url.orEmpty()
                Hit(it, item.name, item.uploaderName.orEmpty(), 0, countText(count), count, picture)
            }
            else -> null
        }

        internal fun countText(count: Long) =
            if (count <= 0) "Playlist" else if (count == 1L) "Playlist, 1 video" else "Playlist, $count videos"

        private fun video(item: StreamInfoItem): Hit? {
            val url = YouTubeLink.find(item.url) ?: return null
            val live = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
            val about = listOfNotNull(
                item.viewCount.takeIf { it > 0 }?.let { "${short(it)} ${if (live) "watching" else "views"}" },
                item.textualUploadDate?.takeIf { it.isNotBlank() }
            ).joinToString()
            return Hit(url, item.name, item.uploaderName.orEmpty(), if (live) 0 else item.duration * 1000, about)
        }

        /** 1234567 becomes 1.2M. */
        internal fun short(count: Long): String {
            val (size, letter) = when {
                count >= 1_000_000_000 -> 1e9 to "B"
                count >= 1_000_000 -> 1e6 to "M"
                count >= 1_000 -> 1e3 to "K"
                else -> return count.toString()
            }
            val number = count / size
            return if (number < 10) "%.1f".format(Locale.US, kotlin.math.floor(number * 10) / 10).removeSuffix(".0") + letter
            else "${number.toLong()}$letter"
        }
    }
}
