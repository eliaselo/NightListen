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
}
