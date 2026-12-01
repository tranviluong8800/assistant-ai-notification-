package com.viluong.liquidglassassistant

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class AssistantQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val store = AssistantApp.instance.stateStore
        val nextEnabled = !store.isAssistantEnabled
        store.isAssistantEnabled = nextEnabled

        if (nextEnabled) {
            val intent = Intent(this, AssistantForegroundService::class.java).apply {
                action = AssistantForegroundService.ACTION_START_SERVICE
            }
            startForegroundService(intent)
        } else {
            val intent = Intent(this, AssistantForegroundService::class.java).apply {
                action = AssistantForegroundService.ACTION_STOP_LISTENING
            }
            startService(intent)
        }
        syncTileState()
    }

    private fun syncTileState() {
        val qsTile = qsTile ?: return
        val enabled = AssistantApp.instance.stateStore.isAssistantEnabled
        qsTile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile.label = getString(R.string.qs_tile_label)
        qsTile.subtitle = if (enabled) "Đang bật • Lắng nghe" else "Đang tắt"
        qsTile.updateTile()
    }
}
