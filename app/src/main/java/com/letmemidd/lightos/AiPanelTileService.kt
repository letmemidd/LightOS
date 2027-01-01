package com.letmemidd.lightos

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile "Panel AI LightOS" (v1.2.59): one tap summons
 * the floating AI panel over the current app — the same result as
 * tapping the bubble or pressing GT Trigger's custom shortcut.
 * Add it from the QS tile editor ("Edit ubin").
 */
class AiPanelTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        try {
            val tile = qsTile ?: return
            tile.label = "Panel AI LightOS"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_robot_head)
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        } catch (e: Exception) {
        }
    }

    override fun onClick() {
        super.onClick()
        if (FloatingAi.canShow(this) && FloatingAi.showPanel(this)) {
            return
        }
        // No overlay permission (or the panel could not be started):
        // go straight to the system overlay-permission screen instead
        // of opening the app, which would land on the homescreen.
        val intent = AiPanelActivity.overlayPermissionIntent(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val pi = android.app.PendingIntent.getActivity(
                    this, 0, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
            try {
                startActivity(intent)
            } catch (ignored: Exception) {
            }
        }
    }
}
