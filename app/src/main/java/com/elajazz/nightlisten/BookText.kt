package com.elajazz.nightlisten

import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser

/** A place to jump to: a chapter, or a page of a PDF without chapters. */
data class Chapter(val title: String, val start: Int)

/** What a voice can read. A piece of a book is always in one of them. */
enum class Speech(val code: String) { English("en"), Amharic("am") }

/** The message is for the person who added the book. */
class BookProblem(message: String) : Exception(message)

/**
 * A book as it is read aloud: short pieces of a sentence or more. The voice makes the sound of one
 * piece at a time, and the app remembers the piece where it stopped.
 */
class BookText(
    val title: String,
    val author: String,
    val pieces: List<String>,
    val chapters: List<Chapter>,
    /** The [chapters] are only page numbers. */
    val pages: Boolean
) {
    private val lettersBefore = IntArray(pieces.size + 1).also { sums ->
        pieces.forEachIndexed { i, piece -> sums[i + 1] = sums[i] + piece.length }
    }

    /** The language of most of the book. */
    val speech: Speech by lazy {
        val amharic = pieces.sumOf { if (speechOf(it) == Speech.Amharic) it.length else 0 }
        if (amharic * 2 > lettersBefore.last()) Speech.Amharic else Speech.English
    }

    fun chapterAt(piece: Int) = chapters.lastOrNull { it.start <= piece }
    fun endsChapter(piece: Int) = piece == pieces.lastIndex || chapters.any { it.start == piece + 1 }

    fun percent(piece: Int) =
        if (piece >= pieces.lastIndex) 100
        else (lettersBefore[piece.coerceAtLeast(0)] * 100L / lettersBefore.last().coerceAtLeast(1)).toInt()

    /** A guess, because the sound is made only when it is needed. */
    fun millisecondsLeft(piece: Int, speed: Float): Long {
        return ((millisecondsBefore(pieces.size) - millisecondsBefore(piece)) / speed).toLong()
    }

    fun millisecondsBefore(piece: Int): Long =
        lettersBefore[piece.coerceIn(0, pieces.size)] * 1000L / if (speech == Speech.Amharic) 9 else 15

    /** The piece that is read at this time. */
    fun pieceAt(milliseconds: Long): Int =
        pieces.indices.lastOrNull { millisecondsBefore(it) <= milliseconds } ?: 0

    fun guessedLength(piece: Int): Long =
        (lettersBefore[piece + 1] - lettersBefore[piece]) * 800L / if (speech == Speech.Amharic) 9 else 15

    /** One line for each thing. No piece has a line break in it. */
    fun write(file: File) = file.bufferedWriter().use { out ->
        fun line(kind: Char, text: String) = out.append(kind).append(oneLine(text)).append('\n')
        line('T', title)
        line('A', author)
        if (pages) line('P', "")
        val starts = chapters.groupBy { it.start }
        pieces.forEachIndexed { i, piece ->
            starts[i]?.forEach { line('C', it.title) }
            line(' ', piece)
        }
    }

    companion object {
        private const val PIECE = 320
        private const val LONGEST_SENTENCE = 500
        private val sentenceEnd = Regex("""(?<=[.!?…።፧፨]["'”’»)\]]{0,2})\s+""")
        private val spaces = Regex("""[\s\u00a0\u200b\u00ad\ufeff]+""")

        fun read(file: File): BookText {
            var title = ""
            var author = ""
            var pages = false
            val pieces = ArrayList<String>()
            val chapters = ArrayList<Chapter>()
            file.forEachLine { line ->
                val text = line.drop(1)
                when (line.firstOrNull()) {
                    'T' -> title = text
                    'A' -> author = text
                    'P' -> pages = true
                    'C' -> chapters += Chapter(text, pieces.size)
                    ' ' -> pieces += text
                }
            }
            return BookText(title, author, pieces, chapters, pages)
        }

        private fun isEthiopic(c: Char) = c in '\u1200'..'\u139f' || c in '\u2d80'..'\u2ddf'

        fun speechOf(text: String): Speech {
            val amharic = text.count { isEthiopic(it) && it.isLetter() }
            // One Amharic sign is a whole syllable, so it weighs more than a Latin letter.
            val latin = text.count { it.isLetter() && !isEthiopic(it) }
            return if (amharic * 2 > latin) Speech.Amharic else Speech.English
        }

        internal fun oneLine(text: String) = text.replace(spaces, " ").trim()

        /** Cuts a paragraph into pieces that are short enough for the voice. */
        internal fun split(paragraph: String): List<String> {
            // ፡፡ is typed for ።, and a single ፡ is an old way to write a space.
            val text = oneLine(paragraph.replace("፡፡", "። ").replace('፡', ' '))
            val sentences = text.split(sentenceEnd).flatMap(::cut).filter { s -> s.any { it.isLetterOrDigit() } }
            val pieces = ArrayList<String>()
            for (sentence in sentences) {
                val last = pieces.lastOrNull()
                if (last != null && last.length + sentence.length < PIECE && speechOf(last) == speechOf(sentence)) {
                    pieces[pieces.lastIndex] = "$last $sentence"
                } else {
                    pieces += sentence
                }
            }
            return pieces
        }

        private fun cut(sentence: String): List<String> {
            var rest = sentence
            return buildList {
                while (rest.length > LONGEST_SENTENCE) {
                    val part = rest.take(LONGEST_SENTENCE)
                    val at = part.lastIndexOfAny(charArrayOf(',', ';', ':', '፣', '፤', '፥'))
                        .takeIf { it > 100 } ?: part.lastIndexOf(' ').takeIf { it > 100 } ?: (part.length - 1)
                    add(rest.take(at + 1).trim())
                    rest = rest.drop(at + 1).trim()
                }
                add(rest)
            }
        }
    }
}

/** Collects paragraphs and chapter names in reading order. */
class BookBuilder {
    private val pieces = ArrayList<String>()
    private val chapters = ArrayList<Chapter>()

    fun chapter(title: String) {
        val name = BookText.oneLine(title)
        if (name.isEmpty()) return
        // A chapter without words, such as "Part one", would be a second name for the same place.
        if (chapters.lastOrNull()?.start == pieces.size) chapters.removeAt(chapters.lastIndex)
        chapters += Chapter(name, pieces.size)
    }

    fun paragraph(text: String) {
        pieces += BookText.split(text)
    }

    fun build(title: String, author: String, pages: Boolean = false): BookText {
        if (chapters.lastOrNull()?.start == pieces.size) chapters.removeAt(chapters.lastIndex)
        return BookText(BookText.oneLine(title), BookText.oneLine(author), pieces, chapters, pages)
    }
}

/** An EPUB is a zip file with web pages in it. */
class Epub(file: File) : AutoCloseable {
    private val zip = ZipFile(file)

    private class Item(val path: String, val type: String, val properties: String)

    private val packagePath: String
    private val about: Document
    private val items: Map<String, Item>

    init {
        try {
            if (locked()) throw BookProblem("This book is locked by the shop it came from, so it cannot be read here.")
            packagePath = xml("META-INF/container.xml")?.selectFirst("rootfile")?.attr("full-path")
                ?: throw BookProblem(BROKEN)
            about = xml(packagePath) ?: throw BookProblem(BROKEN)
            items = about.select("manifest > item, opf|manifest > opf|item").associate {
                it.attr("id") to Item(resolve(packagePath, it.attr("href")), it.attr("media-type"), it.attr("properties"))
            }
        } catch (e: Exception) {
            zip.close()
            throw e
        }
    }

    fun read(name: String): BookText {
        val contents = contents()
        val book = BookBuilder()
        for (reference in tags("itemref")) {
            val item = items[reference.attr("idref")] ?: continue
            if ("nav" in item.properties.split(' ')) continue // The list of chapters itself
            val page = bytes(item.path) ?: continue
            val body = Jsoup.parse(page.inputStream(), null, "").body()
            contents[item.path]?.let(book::chapter)
            Page(book, item.path, contents).read(body)
        }
        fun tag(kind: String) = tags(kind).firstOrNull()?.text().orEmpty()
        return book.build(tag("dc|title").ifBlank { name }, tag("dc|creator"))
    }

    /** The picture on the front, or null. */
    fun cover(): ByteArray? {
        val old = tags("meta").find { it.attr("name") == "cover" }?.attr("content")
        val item = items.values.find { "cover-image" in it.properties.split(' ') }
            ?: items[old]?.takeIf { it.type.startsWith("image/") } ?: return null
        return bytes(item.path)
    }

    private fun tags(name: String): List<Element> {
        val bare = name.substringAfter('|')
        return about.allElements.filter { it.tagName().substringAfter(':') == bare }
    }

    /** Chapter names by address: "text/one.xhtml" or "text/one.xhtml#two". */
    private fun contents(): Map<String, String> {
        val found = LinkedHashMap<String, String>()
        fun add(base: String, link: String, title: String) {
            if (link.isNotBlank() && title.isNotBlank()) found.putIfAbsent(resolve(base, link), title)
        }
        items.values.find { "nav" in it.properties.split(' ') }?.let { item ->
            val page = bytes(item.path)?.let { Jsoup.parse(it.inputStream(), null, "") } ?: return@let
            val list = page.select("nav").find { "toc" in it.attr("epub:type") } ?: page.selectFirst("nav")
            list?.select("a[href]")?.forEach { add(item.path, it.attr("href"), it.text()) }
        }
        if (found.isEmpty()) {
            val item = items.values.find { it.type == "application/x-dtbncx+xml" } ?: return found
            xml(item.path)?.select("navPoint")?.forEach { point ->
                val link = point.children().find { it.tagName() == "content" }?.attr("src").orEmpty()
                val label = point.children().find { it.tagName() == "navLabel" }?.text().orEmpty()
                add(item.path, link, label)
            }
        }
        return found
    }

    /** Fonts may be scrambled in a book that is otherwise open. */
    private fun locked() = xml("META-INF/encryption.xml")?.allElements.orEmpty().any {
        it.tagName().endsWith("CipherReference") && it.attr("URI").substringBefore('?').endsWith("html", true)
    }

    private fun xml(path: String) =
        bytes(path)?.let { Jsoup.parse(it.inputStream(), null, "", Parser.xmlParser()) }

    private fun bytes(path: String): ByteArray? {
        val entry = zip.getEntry(path) ?: return null
        if (entry.size > LARGEST) throw BookProblem(BROKEN)
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    override fun close() = zip.close()

    private class Page(val book: BookBuilder, val path: String, val contents: Map<String, String>) {
        private val text = StringBuilder()

        fun read(body: Element) {
            walk(body)
            flush()
        }

        private fun walk(node: Node) {
            if (node is TextNode) text.append(node.wholeText)
            if (node !is Element || node.tagName() in SILENT) return
            if ("noteref" in node.attr("epub:type")) return // The small number of a footnote
            val block = node.isBlock || node.tagName() == "br"
            if (block) flush()
            if (node.id().isNotEmpty()) {
                contents["$path#${node.id()}"]?.let {
                    flush()
                    book.chapter(it)
                }
            }
            node.childNodes().forEach(::walk)
            if (block) flush()
        }

        private fun flush() {
            book.paragraph(text.toString())
            text.clear()
        }
    }

    internal companion object {
        const val BROKEN = "This EPUB file is damaged, so it cannot be read."
        const val LARGEST = 40_000_000L
        val SILENT = setOf("script", "style", "nav", "svg", "math", "head", "rt")

        fun resolve(base: String, link: String): String {
            val target = runCatching { URLDecoder.decode(link.replace("+", "%2B"), "UTF-8") }.getOrDefault(link)
            if (target.startsWith("#")) return base + target
            val parts = ArrayDeque(base.split('/').dropLast(1))
            for (part in target.split('/')) when (part) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts += part
            }
            return parts.joinToString("/")
        }
    }
}

/** Puts the lines of PDF pages back together into paragraphs. */
object PdfPages {
    private val digits = Regex("""\d+""")
    private const val ENDS = ".!?…።፧፨:\"”’»)"

    /** [chapters] are names by page number, starting at 0. Without any, the pages are the chapters. */
    fun build(pages: List<String>, chapters: Map<Int, String>, title: String, author: String): BookText {
        val lines = pages.map { page -> page.lines().map(String::trim).filter(String::isNotEmpty) }
        check(lines)
        val repeated = repeated(lines)
        val book = BookBuilder()
        val open = StringBuilder()
        fun flush() {
            book.paragraph(open.toString())
            open.clear()
        }
        lines.forEachIndexed { number, page ->
            val kept = page.filterIndexed { i, line ->
                val edge = i < 2 || i >= page.size - 2
                !(edge && (key(line) in repeated || line.all { !it.isLetter() } && line.length < 12))
            }
            val name = if (chapters.isEmpty()) "Page ${number + 1}" else chapters[number]
            if (name != null) {
                // Finish the sentence that runs over from the page before.
                if (chapters.isNotEmpty() || open.lastOrNull()?.let { it in ENDS } != false) flush()
            }
            var named = name == null
            val width = kept.maxOfOrNull { it.length } ?: 0
            for (line in kept) {
                if (!named && open.isEmpty()) {
                    book.chapter(name.orEmpty())
                    named = true
                }
                if (open.length > 1 && open.last() == '-' && open[open.length - 2].isLetter() && line[0].isLowerCase()) {
                    open.setLength(open.length - 1) // A word cut at the end of the line
                } else if (open.isNotEmpty()) {
                    open.append(' ')
                }
                open.append(line)
                if (line.last() in ENDS && line.length < width * 0.85) flush()
            }
            if (open.lastOrNull()?.let { it in ENDS } == true) flush()
        }
        flush()
        return book.build(title, author, pages = chapters.isEmpty())
    }

    private fun check(pages: List<List<String>>) {
        var letters = 0
        var odd = 0
        for (page in pages) for (line in page) for (c in line) {
            if (c.isLetter() || c > '\u0080' && !c.isWhitespace()) letters++
            // Old Amharic fonts hide their signs behind these.
            if (c in '\u0080'..'\u00ff' || c in '\ue000'..'\uf8ff' || c == '\ufffd') odd++
        }
        if (letters < pages.size * 20) {
            throw BookProblem("This PDF is made of pictures of pages, so there are no words to read yet. An EPUB or a PDF with real text will work.")
        }
        if (odd * 4 > letters) {
            throw BookProblem("This PDF uses an old kind of font that hides its words, so it cannot be read. Try an EPUB or a newer PDF of the book.")
        }
    }

    private fun key(line: String) = line.replace(digits, "#").lowercase()

    /** The book title or a page number at the top or bottom of many pages. */
    private fun repeated(pages: List<List<String>>): Set<String> {
        val counts = HashMap<String, Int>()
        for (page in pages) (page.take(2) + page.takeLast(2)).map(::key).toSet().forEach { counts.merge(it, 1, Int::plus) }
        return counts.filterValues { it >= 3 && it * 5 >= pages.size }.keys
    }
}
