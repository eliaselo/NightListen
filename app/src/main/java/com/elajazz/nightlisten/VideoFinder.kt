package com.elajazz.nightlisten

import android.util.Base64
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeOtfDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

/** The sound of a video, and its picture apart, so that the picture can be left out. */
class Found(val sound: MediaItem, val picture: MediaItem?, val duration: Long)

/**
 * Turns a YouTube link into something the player can play.
 *
 * As in WizeStream's PlaybackResolver, each stream is described by a small DASH manifest, so the
 * player asks YouTube for short pieces. Asking for one endless piece gets slowed down or refused.
 */
object VideoFinder {
    private const val SHARPEST = 720 // Sharp enough for a phone, and saves data

    /** Uses the network, so never call this on the main thread. */
    fun find(url: String): Found {
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val metadata = MediaMetadata.Builder()
            .setTitle(info.name)
            .setArtist(info.uploaderName)
            .setDurationMs(info.duration.coerceAtLeast(0) * 1000)
            .setArtworkUri(info.thumbnails.maxByOrNull { it.height }?.url?.toUri())
            .build()
        val item = MediaItem.Builder().setMediaId(url).setMediaMetadata(metadata)

        val isLive = info.streamType == StreamType.LIVE_STREAM ||
            info.streamType == StreamType.AUDIO_LIVE_STREAM
        if (isLive) {
            if (info.hlsUrl.isNullOrEmpty()) {
                throw ContentNotAvailableException("This live stream cannot be played")
            }
            val live = item.setUri(info.hlsUrl).setMimeType(MimeTypes.APPLICATION_M3U8).build()
            return Found(live, null, 0) // Sound and picture come together
        }

        val sound = pickSound(info.audioStreams)
            ?: throw ContentNotAvailableException("No sound found for this video")
        return Found(
            item.manifest(manifestFor(info, sound, sound.itagItem)),
            pickPicture(info.videoOnlyStreams)?.let {
                MediaItem.Builder().manifest(manifestFor(info, it, it.itagItem))
            },
            info.duration * 1000
        )
    }

    private fun MediaItem.Builder.manifest(text: String): MediaItem {
        val coded = Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
        return setUri("data:${MimeTypes.APPLICATION_MPD};base64,$coded")
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .build()
    }

    /** The original voice rather than a dubbed one, then the best quality. */
    private fun pickSound(streams: List<AudioStream>): AudioStream? = streams
        .filter { it.isUrl && it.itagItem != null && it.deliveryMethod != DeliveryMethod.HLS }
        .sortedWith(
            compareByDescending<AudioStream> {
                it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
            }.thenByDescending { it.averageBitrate }
        )
        .firstOrNull()

    /** H.264 first, because every phone can show it without draining the battery. */
    private fun pickPicture(streams: List<VideoStream>): VideoStream? = streams
        .filter {
            it.isUrl && it.itagItem != null && it.deliveryMethod != DeliveryMethod.HLS &&
                it.height in 1..SHARPEST
        }
        .sortedWith(
            compareByDescending<VideoStream> { it.codec?.startsWith("avc1") == true }
                .thenByDescending { it.height }
                .thenBy { it.fps }
        )
        .firstOrNull()

    private fun manifestFor(info: StreamInfo, stream: Stream, itag: ItagItem?): String {
        requireNotNull(itag)
        return when {
            info.streamType == StreamType.POST_LIVE_STREAM ||
                info.streamType == StreamType.POST_LIVE_AUDIO_STREAM ->
                YoutubePostLiveStreamDvrDashManifestCreator.fromPostLiveStreamDvrStreamingUrl(
                    stream.content, itag, itag.targetDurationSec, info.duration
                )

            stream.deliveryMethod == DeliveryMethod.DASH ->
                YoutubeOtfDashManifestCreator.fromOtfStreamingUrl(stream.content, itag, info.duration)

            else ->
                YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(
                    stream.content, itag, info.duration
                )
        }
    }
}
