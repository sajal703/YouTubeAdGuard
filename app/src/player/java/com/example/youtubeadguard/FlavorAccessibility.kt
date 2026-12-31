package com.example.youtubeadguard

import android.content.Context

/**
 * Player-only flavor stub — does not include or reference any AccessibilityService.
 */
object FlavorAccessibility {
    fun isEnabled(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = false
}
