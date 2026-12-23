package com.elajazz.nightlisten

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Keeps the words of the added books. The PDF or EPUB itself is not needed afterwards. */
object BookShelf {
    private const val TAG = "NightListen"
    private const val COVER_WIDTH = 300
    private lateinit var folder: File

    /** The last book used. The screen and the player both read it. */
    @Volatile
    private var last: Pair<String, BookText>? = null

    fun start(context: Context) {
        folder = File(context.filesDir, "books").apply { mkdirs() }
        // Books are only taken off the list at first, so that Undo works.
        val kept = Store.data.books.map { it.id }.toSet()
        folder.listFiles().orEmpty().filter { it.nameWithoutExtension !in kept }.forEach { it.delete() }
    }

    fun cover(id: String) = File(folder, "$id.jpg")
    private fun words(id: String) = File(folder, "$id.txt")

    /** Reads from the disk, so not on the main thread, unless [ready] gives it. */
    fun text(id: String): BookText {
        ready(id)?.let { return it }
        return BookText.read(words(id)).also { last = id to it }
    }

    fun ready(id: String): BookText? = last?.takeIf { it.first == id }?.second

    /** Throws [BookProblem] with a reason to show. */
    suspend fun add(context: Context, uri: Uri): Book = withContext(Dispatchers.IO) {
        val copy = File.createTempFile("book", null, context.cacheDir)
        val id = UUID.randomUUID().toString()
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use(input::copyTo) }
                ?: throw IOException("Nothing to read")
            val name = name(context, uri)
            val start = copy.inputStream().use { input -> ByteArray(1024).also { input.read(it) } }
            val text = when {
                String(start, Charsets.ISO_8859_1).contains("%PDF-") -> readPdf(context, copy, name, id)
                start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte() -> readEpub(copy, name, id)
                else -> throw BookProblem("NightListen can read PDF and EPUB books. This file is something else.")
            }
            if (text.pieces.isEmpty()) throw BookProblem("No words were found in this book.")
            text.write(words(id))
            last = id to text
            Book(id, text.title.ifBlank { name }, text.author, text.pieces.size)
        } catch (e: Throwable) {
            cover(id).delete()
            words(id).delete()
            throw when (e) {
                is BookProblem, is CancellationException -> e
                is OutOfMemoryError -> BookProblem("This book is too big for this phone.")
                else -> {
                    Log.w(TAG, "Could not read the book", e)
                    BookProblem("This book could not be read. The file may be damaged.")
                }
            }
        } finally {
            copy.delete()
        }
    }

    private fun name(context: Context, uri: Uri): String {
        val full = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
        return full?.substringBeforeLast('.')?.replace('_', ' ')?.trim().orEmpty().ifEmpty { "Book" }
    }

    private fun readEpub(file: File, name: String, id: String): BookText = Epub(file).use { epub ->
        epub.read(name).also {
            runCatching { epub.cover()?.let { bytes -> saveCover(decode(bytes), id) } }
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        val options = BitmapFactory.Options().apply {
            inSampleSize = (size.outWidth / COVER_WIDTH).coerceAtLeast(1)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun saveCover(picture: Bitmap?, id: String) {
        if (picture == null) return
        val small = picture.scale(COVER_WIDTH, (picture.height * COVER_WIDTH / picture.width).coerceIn(1, 900))
        cover(id).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private suspend fun readPdf(context: Context, file: File, name: String, id: String): BookText {
        PDFBoxResourceLoader.init(context)
        val memory = MemoryUsageSetting.setupMixed(20_000_000).setTempDir(context.cacheDir)
        val document = try {
            PDDocument.load(file, memory)
        } catch (_: InvalidPasswordException) {
            throw BookProblem("This PDF is locked with a password, so it cannot be read here.")
        }
        val text = document.use {
            val stripper = PDFTextStripper()
            val pages = List(document.numberOfPages) { page ->
                coroutineContext.ensureActive()
                stripper.startPage = page + 1
                stripper.endPage = page + 1
                stripper.getText(document)
            }
            val about = document.documentInformation
            // Many PDFs carry the name of the program that made them instead of a title.
            val title = about.title.orEmpty()
                .takeUnless { it.isBlank() || it.startsWith("Microsoft ") || it.endsWith(".doc") || it.endsWith(".docx") || it.startsWith("untitled", true) }
            val chapters = runCatching { outline(document) }.getOrDefault(emptyMap())
            PdfPages.build(pages, chapters, title ?: name, about.author.orEmpty())
        }
        runCatching { saveCover(firstPage(file), id) }
        return text
    }

    private fun outline(document: PDDocument): Map<Int, String> {
        val found = sortedMapOf<Int, String>()
        fun add(node: PDOutlineNode, depth: Int) {
            for (item in node.children()) {
                val page = item.findDestinationPage(document)?.let(document.pages::indexOf) ?: -1
                if (page >= 0 && !item.title.isNullOrBlank()) found.putIfAbsent(page, item.title)
                if (depth < 2) add(item, depth + 1)
            }
        }
        document.documentCatalog.documentOutline?.let { add(it, 1) }
        return if (found.size < 2) emptyMap() else found
    }

    private fun firstPage(file: File): Bitmap =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { input ->
            PdfRenderer(input).use { pdf ->
                pdf.openPage(0).use { page ->
                    createBitmap(COVER_WIDTH, (COVER_WIDTH * page.height / page.width).coerceIn(1, 900)).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
}
