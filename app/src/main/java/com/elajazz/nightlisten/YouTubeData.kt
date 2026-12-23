package com.elajazz.nightlisten

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import java.util.concurrent.atomic.AtomicLong
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/** Asks YouTube for sound the way WizeStream's YoutubeHttpDataSource does, in far less code. */
@UnstableApi
object YouTubeData {
    private val requestNumber = AtomicLong()
    private val postBody = byteArrayOf(0x78, 0)

    fun factory(context: Context): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setKeepPostFor302Redirects(true)
        return ResolvingDataSource.Factory(DefaultDataSource.Factory(context, http), ::prepare)
    }

    private fun prepare(spec: DataSpec): DataSpec {
        // A piece of a book: wait until the voice has made the sound.
        if (spec.uri.scheme == Playback.VOICE) return spec.withUri(Speaker.sound(spec.uri))
        // Live streams put their details in the path instead, and need no changes.
        if (spec.uri.path != "/videoplayback") return spec
        val uri = spec.uri.buildUpon()
            .appendQueryParameter("rn", requestNumber.getAndIncrement().toString())
        byteRange(spec.position, spec.length)?.let { uri.appendQueryParameter("range", it) }
        val url = uri.build().toString()
        val headers = spec.httpRequestHeaders.toMutableMap()
        if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) {
            headers["User-Agent"] = YoutubeParsingHelper.getVisionOsUserAgent(null)
        }
        // The range is in the address, so the reply already starts at the right place.
        return spec.buildUpon()
            .setUri(url)
            .setPosition(0)
            .setLength(C.LENGTH_UNSET.toLong())
            .setHttpMethod(DataSpec.HTTP_METHOD_POST)
            .setHttpBody(postBody)
            .setHttpRequestHeaders(headers)
            .build()
    }

    internal fun byteRange(position: Long, length: Long): String? = when {
        length != C.LENGTH_UNSET.toLong() -> "$position-${position + length - 1}"
        position > 0 -> "$position-"
        else -> null
    }
}
