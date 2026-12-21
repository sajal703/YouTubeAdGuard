package com.example.youtubeadguard.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.example.youtubeadguard.R
import com.example.youtubeadguard.data.AdGuardPreferences
import com.example.youtubeadguard.data.ServiceState
import com.example.youtubeadguard.logic.AdDetector

/**
 * AccessibilityService strictly scoped to the official YouTube Android app
 * (`com.google.android.youtube`) via `accessibility_service_config.xml`.
 *
 * Behavior:
 * - Sleeps completely when YouTube is closed (OS sends zero events from other apps).
 * - Automatically clicks "Skip Ad" buttons as soon as they become clickable.
 * - Automatically mutes media audio during unskippable ads and restores volume after.
 * - Runs a lightweight 1s watchdog *only while an ad is actively muted* so volume is
 *   immediately restored if the user leaves YouTube or switches apps mid-ad.
 */
class YouTubeAdGuardService : AccessibilityService() {

    private lateinit var prefs: AdGuardPreferences
    private lateinit var mediaMuter: MediaMuter

    private val handler = Handler(Looper.getMainLooper())

    private var lastSkipTimeMs = 0L
    private var lastDismissTimeMs = 0L
    private var isWatchdogRunning = false
    private var isUnmuteScheduled = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                restoreAudioAndGoStandby()
            }
        }
    }

    private val unmuteRunnable = Runnable {
        isUnmuteScheduled = false
        val unmutedSeconds = mediaMuter.unmuteIfNeeded()
        ServiceState.setAdState(adDetected = false, mutedByGuard = false)
        if (unmutedSeconds > 0L) {
            ServiceState.recordAction(getString(R.string.action_unmuted_after_ad, unmutedSeconds))
        }
        stopWatchdog()
    }

    /**
     * Runs every second *only* while this service is holding YouTube muted during an ad.
     * Immediately restores media volume and sleeps if the user exits YouTube or disables protection.
     */
    private val muteWatchdogRunnable = object : Runnable {
        override fun run() {
            if (!mediaMuter.isMutedByUs) {
                isWatchdogRunning = false
                return
            }

            val root = safeRootInActiveWindow()
            val stillInYouTube = AdDetector.isYouTubePackage(root?.packageName)
            val protectionActive = prefs.isEnabled && prefs.autoMuteEnabled

            if (!stillInYouTube || !protectionActive) {
                restoreAudioAndGoStandby()
                return
            }

            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = AdGuardPreferences(this)
        mediaMuter = MediaMuter(this, prefs)
        mediaMuter.recoverIfStuckMuted()

        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        ServiceState.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Defense-in-depth: ignore anything outside the official YouTube app.
        if (!AdDetector.isYouTubePackage(event.packageName)) {
            return
        }

        if (!prefs.isEnabled) {
            restoreAudioAndGoStandby()
            return
        }

        ServiceState.setYouTubeOpen(true)

        val root = safeRootInActiveWindow() ?: return
        if (!AdDetector.isYouTubePackage(root.packageName)) {
            restoreAudioAndGoStandby()
            return
        }

        val scanResult = scanYouTubeWindow(root)
        val nowMs = SystemClock.elapsedRealtime()

        // 1. Auto-click Skip button when available and ready.
        if (prefs.autoSkipEnabled && scanResult.skipNode != null) {
            if (AdDetector.shouldRunAction(lastSkipTimeMs, nowMs, SKIP_COOLDOWN_MS)) {
                val clicked = triggerNodeClick(scanResult.skipNode)
                if (clicked) {
                    lastSkipTimeMs = nowMs
                    prefs.incrementAdsSkipped()
                    ServiceState.recordAction(getString(R.string.action_skipped_ad))
                    if (prefs.showSkipToast) {
                        Toast.makeText(this, R.string.toast_ad_skipped, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        // 2. Dismiss confirmed ad promo overlays conservatively.
        if (prefs.dismissOverlaysEnabled && scanResult.dismissNode != null) {
            if (AdDetector.shouldRunAction(lastDismissTimeMs, nowMs, DISMISS_COOLDOWN_MS)) {
                if (triggerNodeClick(scanResult.dismissNode)) {
                    lastDismissTimeMs = nowMs
                    ServiceState.recordAction(getString(R.string.action_dismissed_overlay))
                }
            }
        }

        // 3. Auto-mute media audio while any ad (skippable or unskippable) is visible.
        if (scanResult.adDetected) {
            cancelScheduledUnmute()
            if (prefs.autoMuteEnabled) {
                val newlyMuted = mediaMuter.muteForAd()
                if (newlyMuted) {
                    ServiceState.recordAction(getString(R.string.action_muted_ad))
                }
                if (mediaMuter.isMutedByUs) {
                    startWatchdogIfNeeded()
                }
            } else {
                mediaMuter.unmuteIfNeeded()
                stopWatchdog()
            }
            ServiceState.setAdState(adDetected = true, mutedByGuard = mediaMuter.isMutedByUs)
        } else {
            if (mediaMuter.isMutedByUs) {
                scheduleUnmute()
            } else {
                ServiceState.setAdState(adDetected = false, mutedByGuard = false)
            }
        }
    }

    override fun onInterrupt() {
        restoreAudioAndGoStandby()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        restoreAudioAndGoStandby()
        ServiceState.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        restoreAudioAndGoStandby()
        ServiceState.setServiceConnected(false)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    private data class ScanResult(
        val skipNode: AccessibilityNodeInfo? = null,
        val dismissNode: AccessibilityNodeInfo? = null,
        val adDetected: Boolean = false
    )

    private fun scanYouTubeWindow(root: AccessibilityNodeInfo): ScanResult {
        var skipNode: AccessibilityNodeInfo? = null
        var dismissNode: AccessibilityNodeInfo? = null
        var adDetected = false

        // Fast pass 1: query known YouTube view IDs directly.
        for (viewId in AdDetector.SKIP_BUTTON_VIEW_IDS) {
            val matches = safeFindByViewId(root, viewId)
            for (node in matches) {
                val desc = node.toDescriptor()
                if (AdDetector.isAdIndicator(desc)) {
                    adDetected = true
                }
                if (skipNode == null && AdDetector.isSkipButton(desc)) {
                    skipNode = node
                }
            }
        }

        if (!adDetected) {
            for (viewId in AdDetector.AD_INDICATOR_VIEW_IDS) {
                val matches = safeFindByViewId(root, viewId)
                if (matches.any { AdDetector.isAdIndicator(it.toDescriptor()) }) {
                    adDetected = true
                    break
                }
            }
        }

        for (viewId in AdDetector.AD_DISMISS_VIEW_IDS) {
            val matches = safeFindByViewId(root, viewId)
            val match = matches.firstOrNull { AdDetector.isAdDismissButton(it.toDescriptor(), adDetected) }
            if (match != null) {
                dismissNode = match
                break
            }
        }

        // Fast pass 2: bounded recursive scan for text-based heuristics when IDs change.
        if (skipNode == null || !adDetected || (dismissNode == null && adDetected)) {
            var visitedNodes = 0
            fun walk(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > MAX_SCAN_DEPTH || visitedNodes >= MAX_SCANNED_NODES) {
                    return
                }
                visitedNodes++

                val descriptor = node.toDescriptor()
                if (!adDetected && AdDetector.isAdIndicator(descriptor)) {
                    adDetected = true
                }
                if (skipNode == null && AdDetector.isSkipButton(descriptor)) {
                    skipNode = node
                }
                if (dismissNode == null && AdDetector.isAdDismissButton(descriptor, adDetected)) {
                    dismissNode = node
                }

                // Short-circuit once we have found everything we need.
                if (skipNode != null && adDetected && dismissNode != null) return

                val count = node.childCount
                for (i in 0 until count) {
                    if (visitedNodes >= MAX_SCANNED_NODES) break
                    val child = runCatching { node.getChild(i) }.getOrNull()
                    walk(child, depth + 1)
                }
            }
            walk(root, 0)
        }

        // Check contextual close button only when an ad overlay is confirmed active.
        if (dismissNode == null && adDetected) {
            val closeMatches = safeFindByViewId(root, AdDetector.CONTEXTUAL_CLOSE_BUTTON_ID)
            dismissNode = closeMatches.firstOrNull {
                AdDetector.isAdDismissButton(it.toDescriptor(), adContextConfirmed = true)
            }
        }

        return ScanResult(
            skipNode = skipNode,
            dismissNode = dismissNode,
            adDetected = adDetected
        )
    }

    private fun triggerNodeClick(node: AccessibilityNodeInfo): Boolean {
        // Walk up to 4 ancestors because YouTube often puts text inside a clickable container.
        var current: AccessibilityNodeInfo? = node
        var steps = 0
        while (current != null && steps < 4) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                break
            }
            current = runCatching { current.parent }.getOrNull()
            steps++
        }

        // Direct click attempt on original node as fallback.
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }

        // Optional gesture tap fallback for custom-drawn Skip overlays.
        if (prefs.useGestureFallback) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (!bounds.isEmpty && bounds.centerX() >= 0 && bounds.centerY() >= 0) {
                return dispatchTap(bounds.exactCenterX(), bounds.exactCenterY())
            }
        }

        return false
    }

    private fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun scheduleUnmute() {
        if (!isUnmuteScheduled) {
            isUnmuteScheduled = true
            handler.postDelayed(unmuteRunnable, UNMUTE_DEBOUNCE_MS)
        }
    }

    private fun cancelScheduledUnmute() {
        if (isUnmuteScheduled) {
            handler.removeCallbacks(unmuteRunnable)
            isUnmuteScheduled = false
        }
    }

    private fun startWatchdogIfNeeded() {
        if (!isWatchdogRunning) {
            isWatchdogRunning = true
            handler.postDelayed(muteWatchdogRunnable, WATCHDOG_INTERVAL_MS)
        }
    }

    private fun stopWatchdog() {
        if (isWatchdogRunning) {
            handler.removeCallbacks(muteWatchdogRunnable)
            isWatchdogRunning = false
        }
    }

    private fun restoreAudioAndGoStandby() {
        cancelScheduledUnmute()
        stopWatchdog()
        if (::mediaMuter.isInitialized) {
            mediaMuter.unmuteIfNeeded()
        }
        ServiceState.setYouTubeOpen(false)
    }

    private fun safeRootInActiveWindow(): AccessibilityNodeInfo? {
        return runCatching { rootInActiveWindow }.getOrNull()
    }

    private fun safeFindByViewId(
        root: AccessibilityNodeInfo,
        viewId: String
    ): List<AccessibilityNodeInfo> {
        return runCatching { root.findAccessibilityNodeInfosByViewId(viewId) }
            .getOrDefault(emptyList())
    }

    private fun AccessibilityNodeInfo.toDescriptor(): AdDetector.NodeDescriptor {
        return AdDetector.NodeDescriptor(
            packageName = packageName?.toString(),
            viewId = viewIdResourceName,
            text = text?.toString(),
            contentDescription = contentDescription?.toString(),
            isClickable = isClickable,
            isVisibleToUser = isVisibleToUser
        )
    }

    companion object {
        private const val SKIP_COOLDOWN_MS = 600L
        private const val DISMISS_COOLDOWN_MS = 1000L
        private const val UNMUTE_DEBOUNCE_MS = 850L
        private const val WATCHDOG_INTERVAL_MS = 1000L
        private const val MAX_SCAN_DEPTH = 24
        private const val MAX_SCANNED_NODES = 250
    }
}
