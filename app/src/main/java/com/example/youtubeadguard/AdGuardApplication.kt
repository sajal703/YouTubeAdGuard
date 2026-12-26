package com.example.youtubeadguard

import android.app.Application
import com.google.android.material.color.DynamicColors

/**
 * Enables Material You dynamic wallpaper colors on Android 12+ while keeping
 * crisp custom brand colors on older Android versions.
 */
class AdGuardApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
