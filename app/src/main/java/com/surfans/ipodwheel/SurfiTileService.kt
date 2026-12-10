package com.surfans.ipodwheel

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class SurfiTileService : TileService() {

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, SurfiTileService::class.java)
                )
            } catch (_: Throwable) {
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        if (!WheelRemapService.isServiceRunning) {
            try {
                val intent = android.content.Intent(this, MainActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivityAndCollapse(intent)
            } catch (_: Throwable) {
            }
            return
        }
        WheelRemapService.toggleModeFromExternal()
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        WheelConfigStore.load(this)
        val running = WheelRemapService.isServiceRunning
        val nav = WheelRemapService.isNavigationMode

        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_surfi)
        tile.label = "SurFí"
        tile.subtitle = when {
            !running -> "Tap to Set Up"
            WheelRemapService.isPocketLocked -> "Pocket Locked"
            nav -> "Nav • ${WheelRemapService.wheelMode.label}"
            else -> "Volume / Media"
        }
        tile.state = when {
            !running -> Tile.STATE_INACTIVE
            nav -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
