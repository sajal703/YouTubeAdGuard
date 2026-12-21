package com.example.youtubeadguard.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.youtubeadguard.R
import com.example.youtubeadguard.data.AdGuardPreferences

/**
 * Quick Settings tile allowing the user to pause or resume YouTube AdGuard
 * straight from the Android notification shade.
 */
class AdGuardTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = AdGuardPreferences(this)
        prefs.isEnabled = !prefs.isEnabled
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val enabled = AdGuardPreferences(this).isEnabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                if (enabled) R.string.tile_subtitle_on else R.string.tile_subtitle_off
            )
        }
        tile.updateTile()
    }
}
