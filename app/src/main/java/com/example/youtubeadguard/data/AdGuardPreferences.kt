package com.example.youtubeadguard.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

/**
 * Persistent preferences and Today + All-Time counters for YouTube AdGuard.
 * All data stays strictly on-device.
 */
class AdGuardPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            val editor = prefs.edit().putBoolean(KEY_ENABLED, value)
            if (value) {
                editor.putLong(KEY_PAUSED_UNTIL, 0L)
            }
            editor.apply()
        }

    var pausedUntilEpochMs: Long
        get() = prefs.getLong(KEY_PAUSED_UNTIL, 0L)
        private set(value) = prefs.edit().putLong(KEY_PAUSED_UNTIL, value).apply()

    /**
     * True when the master switch is ON and no temporary pause timer is active.
     */
    val isEffectivelyEnabled: Boolean
        get() = isEnabled && !isTemporarilyPaused

    val isTemporarilyPaused: Boolean
        get() {
            val until = pausedUntilEpochMs
            if (until <= 0L) return false
            if (System.currentTimeMillis() >= until) {
                pausedUntilEpochMs = 0L
                return false
            }
            return true
        }

    val remainingPauseMinutes: Int
        get() {
            val remainingMs = pausedUntilEpochMs - System.currentTimeMillis()
            if (remainingMs <= 0L) return 0
            return ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        }

    fun pauseForMinutes(minutes: Int) {
        if (minutes <= 0) {
            resumeNow()
            return
        }
        val until = System.currentTimeMillis() + minutes * 60_000L
        pausedUntilEpochMs = until
    }

    fun resumeNow() {
        prefs.edit()
            .putBoolean(KEY_ENABLED, true)
            .putLong(KEY_PAUSED_UNTIL, 0L)
            .apply()
    }

    var autoSkipEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP, value).apply()

    var autoMuteEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MUTE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_MUTE, value).apply()

    var autoSkipShortsAdsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP_SHORTS_ADS, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP_SHORTS_ADS, value).apply()

    var dismissOverlaysEnabled: Boolean
        get() = prefs.getBoolean(KEY_DISMISS_OVERLAYS, true)
        set(value) = prefs.edit().putBoolean(KEY_DISMISS_OVERLAYS, value).apply()

    var useGestureFallback: Boolean
        get() = prefs.getBoolean(KEY_GESTURE_FALLBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_GESTURE_FALLBACK, value).apply()

    var showSkipToast: Boolean
        get() = prefs.getBoolean(KEY_SHOW_TOAST, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_TOAST, value).apply()

    var diagnosticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_DIAGNOSTICS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_DIAGNOSTICS_ENABLED, value).apply()

    var pipEnabled: Boolean
        get() = prefs.getBoolean(KEY_PIP_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_PIP_ENABLED, value).apply()

    var backgroundPlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_BACKGROUND_PLAY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BACKGROUND_PLAY_ENABLED, value).apply()

    var wasMutedByService: Boolean
        get() = prefs.getBoolean(KEY_WAS_MUTED_BY_SERVICE, false)
        set(value) = prefs.edit().putBoolean(KEY_WAS_MUTED_BY_SERVICE, value).apply()

    val adsSkippedCount: Int
        get() = prefs.getInt(KEY_ADS_SKIPPED, 0)

    val adsMutedCount: Int
        get() = prefs.getInt(KEY_ADS_MUTED, 0)

    val totalMutedSeconds: Long
        get() = prefs.getLong(KEY_MUTED_SECONDS, 0L)

    val todaySkippedCount: Int
        get() {
            ensureTodayBucket()
            return prefs.getInt(KEY_TODAY_SKIPPED, 0)
        }

    val todayMutedCount: Int
        get() {
            ensureTodayBucket()
            return prefs.getInt(KEY_TODAY_MUTED, 0)
        }

    val todayMutedSeconds: Long
        get() {
            ensureTodayBucket()
            return prefs.getLong(KEY_TODAY_MUTED_SECONDS, 0L)
        }

    fun incrementAdsSkipped(): Int {
        ensureTodayBucket()
        val nextTotal = prefs.getInt(KEY_ADS_SKIPPED, 0) + 1
        val nextToday = prefs.getInt(KEY_TODAY_SKIPPED, 0) + 1
        prefs.edit()
            .putInt(KEY_ADS_SKIPPED, nextTotal)
            .putInt(KEY_TODAY_SKIPPED, nextToday)
            .apply()
        return nextTotal
    }

    fun incrementAdsMuted(): Int {
        ensureTodayBucket()
        val nextTotal = prefs.getInt(KEY_ADS_MUTED, 0) + 1
        val nextToday = prefs.getInt(KEY_TODAY_MUTED, 0) + 1
        prefs.edit()
            .putInt(KEY_ADS_MUTED, nextTotal)
            .putInt(KEY_TODAY_MUTED, nextToday)
            .apply()
        return nextTotal
    }

    fun addMutedSeconds(seconds: Long): Long {
        if (seconds <= 0L) return totalMutedSeconds
        ensureTodayBucket()
        val nextTotal = prefs.getLong(KEY_MUTED_SECONDS, 0L) + seconds
        val nextToday = prefs.getLong(KEY_TODAY_MUTED_SECONDS, 0L) + seconds
        prefs.edit()
            .putLong(KEY_MUTED_SECONDS, nextTotal)
            .putLong(KEY_TODAY_MUTED_SECONDS, nextToday)
            .apply()
        return nextTotal
    }

    fun resetStats() {
        prefs.edit()
            .putInt(KEY_ADS_SKIPPED, 0)
            .putInt(KEY_ADS_MUTED, 0)
            .putLong(KEY_MUTED_SECONDS, 0L)
            .putInt(KEY_TODAY_SKIPPED, 0)
            .putInt(KEY_TODAY_MUTED, 0)
            .putLong(KEY_TODAY_MUTED_SECONDS, 0L)
            .putInt(KEY_STATS_DAY, currentDayKey())
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun ensureTodayBucket() {
        val today = currentDayKey()
        if (prefs.getInt(KEY_STATS_DAY, 0) != today) {
            prefs.edit()
                .putInt(KEY_STATS_DAY, today)
                .putInt(KEY_TODAY_SKIPPED, 0)
                .putInt(KEY_TODAY_MUTED, 0)
                .putLong(KEY_TODAY_MUTED_SECONDS, 0L)
                .apply()
        }
    }

    private fun currentDayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 10_000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    companion object {
        private const val PREFS_NAME = "youtube_adguard_prefs"

        const val KEY_ENABLED = "enabled"
        const val KEY_PAUSED_UNTIL = "paused_until_epoch_ms"
        const val KEY_AUTO_SKIP = "auto_skip"
        const val KEY_AUTO_MUTE = "auto_mute"
        const val KEY_AUTO_SKIP_SHORTS_ADS = "auto_skip_shorts_ads"
        const val KEY_DISMISS_OVERLAYS = "dismiss_overlays"
        const val KEY_GESTURE_FALLBACK = "gesture_fallback"
        const val KEY_SHOW_TOAST = "show_toast"
        const val KEY_DIAGNOSTICS_ENABLED = "diagnostics_enabled"
        const val KEY_PIP_ENABLED = "pip_enabled"
        const val KEY_BACKGROUND_PLAY_ENABLED = "background_play_enabled"
        const val KEY_WAS_MUTED_BY_SERVICE = "was_muted_by_service"
        const val KEY_ADS_SKIPPED = "ads_skipped_count"
        const val KEY_ADS_MUTED = "ads_muted_count"
        const val KEY_MUTED_SECONDS = "total_muted_seconds"
        const val KEY_STATS_DAY = "stats_day_key"
        const val KEY_TODAY_SKIPPED = "today_skipped_count"
        const val KEY_TODAY_MUTED = "today_muted_count"
        const val KEY_TODAY_MUTED_SECONDS = "today_muted_seconds"
    }
}
