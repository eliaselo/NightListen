package com.elajazz.nightlisten

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NightListenTest {
    private val watch = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    @Test
    fun findsTheVideoInEveryKindOfLink() {
        listOf(
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ&t=5s",
            "youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ?feature=share",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "Sunday sermon https://youtu.be/dQw4w9WgXcQ"
        ).forEach { assertEquals(it, watch, YouTubeLink.find(it)) }
    }

    @Test
    fun rejectsOtherText() {
        listOf("", "hello", "https://example.com/watch?v=dQw4w9WgXcQ", "https://notyoutube.com/watch?v=dQw4w9WgXcQ")
            .forEach { assertNull(it, YouTubeLink.find(it)) }
    }

    @Test
    fun writesByteRanges() {
        assertEquals("100-149", YouTubeData.byteRange(100, 50))
        assertEquals("100-", YouTubeData.byteRange(100, C.LENGTH_UNSET.toLong()))
        assertNull(YouTubeData.byteRange(0, C.LENGTH_UNSET.toLong()))
    }

    @Test
    fun writesTimes() {
        assertEquals("01:05", clock(65_000))
        assertEquals("1:01:05", clock(3_665_000))
    }
}
