package com.example.youtubeadguard.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Decoupled state and command bus shared between [PlayerActivity] and
 * [BackgroundPlaybackService].
 */
object PlaybackBridge {

    enum class Command {
        PLAY,
        PAUSE,
        TOGGLE_PLAY_PAUSE,
        STOP
    }

    data class PlaybackSnapshot(
        val isPlaying: Boolean = false,
        val title: String = "YouTube Video",
        val currentUrl: String = YouTubeUrlParser.MOBILE_HOME_URL,
        val isInVideoPage: Boolean = false,
        val isServiceActive: Boolean = false
    )

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 8)
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    fun updatePlayback(isPlaying: Boolean) {
        _state.update { it.copy(isPlaying = isPlaying) }
    }

    fun updateMetadata(title: String?, url: String?) {
        _state.update { current ->
            val safeTitle = title
                ?.removeSuffix(" - YouTube")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: current.title
            val safeUrl = url?.takeIf { it.isNotBlank() } ?: current.currentUrl
            current.copy(
                title = safeTitle,
                currentUrl = safeUrl,
                isInVideoPage = YouTubeUrlParser.isVideoPage(safeUrl)
            )
        }
    }

    fun setServiceActive(active: Boolean) {
        _state.update { it.copy(isServiceActive = active) }
    }

    fun sendCommand(command: Command) {
        _commands.tryEmit(command)
    }

    fun reset() {
        _state.value = PlaybackSnapshot()
    }
}
