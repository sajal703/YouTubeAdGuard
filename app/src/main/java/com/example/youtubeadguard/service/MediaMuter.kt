package com.example.youtubeadguard.service

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import com.example.youtubeadguard.data.AdGuardPreferences

/**
 * Safely mutes and restores Android media volume during YouTube ads.
 *
 * Respects manual user mute/unmute actions:
 * - Never marks a session as muted-by-service if the user had already muted media.
 * - Never forces unmute if the user already manually unmuted during an ad.
 * - Clears tracking immediately if the user manually raises volume mid-ad.
 * - Persists a recovery flag so audio is restored if the service restarts mid-ad.
 */
class MediaMuter(
    context: Context,
    private val prefs: AdGuardPreferences
) {

    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    var isMutedByUs: Boolean = false
        private set

    private var muteStartedAtMs: Long = 0L

    /**
     * Mutes media audio if it is currently audible.
     * Returns true if this call actually muted the audio stream.
     */
    fun muteForAd(): Boolean {
        if (isMutedByUs) return false

        val alreadyMuted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

        if (alreadyMuted) {
            return false
        }

        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        isMutedByUs = true
        muteStartedAtMs = SystemClock.elapsedRealtime()
        prefs.wasMutedByService = true
        prefs.incrementAdsMuted()
        return true
    }

    /**
     * Detects if the user manually unmuted media volume while we believed it was muted.
     * If so, clears our tracking flag and records the elapsed muted seconds so the
     * watchdog can stop immediately without fighting the user.
     */
    fun syncIfUserUnmuted(): Boolean {
        if (!isMutedByUs) return false
        if (!audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
            val elapsed = elapsedMutedSeconds()
            clearState(elapsed)
            return true
        }
        return false
    }

    /**
     * Restores media audio if we previously muted it.
     * Returns the number of seconds the ad was muted, or 0 if no unmute was performed.
     */
    fun unmuteIfNeeded(): Long {
        if (!isMutedByUs) return 0L

        val elapsedSeconds = elapsedMutedSeconds()

        if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }

        clearState(elapsedSeconds)
        return elapsedSeconds
    }

    /**
     * If the app or system killed the service while an ad was muted, restore media volume
     * when the service reconnects.
     */
    fun recoverIfStuckMuted() {
        if (prefs.wasMutedByService) {
            if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE,
                    0
                )
            }
            clearState(0L)
        }
    }

    private fun elapsedMutedSeconds(): Long {
        return if (muteStartedAtMs > 0L) {
            ((SystemClock.elapsedRealtime() - muteStartedAtMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    private fun clearState(elapsedSeconds: Long) {
        isMutedByUs = false
        muteStartedAtMs = 0L
        prefs.wasMutedByService = false
        if (elapsedSeconds > 0L) {
            prefs.addMutedSeconds(elapsedSeconds)
        }
    }
}
