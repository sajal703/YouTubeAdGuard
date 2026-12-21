package com.example.youtubeadguard.logic

import com.example.youtubeadguard.logic.AdDetector.NodeDescriptor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdDetectorTest {

    private val yt = AdDetector.YOUTUBE_PACKAGE

    @Test
    fun isYouTubePackage_acceptsOnlyOfficialPackage() {
        assertTrue(AdDetector.isYouTubePackage("com.google.android.youtube"))
        assertFalse(AdDetector.isYouTubePackage("com.android.chrome"))
        assertFalse(AdDetector.isYouTubePackage("com.google.android.youtube.music"))
        assertFalse(AdDetector.isYouTubePackage(null))
        assertFalse(AdDetector.isYouTubePackage(""))
    }

    @Test
    fun isSkipButton_matchesKnownSkipButtonIdsAndTexts() {
        assertTrue(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = "$yt:id/skip_ad_button",
                    text = null,
                    contentDescription = "Skip ad",
                    isClickable = true
                )
            )
        )
        assertTrue(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Skip",
                    contentDescription = null,
                    isClickable = true
                )
            )
        )
        assertTrue(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Skip   Ads",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        assertTrue(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = null,
                    contentDescription = "Skip video",
                    isClickable = true
                )
            )
        )
    }

    @Test
    fun isSkipButton_rejectsCountdownNonYouTubeInvisibleAndVideoTitles() {
        // Still counting down — must not click yet.
        assertFalse(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = "$yt:id/skip_ad_button_text",
                    text = "Skip in 5",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        // Other app package must be ignored.
        assertFalse(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = "com.example.other",
                    viewId = null,
                    text = "Skip ad",
                    contentDescription = null,
                    isClickable = true
                )
            )
        )
        // Invisible nodes must be ignored.
        assertFalse(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = "$yt:id/skip_ad_button",
                    text = "Skip ad",
                    contentDescription = null,
                    isClickable = true,
                    isVisibleToUser = false
                )
            )
        )
        // Normal video title containing "skip" must not match.
        assertFalse(
            AdDetector.isSkipButton(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Why you should never skip leg day",
                    contentDescription = null,
                    isClickable = true
                )
            )
        )
    }

    @Test
    fun isAdIndicator_detectsAdIdsCountdownsAndLabels() {
        assertTrue(
            AdDetector.isAdIndicator(
                NodeDescriptor(
                    packageName = yt,
                    viewId = "$yt:id/ad_progress_text",
                    text = null,
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        assertTrue(
            AdDetector.isAdIndicator(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Skip in 4",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        assertTrue(
            AdDetector.isAdIndicator(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Ad 1 of 2",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        assertTrue(
            AdDetector.isAdIndicator(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "Sponsored",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
        assertFalse(
            AdDetector.isAdIndicator(
                NodeDescriptor(
                    packageName = yt,
                    viewId = null,
                    text = "How Sponsored Posts Work on YouTube",
                    contentDescription = null,
                    isClickable = false
                )
            )
        )
    }

    @Test
    fun isAdDismissButton_respectsAdContextGuard() {
        val genericClose = NodeDescriptor(
            packageName = yt,
            viewId = AdDetector.CONTEXTUAL_CLOSE_BUTTON_ID,
            text = null,
            contentDescription = "Close",
            isClickable = true
        )
        val explicitAdDismiss = NodeDescriptor(
            packageName = yt,
            viewId = "$yt:id/ad_dismiss_button",
            text = null,
            contentDescription = "Dismiss",
            isClickable = true
        )

        // Generic close must NOT match outside a confirmed ad context.
        assertFalse(AdDetector.isAdDismissButton(genericClose, adContextConfirmed = false))
        assertTrue(AdDetector.isAdDismissButton(genericClose, adContextConfirmed = true))

        // Explicit ad dismiss ID always matches inside YouTube.
        assertTrue(AdDetector.isAdDismissButton(explicitAdDismiss, adContextConfirmed = false))
    }

    @Test
    fun shouldRunAction_enforcesCooldownInterval() {
        assertTrue(AdDetector.shouldRunAction(lastActionTimeMs = 0L, nowMs = 100L, cooldownMs = 600L))
        assertFalse(AdDetector.shouldRunAction(lastActionTimeMs = 1000L, nowMs = 1599L, cooldownMs = 600L))
        assertTrue(AdDetector.shouldRunAction(lastActionTimeMs = 1000L, nowMs = 1600L, cooldownMs = 600L))
    }
}
