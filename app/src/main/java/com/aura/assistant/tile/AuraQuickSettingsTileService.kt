package com.aura.assistant.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.aura.assistant.MainActivity
import com.aura.assistant.overlay.FloatingOrbService
import com.aura.assistant.voice.WakeWordService

/**
 * Quick Settings Tile for instant Aura activation, orb/wake status reflection, and voice launch.
 */
class AuraQuickSettingsTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = FloatingOrbService.ACTION_OPEN_VOICE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val wrapper = PendingIntentActivityWrapper(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false,
        )
        TileServiceCompat.startActivityAndCollapse(this, wrapper)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val active = FloatingOrbService.isRunning || WakeWordService.isRunning
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Aura"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                WakeWordService.isRunning -> "Listening"
                FloatingOrbService.isRunning -> "Orb Active"
                else -> "Tap to talk"
            }
        }
        tile.updateTile()
    }
}
