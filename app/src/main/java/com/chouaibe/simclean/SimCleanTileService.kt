package com.chouaibe.simclean

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class SimCleanTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (!StatusBarManager.canControlStatusBar(this)) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(
                    android.app.PendingIntent.getActivity(
                        this,
                        0,
                        intent,
                        android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }

        val currentlyHidden = StatusBarManager.isMobileHidden(this)
        StatusBarManager.setMobileHidden(this, !currentlyHidden) {
            refreshTile()
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val hasPerm = StatusBarManager.canControlStatusBar(this)
        val isHidden = StatusBarManager.isMobileHidden(this)

        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_simclean)
        tile.label = getString(R.string.tile_label)

        if (!hasPerm) {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Tap to setup"
            }
        } else if (isHidden) {
            tile.state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "SIMs Hidden"
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "SIMs Visible"
            }
        }
        tile.updateTile()
    }
}
