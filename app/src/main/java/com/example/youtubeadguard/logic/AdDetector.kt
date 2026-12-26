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

    /** Known YouTube Android resource IDs indicating the user is currently in the Shorts feed. */
    val SHORTS_CONTAINER_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/reel_player_page_container",
        "$YOUTUBE_PACKAGE:id/reel_watch_fragment_root",
        "$YOUTUBE_PACKAGE:id/reel_recycler"
    )

    /** Resource IDs specifically attached to sponsored / ad Shorts cards. */
    val SHORTS_AD_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/reel_ad_badge",
        "$YOUTUBE_PACKAGE:id/reel_sponsored_badge",
        "$YOUTUBE_PACKAGE:id/reel_ad_overlay"
    )

    /** Conservative list of resource IDs specifically for dismissible ad promo overlays. */
    val AD_DISMISS_VIEW_IDS = listOf(
        "$YOUTUBE_PACKAGE:id/ad_dismiss_button",
        "$YOUTUBE_PACKAGE:id/skip_ad_overlay_close_button"
    )

    /** Fallback close button ID checked only when an ad indicator is confirmed visible. */
    const val CONTEXTUAL_CLOSE_BUTTON_ID = "$YOUTUBE_PACKAGE:id/close_button"

    /**
     * Exact anchored multi-language patterns for clickable Skip buttons.
     * Avoids matching normal video titles/comments containing the word "skip".
     */
    private val SKIP_TEXT_PATTERNS = listOf(
        // English
        Regex("^skip$", RegexOption.IGNORE_CASE),
        Regex("^skip\\s+ad(s)?$", RegexOption.IGNORE_CASE),
        Regex("^skip\\s+video$", RegexOption.IGNORE_CASE),
        // Hindi
        Regex("^स्किप$"),
        Regex("^विज्ञापन\\s+छोड़ें$"),
        Regex("^ऐड\\s+स्किप\\s+करें$"),
        // Spanish / Portuguese / Italian
        Regex("^omitir(\\s+anuncio(s)?)?$", RegexOption.IGNORE_CASE),
        Regex("^saltar(\\s+anuncio(s)?)?$", RegexOption.IGNORE_CASE),
        Regex("^pular(\\s+anúncio(s)?)?$", RegexOption.IGNORE_CASE),
        Regex("^salta(\\s+annuncio)?$", RegexOption.IGNORE_CASE),
        // French / German
        Regex("^ignorer(\\s+l['’]?annonce)?$", RegexOption.IGNORE_CASE),
        Regex("^passer(\\s+l['’]?annonce)?$", RegexOption.IGNORE_CASE),
        Regex("^überspringen$", RegexOption.IGNORE_CASE),
        Regex("^werbung\\s+überspringen$", RegexOption.IGNORE_CASE),
        // Indonesian
        Regex("^lewati(\\s+iklan)?$", RegexOption.IGNORE_CASE),
        // Russian
        Regex("^пропустить(\\s+рекламу)?$", RegexOption.IGNORE_CASE),
        // Arabic
        Regex("^تخطي(\\s+الإعلان(ات)?)?$"),
        // Japanese / Korean
        Regex("^スキップ$"),
        Regex("^広告をスキップ$"),
        Regex("^건너뛰기$"),
        Regex("^광고\\s+건너뛰기$")
    )

    /**
     * Multi-language countdown patterns (e.g. "Skip in 5", "Omitir en 5", "5초 후 건너뛰기").
     * When matched, we know an ad is playing but must wait before clicking Skip.
     */
    private val COUNTDOWN_TEXT_PATTERNS = listOf(
        Regex("^skip(\\s+ad)?\\s+in\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^omitir\\s+en\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^saltar\\s+en\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^pular\\s+em\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^salta\\s+tra\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^ignorer\\s+dans\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^überspringen\\s+in\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^lewati\\s+dalam\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^пропустить\\s+через\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^\\d+\\s*सेकंड\\s+में\\s+स्किप.*$"),
        Regex("^\\d+\\s*秒後にスキップ.*$"),
        Regex("^\\d+\\s*초\\s*후\\s*건너뛰기.*$")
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
        // Multi-language "Sponsored" / "Ad" badges
        Regex("^प्रायोजित$"),
        Regex("^विज्ञापन(\\s+\\d+.*)?$"),
        Regex("^patrocinado$", RegexOption.IGNORE_CASE),
        Regex("^anuncio\\s+\\d+\\s+de\\s+\\d+.*$", RegexOption.IGNORE_CASE),
        Regex("^sponsorisé$", RegexOption.IGNORE_CASE),
        Regex("^gesponsert$", RegexOption.IGNORE_CASE),
        Regex("^bersponsor$", RegexOption.IGNORE_CASE),
        Regex("^sponsorizzato$", RegexOption.IGNORE_CASE),
        Regex("^реклама(\\s+\\d+.*)?$", RegexOption.IGNORE_CASE),
        Regex("^إعلان(\\s+ممول)?$"),
        Regex("^スポンサー$"),
        Regex("^広告$"),
        Regex("^광고$")
    )

    /** Strict exact badges used to confirm a Sponsored YouTube Short before swiping past it. */
    private val SPONSORED_SHORTS_BADGE_PATTERNS = listOf(
        Regex("^sponsored$", RegexOption.IGNORE_CASE),
        Regex("^प्रायोजित$"),
        Regex("^patrocinado$", RegexOption.IGNORE_CASE),
        Regex("^sponsorisé$", RegexOption.IGNORE_CASE),
        Regex("^gesponsert$", RegexOption.IGNORE_CASE),
        Regex("^bersponsor$", RegexOption.IGNORE_CASE),
        Regex("^sponsorizzato$", RegexOption.IGNORE_CASE),
        Regex("^スポンサー$"),
        Regex("^광고$")
    )

    /** Optional conservative labels for dismissible ad overlay close buttons. */
    private val DISMISS_LABEL_PATTERNS = listOf(
        Regex("^dismiss$", RegexOption.IGNORE_CASE),
        Regex("^close\\s+ad$", RegexOption.IGNORE_CASE),
        Regex("^cerrar\\s+anuncio$", RegexOption.IGNORE_CASE),
        Regex("^fermer\\s+l['’]?annonce$", RegexOption.IGNORE_CASE)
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

        return matchesAny(normalizedText, COUNTDOWN_TEXT_PATTERNS) ||
            matchesAny(normalizedDesc, COUNTDOWN_TEXT_PATTERNS) ||
            matchesAny(normalizedText, AD_LABEL_PATTERNS) ||
            matchesAny(normalizedDesc, AD_LABEL_PATTERNS) ||
            matchesAny(normalizedText, SKIP_TEXT_PATTERNS) ||
            matchesAny(normalizedDesc, SKIP_TEXT_PATTERNS)
    }

    /**
     * Returns true if the node belongs to a YouTube Shorts player container.
     */
    fun isShortsContainer(node: NodeDescriptor): Boolean {
        if (!isYouTubePackage(node.packageName) || !node.isVisibleToUser) return false
        return node.viewId != null && node.viewId in SHORTS_CONTAINER_VIEW_IDS
    }

    /**
     * Returns true if the node indicates a confirmed Sponsored / Ad card inside Shorts.
     */
    fun isSponsoredShortsAd(node: NodeDescriptor, inShortsContext: Boolean): Boolean {
        if (!isYouTubePackage(node.packageName) || !node.isVisibleToUser) return false
        if (node.viewId != null && node.viewId in SHORTS_AD_VIEW_IDS) {
            return true
        }
        if (!inShortsContext) return false

        val normalizedText = normalize(node.text)
        val normalizedDesc = normalize(node.contentDescription)
        return matchesAny(normalizedText, SPONSORED_SHORTS_BADGE_PATTERNS) ||
            matchesAny(normalizedDesc, SPONSORED_SHORTS_BADGE_PATTERNS)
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
            matchesAny(value, COUNTDOWN_TEXT_PATTERNS)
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
