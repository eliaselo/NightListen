package com.elajazz.nightlisten

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Reads YouTube playlists, and holds the one that covers the Video tab. */
class VideoLists(private val scope: CoroutineScope) {
    /** The playlist on the screen. */
    var shown by mutableStateOf<VideoList?>(null)
        private set
    var hits by mutableStateOf(emptyList<Hit>())
        private set
    var loading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    /** Shows a playlist. [onPage] gets all the videos known so far, each time there are more. */
    fun show(list: VideoList, onPage: (List<Hit>) -> Unit) {
        shown = list
        hits = emptyList()
        problem = null
        loading = true
        job?.cancel()
        job = scope.launch {
            problem = read(list.url) { about, found ->
                shown = shown?.let { about }
                hits = found
                onPage(found)
            }
            loading = false
        }
    }

    /** The videos that are still being read keep coming, for the queue. */
    fun close() {
        shown = null
    }

    companion object {
        /** Enough for days of listening. A mix would go on for ever. */
        private const val MOST = 1000
        private const val MOST_OF_MIX = 100

        /** Reads page after page. The answer is what went wrong, or null. */
        suspend fun read(url: String, onPage: (VideoList, List<Hit>) -> Unit): String? {
            if (YouTubeLink.isPersonal(url)) return PRIVATE
            var hits = emptyList<Hit>()
            return try {
                val info = withContext(Dispatchers.IO) { PlaylistInfo.getInfo(ServiceList.YouTube, url) }
                val picture = info.thumbnails.maxByOrNull { it.height }?.url.orEmpty()
                val most = if ("&list=RD" in url) MOST_OF_MIX else MOST
                var items: List<StreamInfoItem> = info.relatedItems
                var next: Page? = info.nextPage
                while (true) {
                    val before = hits.size
                    hits = (hits + items.mapNotNull(VideoSearch::hit)).distinctBy { it.url }
                    val count = maxOf(info.streamCount, hits.size.toLong())
                    onPage(VideoList(url, info.name, info.uploaderName.orEmpty(), count, picture), hits)
                    val page = next
                    if (page == null || hits.size >= most || hits.size == before) break
                    val more = withContext(Dispatchers.IO) { PlaylistInfo.getMoreItems(ServiceList.YouTube, url, page) }
                    items = more.items
                    next = more.nextPage
                }
                if (hits.isEmpty()) "There are no videos in this playlist." else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NightListen", "Could not read the playlist", e)
                when {
                    hits.isNotEmpty() -> "The rest of the playlist did not load."
                    e is IOException -> "YouTube did not answer. Check the internet and try again."
                    else -> PRIVATE
                }
            }
        }

        private const val PRIVATE =
            "This playlist could not be opened. A private one, such as Watch later, cannot be played here. " +
                "In YouTube you can make a playlist “Unlisted” first."
    }
}
