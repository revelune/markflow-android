package com.markflow.app.overlay

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.markflow.app.MainActivity
import com.markflow.app.domain.engine.OverlaySessionBus

class MarkFlowTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        if (OverlaySessionBus.isRunning.value) {
            PermissionHelper.stopOverlayService(this)
            refreshTileState(forceActive = false)
            return
        }

        if (PermissionHelper.canDrawOverlays(this)) {
            PermissionHelper.startOverlayService(this)
            refreshTileState(forceActive = true)
        } else {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun refreshTileState(forceActive: Boolean? = null) {
        val tile = qsTile ?: return
        val active = forceActive ?: OverlaySessionBus.isRunning.value
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
