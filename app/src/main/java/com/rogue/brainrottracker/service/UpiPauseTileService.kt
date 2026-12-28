package com.rogue.brainrottracker.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile helping Accessibility users quickly pause tracking before opening
 * UPI/banking apps. Note: Android prohibits apps from re-enabling their own Accessibility
 * service, so tapping while inactive opens System Accessibility Settings.
 */
class UpiPauseTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile(BrainrotTrackerService.isServiceEnabled(this))
    }

    override fun onClick() {
        super.onClick()
        if (BrainrotTrackerService.isServiceEnabled(this)) {
            sendBroadcast(
                Intent(BrainrotTrackerService.ACTION_DISABLE_SERVICE).apply {
                    setPackage(packageName)
                }
            )
            refreshTile(enabled = false)
        } else {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_OPEN_SETTINGS,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun refreshTile(enabled: Boolean) {
        val tile = qsTile ?: return
        if (enabled) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = "Pause UPI"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Tracking On"
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            tile.label = "Resume Track"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Access. Off"
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_OPEN_SETTINGS = 4001
    }
}
