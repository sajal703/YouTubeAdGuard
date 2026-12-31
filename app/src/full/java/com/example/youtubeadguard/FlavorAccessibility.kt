package com.example.youtubeadguard

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.youtubeadguard.service.YouTubeAdGuardService

/**
 * Full-flavor implementation checking whether [YouTubeAdGuardService] is enabled.
 */
object FlavorAccessibility {
    fun isEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedComponent = ComponentName(context, YouTubeAdGuardService::class.java)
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
}
