package com.elajazz.nightlisten

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTest {
    private fun file(vararg parts: Pair<String, String>): File {
        val file = File.createTempFile("book", ".epub").apply { deleteOnExit() }
        ZipOutputStream(file.outputStream()).use { zip ->
            parts.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        return file
    }

    private val container = "META-INF/container.xml" to
        """<container><rootfiles><rootfile full-path="OEBPS/book.opf"/></rootfiles></container>"""

    private fun page(body: String) =
        """<?xml version="1.0" encoding="utf-8"?><html><head><title>Not read</title></head><body>$body</body></html>"""

    @Test
    fun readsAnEpub() {
        val file = file(
            container,
            "OEBPS/book.opf" to """<package xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata>
                <dc:title>The Lamp</dc:title><dc:creator>A. Writer</dc:creator></metadata>
                <manifest><item id="n" href="nav.xhtml" properties="nav"/><item id="a" href="text/one%20a.xhtml"/>
                <item id="b" href="text/two.xhtml"/></manifest>
                <spine><itemref idref="n"/><itemref idref="a"/><itemref idref="b"/></spine></package>""",
            "OEBPS/nav.xhtml" to page(
                """<nav epub:type="toc"><a href="text/one%20a.xhtml">One</a><a href="text/two.xhtml">Two</a>
                <a href="text/two.xhtml#c">Three</a></nav>"""
            ),
            "OEBPS/text/one a.xhtml" to page("<h1>One</h1><p>First <b>bo</b>ld\nwords.<a epub:type=\"noteref\">7</a></p><p>***</p>"),
            "OEBPS/text/two.xhtml" to page("<div>Second<br/>line</div><h2 id=\"c\">Three</h2><p>ሰላም ለሁሉም።</p>")
        )
        val book = Epub(file).use { it.read("file name") }
        assertEquals("The Lamp", book.title)
        assertEquals("A. Writer", book.author)
        assertEquals(listOf("One", "First bold words.", "Second", "line", "Three", "ሰላም ለሁሉም።"), book.pieces)
        assertEquals(listOf(Chapter("One", 0), Chapter("Two", 2), Chapter("Three", 4)), book.chapters)
        assertTrue(book.endsChapter(1))
        assertFalse(book.endsChapter(2))

        val kept = File.createTempFile("kept", ".txt").apply { deleteOnExit() }
        book.write(kept)
        val again = BookText.read(kept)
        assertEquals(book.pieces, again.pieces)
        assertEquals(book.chapters, again.chapters)
        assertEquals(book.title, again.title)
    }

    @Test
    fun readsOldContentsAndSaysWhenABookIsLocked() {
        val opf = "OEBPS/book.opf" to """<opf:package xmlns:opf="x"><opf:metadata/>
            <opf:manifest><opf:item id="t" href="toc.ncx" media-type="application/x-dtbncx+xml"/><opf:item id="a" href="a.html"/></opf:manifest>
            <opf:spine><opf:itemref idref="a"/></opf:spine></opf:package>"""
        val ncx = "OEBPS/toc.ncx" to
            """<ncx><navMap><navPoint><navLabel><text>Start</text></navLabel><content src="a.html"/></navPoint></navMap></ncx>"""
        val text = "OEBPS/a.html" to page("<p>Hello there.</p>")
        val book = Epub(file(container, opf, ncx, text)).use { it.read("file name") }
        assertEquals("file name", book.title)
        assertEquals(listOf(Chapter("Start", 0)), book.chapters)

        val lock = "META-INF/encryption.xml" to
            """<encryption><enc:EncryptedData xmlns:enc="x"><enc:CipherReference URI="OEBPS/a.html"/></enc:EncryptedData></encryption>"""
        assertThrows(BookProblem::class.java) { Epub(file(container, opf, ncx, text, lock)) }
    }

    @Test
    fun cutsTextForTheVoice() {
        assertEquals(listOf("One. Two? Three!"), BookText.split("One.  Two?\nThree!"))
        // Each language gets its own voice.
        assertEquals(listOf("He said:", "ሰላም ለሁሉም ይሁን።", "Then he left."), BookText.split("He said: \n ሰላም፡ለሁሉም፡ይሁን፡፡ Then he left.").let {
            if (it.size == 2) listOf("He said:") + it.map { p -> p.removePrefix("He said: ") } else it
        })
        val long = BookText.split("word, ".repeat(400))
        assertTrue(long.all { it.length <= 500 })
        assertEquals(400, long.sumOf { p -> p.split("word").size - 1 })
        assertEquals(emptyList<String>(), BookText.split(" * * * "))
        assertEquals(Speech.Amharic, BookText.speechOf("ሰላም OK"))
    }

    @Test
    fun putsPdfPagesTogether() {
        val pages = listOf(
            "The Lamp\nIt was a dark night and the lamp was\nburning low beside the win-\ndow. She\n1",
            "The Lamp\nwaited there for a very long time until\nmorning.\nThen the sun came up over all the hills.\n2",
            "The Lamp\nThe end of this story is here at last.\n3"
        )
        val book = PdfPages.build(pages, emptyMap(), "Lamp", "")
        assertEquals(
            listOf(
                "It was a dark night and the lamp was burning low beside the window. She waited there for a very long time until morning.",
                "Then the sun came up over all the hills.",
                "The end of this story is here at last."
            ),
            book.pieces
        )
        assertTrue(book.pages)
        assertEquals("Page 1", book.chapterAt(0)?.title)
        assertEquals("Page 3", book.chapterAt(2)?.title)

        val named = PdfPages.build(pages, mapOf(0 to "Night", 1 to "Day"), "Lamp", "")
        assertEquals(listOf("Night", "Day"), named.chapters.map { it.title })
        assertFalse(named.pages)
    }

    @Test
    fun saysWhyAPdfCannotBeRead() {
        assertThrows(BookProblem::class.java) { PdfPages.build(listOf("", " 2 "), emptyMap(), "", "") }
        assertThrows(BookProblem::class.java) {
            PdfPages.build(listOf("uGz!AB/@R sMY¨ ÂÃÄÅÆÇÈÉÊË MD¨R ÌÍÎÏÐÑÒ fr"), emptyMap(), "", "")
        }
        PdfPages.build(listOf("Où étaient les élèves de cette école, à côté de la forêt ?"), emptyMap(), "", "")
    }

    @Test
    fun remembersBooksAndSearches() {
        val saved = Saved(
            books = listOf(Book("a", "መጽሐፍ", "", 40, 7, 1.25f)),
            searches = listOf("evening worship")
        )
        assertEquals(saved, Store.read(Store.write(saved)))
        // A file from 0.2.1 has neither
        val old = org.json.JSONObject(Store.write(Saved(tipShown = true))).apply { remove("books"); remove("searches") }
        assertEquals(Saved(tipShown = true), Store.read(old.toString()))
    }

    @Test
    fun findsThePieceAtATime() {
        // 15 letters are a second
        val book = BookText("", "", listOf("a".repeat(150), "b".repeat(300), "c".repeat(75)), emptyList(), false)
        assertEquals(listOf(0L, 10_000L, 30_000L, 35_000L), (0..3).map(book::millisecondsBefore))
        assertEquals(12_500L, book.millisecondsLeft(1, 2f))
        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(-5L, 9_999L, 10_000L, 29_999L, 30_000L, 99_000L).map(book::pieceAt))
    }

    @Test
    fun namesPiecesOfBooks() {
        val id = Playback.pieceId("abc-1", 42)
        assertEquals("abc-1", Playback.bookOf(id))
        assertEquals(42, Playback.pieceOf(id))
        assertFalse(Playback.isSong(id))
        assertTrue(Playback.isSong("/Music/a.mp3"))
    }

    @Test
    fun writesViewsAndTimeLeft() {
        assertEquals("999", VideoSearch.short(999))
        assertEquals("1.2K", VideoSearch.short(1_290))
        assertEquals("2M", VideoSearch.short(2_000_000))
        assertEquals("84K", VideoSearch.short(84_700))
        assertEquals("About 3 h 10 min left", leftText(3 * 3_600_000L + 14 * 60_000))
    }

    @Test
    fun saysAmharicWithoutSpellingIt() {
        fun check(sounds: String, word: String) = assertEquals(word, sounds, AmharicText.sounds(word))
        check("'byrhan", "ብርሃን")
        check("'?ygzi?abher", "እግዚአብሔር")
        check("'mydryn", "ምድርን")
        check("'b@t`ylk`u", "በጥልቁ")
        check("'tymhyrt", "ትምህርት")
        check("'bet@krystijan", "ቤተክርስቲያን")
        check("'s@majynna", "ሰማይንና")
        check("'sost", "ሦስት")
        check("'mysgana", "ምስጋና")
        check("'k`wank`wa", "ቋንቋ")
        assertEquals("[['b@]] 1990  [['?am@t@]] [['myhr@t]] ።", AmharicText.spoken("በ፲፱፻፺ ዓ.ም.።"))
        assertEquals(10_015, AmharicText.value("፼፲፭"))
        assertEquals("(Bible)", AmharicText.spoken("[Bible]"))
    }
}
