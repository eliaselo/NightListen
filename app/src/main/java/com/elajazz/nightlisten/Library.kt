package com.elajazz.nightlisten

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The [id] is where the file is, so it stays the same when Android scans the phone again. */
data class Song(
    val id: String,
    val uri: String,
    override val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    /** Copied into the app with "Add songs", so the app may delete it too. */
    val added: Boolean = false,
    /** When it came to this phone, in seconds. */
    val since: Long = 0
) : Playable {
    override val key get() = id
    override val by get() = artist

    /** The folder it is in, with everything before it: two folders may have the same name. */
    val place: String = if (added) ADDED_SONGS else File(id).parent.orEmpty()

    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).build()
        )
        .build()
}

/** The songs on this phone, and the ones copied into the app from Google Drive or elsewhere. */
object Library {
    private const val TAG = "NightListen"
    private const val SHORTEST_MS = 10_000 // Leaves out message sounds
    val permission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    var songs by mutableStateOf(emptyList<Song>())
        private set
    var loaded by mutableStateOf(false)
        private set
    private var byId = emptyMap<String, Song>()

    fun song(id: String?): Song? = byId[id]

    fun mayRead(context: Context) = ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED

    suspend fun load(context: Context) {
        val found = withContext(Dispatchers.IO) {
            (onPhone(context) + addedSongs(context)).sortedWith(compareBy(NameOrder) { it.title })
        }
        byId = found.associateBy { it.id }
        songs = found
        loaded = true
    }

    private fun onPhone(context: Context): List<Song> {
        if (!mayRead(context)) return emptyList()
        val table = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION") // Still filled in, and the only full path there is
        val path = MediaStore.Audio.Media.DATA
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, path, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED
        )
        val wanted = "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.DURATION} >= $SHORTEST_MS"
        return context.contentResolver.query(table, columns, wanted, null, null)?.use { row ->
            buildList {
                while (row.moveToNext()) {
                    val file = File(row.getString(1) ?: continue)
                    add(
                        Song(
                            id = file.path,
                            uri = ContentUris.withAppendedId(table, row.getLong(0)).toString(),
                            title = row.getString(2).orEmpty().ifBlank { file.nameWithoutExtension },
                            artist = named(row.getString(3), "Unknown artist"),
                            album = named(row.getString(4), "Unknown album"),
                            duration = row.getLong(5),
                            since = row.getLong(6)
                        )
                    )
                }
            }
        }.orEmpty()
    }

    private fun named(text: String?, other: String) =
        if (text.isNullOrBlank() || text == MediaStore.UNKNOWN_STRING) other else text

    private fun folder(context: Context) = File(context.filesDir, "songs").apply { mkdirs() }

    private fun addedSongs(context: Context): List<Song> =
        folder(context).listFiles().orEmpty().filter { !it.name.endsWith(PART) }.mapNotNull(::read)

    private fun read(file: File): Song? = MediaMetadataRetriever().run {
        try {
            setDataSource(file.path)
            fun tag(key: Int) = extractMetadata(key)
            Song(
                id = file.path,
                uri = file.toUri().toString(),
                title = named(
                    tag(MediaMetadataRetriever.METADATA_KEY_TITLE), file.nameWithoutExtension
                ),
                artist = named(tag(MediaMetadataRetriever.METADATA_KEY_ARTIST), "Unknown artist"),
                album = named(tag(MediaMetadataRetriever.METADATA_KEY_ALBUM), "Unknown album"),
                duration = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                added = true,
                since = file.lastModified() / 1000
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Not a song: ${file.name}", e)
            null
        } finally {
            release()
        }
    }

    /**
     * Copies songs into the app. A copy plays without internet, which matters for Google Drive.
     * Returns how many could be added.
     */
    suspend fun add(context: Context, uris: List<Uri>): Int {
        val count = withContext(Dispatchers.IO) { uris.count { copy(context, it) } }
        load(context)
        return count
    }

    private fun copy(context: Context, uri: Uri): Boolean {
        val name = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.replace('/', '_') ?: "Song ${System.currentTimeMillis()}"
        val target = File(folder(context), name)
        val partial = File(target.path + PART)
        return try {
            val source = context.contentResolver.openInputStream(uri) ?: return false
            source.use { input -> partial.outputStream().use { input.copyTo(it) } }
            read(partial) != null && partial.renameTo(target)
        } catch (e: IOException) {
            Log.w(TAG, "Could not add $name", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not add $name", e)
            false
        } finally {
            partial.delete()
        }
    }

    suspend fun remove(context: Context, song: Song) {
        if (!song.added) return
        withContext(Dispatchers.IO) { File(song.id).delete() }
        load(context)
    }

    /** The picture inside the song file, or null. Slow, so never call it on the main thread. */
    fun cover(context: Context, song: Song, pixels: Int): Bitmap? = try {
        if (!song.added && Build.VERSION.SDK_INT >= 29) {
            context.contentResolver.loadThumbnail(song.uri.toUri(), Size(pixels, pixels), null)
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, song.uri.toUri())
                retriever.embeddedPicture?.let { bytes ->
                    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                    val scale = (minOf(size.outWidth, size.outHeight) / pixels).coerceAtLeast(1)
                    BitmapFactory.decodeByteArray(
                        bytes, 0, bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = scale }
                    )
                }
            } finally {
                retriever.release()
            }
        }
    } catch (_: IOException) {
        null // No picture
    } catch (_: RuntimeException) {
        null
    }

    private const val PART = ".part"
}
