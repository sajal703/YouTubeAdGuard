package com.example.youtubeadguard.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeUrlParserTest {

    @Test
    fun extractMobileYouTubeUrl_handlesShortAndFullLinksInSharedText() {
        assertEquals(
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeUrlParser.extractMobileYouTubeUrl(
                "Check out this video https://youtu.be/dQw4w9WgXcQ?si=abc123"
            )
        )
        assertEquals(
            "https://m.youtube.com/watch?v=abc123XYZ",
            YouTubeUrlParser.extractMobileYouTubeUrl(
                "https://www.youtube.com/watch?v=abc123XYZ"
            )
        )
        assertEquals(
            "https://m.youtube.com/shorts/shortId123",
            YouTubeUrlParser.extractMobileYouTubeUrl(
                "https://youtube.com/shorts/shortId123"
            )
        )
    }

    @Test
    fun normalizeToMobileUrl_rejectsUnsafeAndNonYouTubeUrls() {
        assertNull(YouTubeUrlParser.normalizeToMobileUrl("javascript:alert(1)"))
        assertNull(YouTubeUrlParser.normalizeToMobileUrl("file:///etc/passwd"))
        assertNull(YouTubeUrlParser.normalizeToMobileUrl("https://evil.example/watch?v=123456"))
        assertNull(YouTubeUrlParser.normalizeToMobileUrl("https://evilyoutube.com/watch?v=123456"))
        assertNull(YouTubeUrlParser.normalizeToMobileUrl("not a url"))
    }

    @Test
    fun isVideoPage_distinguishesPlayablePagesFromHome() {
        assertTrue(YouTubeUrlParser.isVideoPage("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeUrlParser.isVideoPage("https://m.youtube.com/shorts/abc123"))
        assertTrue(YouTubeUrlParser.isVideoPage("https://m.youtube.com/live/xyz789"))
        assertTrue(YouTubeUrlParser.isVideoPage("https://youtu.be/dQw4w9WgXcQ"))

        assertFalse(YouTubeUrlParser.isVideoPage("https://m.youtube.com/"))
        assertFalse(YouTubeUrlParser.isVideoPage("https://m.youtube.com/feed/subscriptions"))
        assertFalse(YouTubeUrlParser.isVideoPage("https://evil.com/watch?v=123456"))
    }
}
