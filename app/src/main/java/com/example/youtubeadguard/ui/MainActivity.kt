package com.example.youtubeadguard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.youtubeadguard.BuildConfig
import com.example.youtubeadguard.FlavorAccessibility
import com.example.youtubeadguard.R
import com.example.youtubeadguard.data.AdGuardPreferences
import com.example.youtubeadguard.data.DiagnosticsLog
import com.example.youtubeadguard.data.ServiceState
import com.example.youtubeadguard.databinding.ActivityMainBinding
import com.example.youtubeadguard.logic.AdDetector
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Companion dashboard for configuring YouTube AdGuard, guiding setup,
 * viewing Today/All-Time stats, pause timer, local diagnostics, and update links.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AdGuardPreferences

    private var showingTodayStats = true

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread {
            syncStats()
            syncToggles()
            renderPauseControls()
            renderStatus(ServiceState.state.value)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()
        syncSystemBarIconColors()

        prefs = AdGuardPreferences(this)

        renderVersionInfo()
        applyFlavorUi()
        setupButtons()
        setupToggles()
        syncToggles()
        syncStats()
        renderPauseControls()
        renderSetupChecklist()
        observeServiceState()
    }

    override fun onResume() {
        super.onResume()
        prefs.registerListener(prefsListener)
        syncToggles()
        syncStats()
        renderPauseControls()
        renderSetupChecklist()
        renderStatus(ServiceState.state.value)
    }

    override fun onPause() {
        prefs.unregisterListener(prefsListener)
        super.onPause()
    }

    private fun applySystemBarInsets() {
        val baseLeft = binding.contentContainer.paddingLeft
        val baseTop = binding.contentContainer.paddingTop
        val baseRight = binding.contentContainer.paddingRight
        val baseBottom = binding.contentContainer.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.scrollRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.contentContainer.setPadding(
                baseLeft + bars.left,
                baseTop + bars.top,
                baseRight + bars.right,
                baseBottom + bars.bottom
            )
            insets
        }
    }

    private fun syncSystemBarIconColors() {
        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isNight
        controller.isAppearanceLightNavigationBars = !isNight
    }

    private fun renderVersionInfo() {
        val versionName = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")

        binding.tvVersionInfo.text = getString(
            R.string.about_version_format,
            versionName,
            packageName
        )
    }

    private fun setupButtons() {
        binding.btnEnableAccessibility.setOnClickListener {
            openAccessibilitySettings()
        }

        binding.btnOpenYouTube.setOnClickListener {
            openYouTubeApp()
        }

        binding.btnOpenPlayer.setOnClickListener {
            startActivity(Intent(this, PlayerActivity::class.java))
        }

        binding.btnOpenAppInfo.setOnClickListener {
            openAppInfoSettings()
        }

        binding.btnBatterySettings.setOnClickListener {
            openBatteryOptimizationSettings()
        }

        binding.btnResetStats.setOnClickListener {
            prefs.resetStats()
            syncStats()
            Toast.makeText(this, R.string.toast_stats_reset, Toast.LENGTH_SHORT).show()
        }

        binding.toggleStatsScope.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                showingTodayStats = (checkedId == R.id.btnStatsToday)
                syncStats()
            }
        }

        binding.btnPause15m.setOnClickListener {
            prefs.pauseForMinutes(15)
            Toast.makeText(this, getString(R.string.toast_paused_for, 15), Toast.LENGTH_SHORT).show()
            renderPauseControls()
            renderStatus(ServiceState.state.value)
        }

        binding.btnPause1h.setOnClickListener {
            prefs.pauseForMinutes(60)
            Toast.makeText(this, getString(R.string.toast_paused_for, 60), Toast.LENGTH_SHORT).show()
            renderPauseControls()
            renderStatus(ServiceState.state.value)
        }

        binding.btnResumeNow.setOnClickListener {
            prefs.resumeNow()
            Toast.makeText(this, R.string.toast_resumed, Toast.LENGTH_SHORT).show()
            renderPauseControls()
            renderStatus(ServiceState.state.value)
        }

        binding.btnViewLog.setOnClickListener {
            showDiagnosticsDialog()
        }

        binding.btnCheckUpdates.setOnClickListener {
            openExternalUrl(getString(R.string.url_releases))
        }

        binding.btnGitHubRepo.setOnClickListener {
            openExternalUrl(getString(R.string.url_repo))
        }
    }

    private fun setupToggles() {
        binding.switchMaster.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.isEnabled != isChecked) {
                prefs.isEnabled = isChecked
                updateChildToggleEnabledState(prefs.isEffectivelyEnabled)
                renderPauseControls()
                renderStatus(ServiceState.state.value)
            }
        }

        binding.switchAutoSkip.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.autoSkipEnabled != isChecked) {
                prefs.autoSkipEnabled = isChecked
            }
        }

        binding.switchAutoMute.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.autoMuteEnabled != isChecked) {
                prefs.autoMuteEnabled = isChecked
            }
        }

        binding.switchShortsAds.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.autoSkipShortsAdsEnabled != isChecked) {
                prefs.autoSkipShortsAdsEnabled = isChecked
            }
        }

        binding.switchGestureFallback.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.useGestureFallback != isChecked) {
                prefs.useGestureFallback = isChecked
            }
        }

        binding.switchDismissOverlays.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.dismissOverlaysEnabled != isChecked) {
                prefs.dismissOverlaysEnabled = isChecked
            }
        }

        binding.switchShowToast.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.showSkipToast != isChecked) {
                prefs.showSkipToast = isChecked
            }
        }

        binding.switchDiagnostics.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.diagnosticsEnabled != isChecked) {
                prefs.diagnosticsEnabled = isChecked
            }
        }

        binding.switchPip.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.pipEnabled != isChecked) {
                prefs.pipEnabled = isChecked
            }
        }

        binding.switchBackgroundPlay.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.backgroundPlayEnabled != isChecked) {
                prefs.backgroundPlayEnabled = isChecked
            }
        }
    }

    private fun syncToggles() {
        binding.switchMaster.isChecked = prefs.isEnabled
        binding.switchAutoSkip.isChecked = prefs.autoSkipEnabled
        binding.switchAutoMute.isChecked = prefs.autoMuteEnabled
        binding.switchShortsAds.isChecked = prefs.autoSkipShortsAdsEnabled
        binding.switchGestureFallback.isChecked = prefs.useGestureFallback
        binding.switchDismissOverlays.isChecked = prefs.dismissOverlaysEnabled
        binding.switchShowToast.isChecked = prefs.showSkipToast
        binding.switchDiagnostics.isChecked = prefs.diagnosticsEnabled
        binding.switchPip.isChecked = prefs.pipEnabled
        binding.switchBackgroundPlay.isChecked = prefs.backgroundPlayEnabled
        updateChildToggleEnabledState(prefs.isEffectivelyEnabled)
    }

    private fun updateChildToggleEnabledState(active: Boolean) {
        val alpha = if (active) 1.0f else 0.5f
        binding.switchAutoSkip.isEnabled = active
        binding.switchAutoMute.isEnabled = active
        binding.switchShortsAds.isEnabled = active
        binding.switchGestureFallback.isEnabled = active
        binding.switchDismissOverlays.isEnabled = active
        binding.switchShowToast.isEnabled = active
        binding.cardRules.alpha = alpha
    }

    private fun renderPauseControls() {
        val pausedByTimer = prefs.isTemporarilyPaused
        val showResume = pausedByTimer || !prefs.isEnabled
        binding.btnPause15m.visibility = if (showResume) View.GONE else View.VISIBLE
        binding.btnPause1h.visibility = if (showResume) View.GONE else View.VISIBLE
        binding.btnResumeNow.visibility = if (showResume) View.VISIBLE else View.GONE
        updateChildToggleEnabledState(prefs.isEffectivelyEnabled)
    }

    private fun applyFlavorUi() {
        val a11yVisibility = if (BuildConfig.HAS_ACCESSIBILITY_FEATURES) View.VISIBLE else View.GONE
        binding.cardStatus.visibility = a11yVisibility
        binding.rowA11yChecklist.visibility = a11yVisibility
        binding.dividerBatteryTop.visibility = a11yVisibility
        binding.sectionStatsHeader.visibility = a11yVisibility
        binding.rowStatsCards.visibility = a11yVisibility
        binding.labelControls.visibility = a11yVisibility
        binding.cardControls.visibility = a11yVisibility
        binding.labelRules.visibility = a11yVisibility
        binding.cardRules.visibility = a11yVisibility
    }

    private fun renderSetupChecklist() {
        val hasA11yFeature = BuildConfig.HAS_ACCESSIBILITY_FEATURES
        val a11yOk = !hasA11yFeature || isAccessibilityServiceEnabled()
        val batteryOk = isBatteryOptimizationIgnored()

        binding.tvSetupA11yStatus.text = getString(
            if (a11yOk) R.string.setup_a11y_done else R.string.setup_a11y_pending
        )
        binding.dotSetupA11y.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (a11yOk) R.color.status_active else R.color.status_warning)
        )

        val showAppInfoHelper = hasA11yFeature &&
            !a11yOk &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        binding.rowAppInfoHelper.visibility = if (showAppInfoHelper) View.VISIBLE else View.GONE

        binding.tvSetupBatteryStatus.text = getString(
            if (batteryOk) R.string.setup_battery_done else R.string.setup_battery_pending
        )
        binding.dotSetupBattery.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (batteryOk) R.color.status_active else R.color.status_warning)
        )
        binding.btnBatterySettings.visibility = if (batteryOk) View.GONE else View.VISIBLE

        binding.sectionSetupContainer.visibility = if (a11yOk && batteryOk) View.GONE else View.VISIBLE
    }

    private fun syncStats() {
        val skipped = if (showingTodayStats) prefs.todaySkippedCount else prefs.adsSkippedCount
        val muted = if (showingTodayStats) prefs.todayMutedCount else prefs.adsMutedCount
        val seconds = if (showingTodayStats) prefs.todayMutedSeconds else prefs.totalMutedSeconds

        binding.tvSkippedCount.text = skipped.toString()
        binding.tvMutedCount.text = muted.toString()
        binding.tvMutedSeconds.text = formatDuration(seconds)
    }

    private fun observeServiceState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ServiceState.state.collect { snapshot ->
                    renderStatus(snapshot)
                }
            }
        }
    }

    private fun renderStatus(snapshot: ServiceState.Snapshot) {
        val accessibilityGranted = isAccessibilityServiceEnabled()

        val (badgeColorRes, titleText, subtitleText) = when {
            !accessibilityGranted -> Triple(
                R.color.status_warning,
                getString(R.string.status_permission_required_title),
                getString(R.string.status_permission_required_desc)
            )

            !prefs.isEnabled -> Triple(
                R.color.status_paused,
                getString(R.string.status_paused_title),
                getString(R.string.status_paused_desc)
            )

            prefs.isTemporarilyPaused -> Triple(
                R.color.status_paused,
                getString(R.string.status_paused_timer_title),
                getString(R.string.status_paused_timer_desc, prefs.remainingPauseMinutes)
            )

            snapshot.isAdDetected -> Triple(
                R.color.status_ad_active,
                getString(R.string.status_ad_detected_title),
                getString(
                    if (snapshot.isMutedByGuard) {
                        R.string.status_ad_muted_desc
                    } else {
                        R.string.status_ad_detected_desc
                    }
                )
            )

            snapshot.isYouTubeOpen -> Triple(
                R.color.status_active,
                getString(R.string.status_active_title),
                getString(R.string.status_active_desc)
            )

            else -> Triple(
                R.color.status_standby,
                getString(R.string.status_standby_title),
                getString(R.string.status_standby_desc)
            )
        }

        val dotColor = ContextCompat.getColor(this, badgeColorRes)
        binding.viewStatusDot.backgroundTintList = ColorStateList.valueOf(dotColor)
        binding.tvStatusTitle.text = titleText
        binding.tvStatusSubtitle.text = subtitleText

        val lastAction = snapshot.lastActionSummary
        if (!lastAction.isNullOrBlank()) {
            binding.tvLastAction.visibility = View.VISIBLE
            binding.tvLastAction.text = getString(R.string.last_action_format, lastAction)
        } else {
            binding.tvLastAction.visibility = View.GONE
        }

        binding.btnEnableAccessibility.visibility =
            if (accessibilityGranted) View.GONE else View.VISIBLE
    }

    private fun showDiagnosticsDialog() {
        val logText = DiagnosticsLog.formatText()
        val message = if (logText.isBlank()) {
            getString(R.string.dialog_diagnostics_empty)
        } else {
            logText
        }

        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_diagnostics_title)
            .setMessage(message)
            .setPositiveButton(R.string.btn_close, null)

        if (logText.isNotBlank()) {
            builder.setNeutralButton(R.string.btn_clear) { _, _ ->
                DiagnosticsLog.clear()
                Toast.makeText(this, R.string.toast_log_cleared, Toast.LENGTH_SHORT).show()
            }
            builder.setNegativeButton(R.string.btn_copy) { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("YouTubeAdGuard Log", logText))
                Toast.makeText(this, R.string.toast_log_copied, Toast.LENGTH_SHORT).show()
            }
        }

        builder.show()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        return FlavorAccessibility.isEnabled(this)
    }

    private fun isBatteryOptimizationIgnored(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return powerManager.isIgnoringBatteryOptimizations(packageName)
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        Toast.makeText(this, R.string.toast_accessibility_hint, Toast.LENGTH_LONG).show()
    }

    private fun openAppInfoSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }.onFailure { openAppInfoSettings() }
    }

    private fun openYouTubeApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(AdDetector.YOUTUBE_PACKAGE)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(this, R.string.toast_youtube_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, R.string.toast_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatDuration(totalSeconds: Long): String {
        if (totalSeconds < 60L) return "${totalSeconds}s"
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (seconds == 0L) "${minutes}m" else "${minutes}m ${seconds}s"
    }
}
