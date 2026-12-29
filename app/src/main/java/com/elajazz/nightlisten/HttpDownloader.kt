package com.elajazz.nightlisten

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

internal val client = OkHttpClient.Builder()
    .readTimeout(30, TimeUnit.SECONDS)
    .build()

/** The small pictures of videos. Android may throw the kept ones away when space is short. */
object Thumbnails {
    private const val KEPT_BYTES = 20_000_000L
    private lateinit var pictures: OkHttpClient

    fun start(context: Context) {
        pictures = client.newBuilder().cache(Cache(File(context.cacheDir, "pictures"), KEPT_BYTES)).build()
    }

    /**
     * [url] is the video, or the picture itself. A [large] one is sharper, for the whole width of the
     * screen. Uses the network, and gives null when there is none.
     */
    fun load(url: String, large: Boolean = false): Bitmap? {
        val video = YouTubeLink.find(url)?.substringAfter("v=") ?: return get(url)
        val sharp = if (large) get("https://i.ytimg.com/vi/$video/hq720.jpg") else null // Old videos have none
        return sharp ?: get("https://i.ytimg.com/vi/$video/mqdefault.jpg")
    }

    private fun get(address: String): Bitmap? = try {
        pictures.newCall(okhttp3.Request.Builder().url(address).build()).execute().use {
            if (it.isSuccessful) BitmapFactory.decodeStream(it.body.byteStream()) else null
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null // Not an address
    }
}

/** Lets the YouTube library make web requests. */
class HttpDownloader : Downloader() {

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("YouTube asked for a captcha", request.url())
            }
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString()
            )
        }
    }

    private companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}
