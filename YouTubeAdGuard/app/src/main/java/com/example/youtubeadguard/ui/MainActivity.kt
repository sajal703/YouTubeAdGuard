package com.example.youtubeadguard.ui

import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.youtubeadguard.R
import com.example.youtubeadguard.data.AdGuardPreferences
import com.example.youtubeadguard.data.ServiceState
import com.example.youtubeadguard.databinding.ActivityMainBinding
import com.example.youtubeadguard.logic.AdDetector
import com.example.youtubeadguard.service.YouTubeAdGuardService
import kotlinx.coroutines.launch

/**
 * Companion dashboard for configuring YouTube AdGuard, granting Accessibility access,
 * and viewing live foreground-only status and stats.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AdGuardPreferences

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread {
            syncStats()
            syncToggles()
            renderStatus(ServiceState.state.value)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = AdGuardPreferences(this)

        setupButtons()
        setupToggles()
        syncToggles()
        syncStats()
        observeServiceState()
    }

    override fun onResume() {
        super.onResume()
        prefs.registerListener(prefsListener)
        syncToggles()
        syncStats()
        renderStatus(ServiceState.state.value)
    }

    override fun onPause() {
        prefs.unregisterListener(prefsListener)
        super.onPause()
    }

    private fun setupButtons() {
        binding.btnEnableAccessibility.setOnClickListener {
            openAccessibilitySettings()
        }

        binding.btnOpenYouTube.setOnClickListener {
            openYouTubeApp()
        }

        binding.btnResetStats.setOnClickListener {
            prefs.resetStats()
            syncStats()
            Toast.makeText(this, R.string.toast_stats_reset, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupToggles() {
        binding.switchMaster.setOnCheckedChangeListener { _, isChecked ->
            if (prefs.isEnabled != isChecked) {
                prefs.isEnabled = isChecked
                updateChildToggleEnabledState(isChecked)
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
    }

    private fun syncToggles() {
        binding.switchMaster.isChecked = prefs.isEnabled
        binding.switchAutoSkip.isChecked = prefs.autoSkipEnabled
        binding.switchAutoMute.isChecked = prefs.autoMuteEnabled
        binding.switchGestureFallback.isChecked = prefs.useGestureFallback
        binding.switchDismissOverlays.isChecked = prefs.dismissOverlaysEnabled
        binding.switchShowToast.isChecked = prefs.showSkipToast
        updateChildToggleEnabledState(prefs.isEnabled)
    }

    private fun updateChildToggleEnabledState(masterEnabled: Boolean) {
        val alpha = if (masterEnabled) 1.0f else 0.5f
        binding.switchAutoSkip.isEnabled = masterEnabled
        binding.switchAutoMute.isEnabled = masterEnabled
        binding.switchGestureFallback.isEnabled = masterEnabled
        binding.switchDismissOverlays.isEnabled = masterEnabled
        binding.switchShowToast.isEnabled = masterEnabled
        binding.cardRules.alpha = alpha
    }

    private fun syncStats() {
        binding.tvSkippedCount.text = prefs.adsSkippedCount.toString()
        binding.tvMutedCount.text = prefs.adsMutedCount.toString()
        binding.tvMutedSeconds.text = formatDuration(prefs.totalMutedSeconds)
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

        val (badgeColorRes, titleRes, subtitleText) = when {
            !accessibilityGranted -> Triple(
                R.color.status_warning,
                R.string.status_permission_required_title,
                getString(R.string.status_permission_required_desc)
            )

            !prefs.isEnabled -> Triple(
                R.color.status_paused,
                R.string.status_paused_title,
                getString(R.string.status_paused_desc)
            )

            snapshot.isAdDetected -> Triple(
                R.color.status_ad_active,
                R.string.status_ad_detected_title,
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
                R.string.status_active_title,
                getString(R.string.status_active_desc)
            )

            else -> Triple(
                R.color.status_standby,
                R.string.status_standby_title,
                getString(R.string.status_standby_desc)
            )
        }

        val dotColor = ContextCompat.getColor(this, badgeColorRes)
        binding.viewStatusDot.backgroundTintList = ColorStateList.valueOf(dotColor)
        binding.tvStatusTitle.text = getString(titleRes)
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

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedComponent = ComponentName(this, YouTubeAdGuardService::class.java)
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val entry = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(entry)
            if (enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        Toast.makeText(this, R.string.toast_accessibility_hint, Toast.LENGTH_LONG).show()
    }

    private fun openYouTubeApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(AdDetector.YOUTUBE_PACKAGE)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(this, R.string.toast_youtube_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatDuration(totalSeconds: Long): String {
        if (totalSeconds < 60L) return "${totalSeconds}s"
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (seconds == 0L) "${minutes}m" else "${minutes}m ${seconds}s"
    }
}
