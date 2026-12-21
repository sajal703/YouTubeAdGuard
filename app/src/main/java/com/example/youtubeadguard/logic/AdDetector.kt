package com.example.youtubeadguard.logic

/**
 * Pure Kotlin detection rules for identifying YouTube ad UI elements.
 * Decoupled from Android framework classes so rules are fast and easy to unit-test.
 */
object AdDetector {

    const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    /** Known YouTube Android resource IDs for the "Skip Ad" button across app versions. */
    val SKIP_BUTTON_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/skip_ad_button",
        "$YOUTUBE_PACKAGE:id/skip_ad_button_container",
        "$YOUTUBE_PACKAGE:id/skip_ad_button_text",
        "$YOUTUBE_PACKAGE:id/modern_skip_ad_text"
    )

    /** Known YouTube Android resource IDs indicating an ad is actively playing. */
    val AD_INDICATOR_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/ad_progress_text",
        "$YOUTUBE_PACKAGE:id/ad_badge",
        "$YOUTUBE_PACKAGE:id/ad_attribution",
        "$YOUTUBE_PACKAGE:id/ad_countdown_text",
        "$YOUTUBE_PACKAGE:id/player_ad_overlay",
        "$YOUTUBE_PACKAGE:id/ad_overlay",
        "$YOUTUBE_PACKAGE:id/ad_info_icon",
        "$YOUTUBE_PACKAGE:id/ad_cta_button"
    )

    /** Conservative list of resource IDs specifically for dismissible ad promo overlays. */
    val AD_DISMISS_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/ad_dismiss_button",
        "$YOUTUBE_PACKAGE:id/skip_ad_overlay_close_button"
    )

    /** Fallback close button ID checked only when an ad indicator is confirmed visible. */
    const val CONTEXTUAL_CLOSE_BUTTON_ID = "$YOUTUBE_PACKAGE:id/close_button"

    /**
     * Exact anchored patterns for clickable Skip buttons.
     * Avoids matching normal video titles/comments containing the word "skip".
     */
    private val SKIP_TEXT_PATTERNS = listOf(
        Regex("^skip$", RegexOption.IGNORE_CASE),
        Regex("^skip\\s+ad(s)?$", RegexOption.IGNORE_CASE),
        Regex("^skip\\s+video$", RegexOption.IGNORE_CASE)
    )

    /**
     * Short overlay label patterns that indicate an ad is playing (including unskippable
     * countdowns such as "Skip in 5" or "Ad 1 of 2").
     */
    private val AD_LABEL_PATTERNS = listOf(
        Regex("^sponsored$", RegexOption.IGNORE_CASE),
        Regex("^ad\\s+\\d+\\s+of\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^ad\\s*[•·]\\s*\\d+:\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^video\\s+will\\s+play\\s+after\\s+ad(s)?.*$", RegexOption.IGNORE_CASE),
        Regex("^skip(\\s+ad)?\\s+in\\s+\\d+.*$", RegexOption.IGNORE_CASE)
    )

    /** Optional conservative labels for dismissible ad overlay close buttons. */
    private val DISMISS_LABEL_PATTERNS = listOf(
        Regex("^dismiss$", RegexOption.IGNORE_CASE),
        Regex("^close\\s+ad$", RegexOption.IGNORE_CASE)
    )

    /** Max label length considered during text heuristics to ignore titles/descriptions. */
    private const val MAX_HEURISTIC_LABEL_LENGTH = 48

    /**
     * Lightweight representation of a UI node inspected during tree traversal.
     */
    data class NodeDescriptor(
        val packageName: String?,
        val viewId: String?,
        val text: String?,
        val contentDescription: String?,
        val isClickable: Boolean,
        val isVisibleToUser: Boolean = true
    )

    /**
     * Returns true if the event package matches the official YouTube Android app.
     */
    fun isYouTubePackage(packageName: CharSequence?): Boolean {
        return packageName?.toString() == YOUTUBE_PACKAGE
    }

    /**
     * Returns true if the node looks like an active "Skip Ad" button.
     * Note: Texts such as "Skip in 5" intentionally return false so we only click
     * once the button is actually skippable.
     */
    fun isSkipButton(node: NodeDescriptor): Boolean {
        if (!isYouTubePackage(node.packageName) || !node.isVisibleToUser) return false

        val normalizedText = normalize(node.text)
        val normalizedDesc = normalize(node.contentDescription)

        // If text clearly says it's still counting down ("Skip in 5"), do not click yet.
        if (normalizedText != null && isCountdownText(normalizedText)) return false
        if (normalizedDesc != null && isCountdownText(normalizedDesc)) return false

        // Prefer matching known resource IDs.
        if (node.viewId != null && node.viewId in SKIP_BUTTON_VIEW_IDS) {
            return true
        }

        // Otherwise fall back to anchored text/content-description matching.
        return matchesAny(normalizedText, SKIP_TEXT_PATTERNS) ||
            matchesAny(normalizedDesc, SKIP_TEXT_PATTERNS)
    }

    /**
     * Returns true if the node clearly indicates that a video ad is currently playing.
     */
    fun isAdIndicator(node: NodeDescriptor): Boolean {
        if (!isYouTubePackage(node.packageName) || !node.isVisibleToUser) return false

        if (node.viewId != null && node.viewId in AD_INDICATOR_VIEW_IDS) {
            return true
        }

        // A visible skip button (including countdown) also confirms an ad is playing.
        if (node.viewId != null && node.viewId in SKIP_BUTTON_VIEW_IDS) {
            return true
        }

        val normalizedText = normalize(node.text)
        val normalizedDesc = normalize(node.contentDescription)

        return matchesAny(normalizedText, AD_LABEL_PATTERNS) ||
            matchesAny(normalizedDesc, AD_LABEL_PATTERNS) ||
            matchesAny(normalizedText, SKIP_TEXT_PATTERNS) ||
            matchesAny(normalizedDesc, SKIP_TEXT_PATTERNS)
    }

    /**
     * Returns true if the node is a dismiss button belonging to a confirmed ad overlay.
     * When [adContextConfirmed] is false, only strictly ad-specific IDs match.
     */
    fun isAdDismissButton(node: NodeDescriptor, adContextConfirmed: Boolean): Boolean {
        if (!isYouTubePackage(node.packageName) || !node.isVisibleToUser) return false

        if (node.viewId != null && node.viewId in AD_DISMISS_VIEW_IDS) {
            return true
        }

        if (!adContextConfirmed) return false

        if (node.viewId == CONTEXTUAL_CLOSE_BUTTON_ID) {
            return true
        }

        val normalizedDesc = normalize(node.contentDescription)
        return matchesAny(normalizedDesc, DISMISS_LABEL_PATTERNS)
    }

    /**
     * Returns true if the cooldown interval has elapsed since the previous action.
     */
    fun shouldRunAction(lastActionTimeMs: Long, nowMs: Long, cooldownMs: Long): Boolean {
        if (lastActionTimeMs <= 0L) return true
        return (nowMs - lastActionTimeMs) >= cooldownMs
    }

    private fun isCountdownText(value: String): Boolean {
        return value.length <= MAX_HEURISTIC_LABEL_LENGTH &&
            Regex("^skip(\\s+ad)?\\s+in\\s+\\d+.*$", RegexOption.IGNORE_CASE).matches(value)
    }

    private fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().replace(Regex("\\s+"), " ")
        return if (trimmed.length <= MAX_HEURISTIC_LABEL_LENGTH) trimmed else null
    }

    private fun matchesAny(value: String?, patterns: List<Regex>): Boolean {
        if (value == null) return false
        return patterns.any { it.matches(value) }
    }
}
