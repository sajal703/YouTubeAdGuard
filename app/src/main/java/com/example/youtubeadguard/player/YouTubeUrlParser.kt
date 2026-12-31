package com.example.youtubeadguard.player

import java.net.URI

/**
 * Pure Kotlin helper for safely extracting and validating YouTube URLs
 * shared from the official YouTube app or opened in the built-in player.
 */
object YouTubeUrlParser {

    const val MOBILE_HOME_URL = "https://m.youtube.com/"

    private val URL_EXTRACT_REGEX = Regex("https?://[^\\s<>\"']+")
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be"
    )

    /**
     * Extracts the first valid YouTube URL from arbitrary shared text (such as
     * `"Watch this https://youtu.be/abc123?si=..."`) and normalizes it to `m.youtube.com`.
     * Returns null if no safe YouTube URL is found.
     */
    fun extractMobileYouTubeUrl(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null

        val match = URL_EXTRACT_REGEX.find(rawInput.trim()) ?: return null
        val candidate = match.value.trimEnd('.', ',', ')', ']', ';')
        return normalizeToMobileUrl(candidate)
    }

    /**
     * Validates that [url] uses http/https on a YouTube domain and normalizes it
     * to `https://m.youtube.com/...`.
     */
    fun normalizeToMobileUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null

        val host = uri.host?.lowercase() ?: return null
        if (host !in ALLOWED_HOSTS) return null

        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery

        // Short share links: https://youtu.be/<videoId>
        if (host == "youtu.be" || host == "www.youtu.be") {
            val videoId = path.trim('/').substringBefore('/')
            if (videoId.isBlank() || !isValidId(videoId)) return null
            return "https://m.youtube.com/watch?v=$videoId"
        }

        // Preserve watch / shorts / live paths on m.youtube.com
        val normalizedPath = if (path.isBlank()) "/" else path
        return buildString {
            append("https://m.youtube.com")
            append(normalizedPath)
            if (!query.isNullOrBlank()) {
                append('?')
                append(query)
            }
        }
    }

    /**
     * Returns true when [url] represents a playable YouTube video or Short page
     * (used to trigger automatic Picture-in-Picture when pressing Home).
     */
    fun isVideoPage(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in ALLOWED_HOSTS) return false
        val path = uri.rawPath.orEmpty().lowercase()
        val query = uri.rawQuery.orEmpty().lowercase()

        return (path.startsWith("/watch") && query.contains("v=")) ||
            path.startsWith("/shorts/") ||
            path.startsWith("/live/") ||
            (host == "youtu.be" && path.trim('/').isNotBlank())
    }

    private fun isValidId(id: String): Boolean {
        return id.length in 6..20 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }
}
