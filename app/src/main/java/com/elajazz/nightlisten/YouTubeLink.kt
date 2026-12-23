package com.elajazz.nightlisten

/** Picks the video out of whatever text was pasted or shared, or returns null. */
object YouTubeLink {
    private const val ID = "([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])"
    private val patterns = listOf(
        Regex("""(?:^|[/.\s])youtu\.be/$ID"""),
        Regex("""(?:^|[/.\s])youtube\.com/(?:shorts|live|embed)/$ID"""),
        Regex("""(?:^|[/.\s])youtube\.com/watch\?(?:[^\s#]*&)?v=$ID""")
    )

    fun find(text: String): String? = patterns.firstNotNullOfOrNull { it.find(text) }
        ?.let { "https://www.youtube.com/watch?v=${it.groupValues[1]}" }

    private val list = Regex("""(?:^|[/.\s])(?:youtube\.com|youtu\.be)/[^\s#?]*\?(?:[^\s#]*&)?list=([A-Za-z0-9_-]{2,})""")

    /** The playlist in a link. A mix that YouTube makes for a video needs that video too. */
    fun findList(text: String): String? {
        val id = list.find(text)?.groupValues?.get(1) ?: return null
        return if (id.startsWith("RD")) find(text)?.let { "$it&list=$id" }
        else "https://www.youtube.com/playlist?list=$id"
    }

    /** Watch later and Liked videos open only for the person who owns them. */
    fun isPersonal(list: String) = list.endsWith("list=WL") || list.endsWith("list=LL")
}
