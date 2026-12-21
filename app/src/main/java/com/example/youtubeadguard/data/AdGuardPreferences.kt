package com.example.youtubeadguard.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Persistent preferences and counters for YouTube AdGuard.
 * All data stays strictly on-device.
 */
class AdGuardPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var autoSkipEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP, value).apply()

    var autoMuteEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MUTE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_MUTE, value).apply()

    var dismissOverlaysEnabled: Boolean
        get() = prefs.getBoolean(KEY_DISMISS_OVERLAYS, true)
        set(value) = prefs.edit().putBoolean(KEY_DISMISS_OVERLAYS, value).apply()

    var useGestureFallback: Boolean
        get() = prefs.getBoolean(KEY_GESTURE_FALLBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_GESTURE_FALLBACK, value).apply()

    var showSkipToast: Boolean
        get() = prefs.getBoolean(KEY_SHOW_TOAST, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_TOAST, value).apply()

    var wasMutedByService: Boolean
        get() = prefs.getBoolean(KEY_WAS_MUTED_BY_SERVICE, false)
        set(value) = prefs.edit().putBoolean(KEY_WAS_MUTED_BY_SERVICE, value).apply()

    var adsSkippedCount: Int
        get() = prefs.getInt(KEY_ADS_SKIPPED, 0)
        private set(value) = prefs.edit().putInt(KEY_ADS_SKIPPED, value).apply()

    var adsMutedCount: Int
        get() = prefs.getInt(KEY_ADS_MUTED, 0)
        private set(value) = prefs.edit().putInt(KEY_ADS_MUTED, value).apply()

    var totalMutedSeconds: Long
        get() = prefs.getLong(KEY_MUTED_SECONDS, 0L)
        private set(value) = prefs.edit().putLong(KEY_MUTED_SECONDS, value).apply()

    fun incrementAdsSkipped(): Int {
        val next = adsSkippedCount + 1
        adsSkippedCount = next
        return next
    }

    fun incrementAdsMuted(): Int {
        val next = adsMutedCount + 1
        adsMutedCount = next
        return next
    }

    fun addMutedSeconds(seconds: Long): Long {
        if (seconds <= 0L) return totalMutedSeconds
        val next = totalMutedSeconds + seconds
        totalMutedSeconds = next
        return next
    }

    fun resetStats() {
        prefs.edit()
            .putInt(KEY_ADS_SKIPPED, 0)
            .putInt(KEY_ADS_MUTED, 0)
            .putLong(KEY_MUTED_SECONDS, 0L)
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "youtube_adguard_prefs"

        const val KEY_ENABLED = "enabled"
        const val KEY_AUTO_SKIP = "auto_skip"
        const val KEY_AUTO_MUTE = "auto_mute"
        const val KEY_DISMISS_OVERLAYS = "dismiss_overlays"
        const val KEY_GESTURE_FALLBACK = "gesture_fallback"
        const val KEY_SHOW_TOAST = "show_toast"
        const val KEY_WAS_MUTED_BY_SERVICE = "was_muted_by_service"
        const val KEY_ADS_SKIPPED = "ads_skipped_count"
        const val KEY_ADS_MUTED = "ads_muted_count"
        const val KEY_MUTED_SECONDS = "total_muted_seconds"
    }
}
