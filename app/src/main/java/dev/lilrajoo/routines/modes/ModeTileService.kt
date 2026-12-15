package dev.lilrajoo.routines.modes

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Quick Settings tile: shows the active mode; a tap steps through the modes and then off. */
class ModeTileService : TileService() {
    private val container get() = (applicationContext as RoutinesApp).container

    override fun onStartListening() {
        super.onStartListening()
        container.appScope.launch { refresh() }
    }

    override fun onClick() {
        super.onClick()
        container.appScope.launch {
            try {
                val ids = container.modeDao.modes().map { it.id }
                val next = nextModeId(ids, container.modeDao.active()?.modeId)
                if (next == null) container.modeManager.stop() else container.modeManager.start(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Switching mode from the tile failed", e)
            }
            refresh()
        }
    }

    private suspend fun refresh() {
        val tile = qsTile ?: return
        try {
            val active = container.modeDao.active()
            val name = active?.let { container.modeDao.byId(it.modeId)?.name }
            tile.label = name ?: "Modes"
            tile.subtitle = if (name != null) "On" else "Off"
            tile.state = if (name != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Updating the tile failed", e)
        }
    }

    companion object {
        private const val TAG = "ModeTileService"

        /** Asks Android to refresh the tile if it is showing. */
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(context, ComponentName(context, ModeTileService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Requesting a tile refresh failed", e)
            }
        }
    }
}
