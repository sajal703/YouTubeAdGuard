package com.example.youtubeadguard.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory live status shared between [com.example.youtubeadguard.service.YouTubeAdGuardService]
 * and the companion dashboard UI.
 */
object ServiceState {

    data class Snapshot(
        val isServiceConnected: Boolean = false,
        val isYouTubeOpen: Boolean = false,
        val isAdDetected: Boolean = false,
        val isMutedByGuard: Boolean = false,
        val lastActionSummary: String? = null
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _state.update {
            if (!connected) {
                Snapshot(isServiceConnected = false)
            } else {
                it.copy(isServiceConnected = true)
            }
        }
    }

    fun setYouTubeOpen(open: Boolean) {
        _state.update {
            if (!open) {
                it.copy(isYouTubeOpen = false, isAdDetected = false, isMutedByGuard = false)
            } else {
                it.copy(isYouTubeOpen = true)
            }
        }
    }

    fun setAdState(adDetected: Boolean, mutedByGuard: Boolean) {
        _state.update {
            it.copy(isAdDetected = adDetected, isMutedByGuard = mutedByGuard)
        }
    }

    fun recordAction(summary: String) {
        _state.update { it.copy(lastActionSummary = summary) }
    }
}
