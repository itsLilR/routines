package dev.lilrajoo.routines.modes

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.widget.ModesWidget
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Keeps the Quick Settings tile and the modes widget in step with the active mode, whoever changed it. */
fun startModeSurfaceRefresh(context: Context, container: AppContainer) {
    val app = context.applicationContext
    container.appScope.launch {
        try {
            combine(container.modeManager.active, container.modeDao.observeModes()) { active, modes ->
                active?.modeId to modes.map { Triple(it.id, it.name, it.color) }
            }.distinctUntilChanged().collect {
                ModeTileService.requestRefresh(app)
                try {
                    ModesWidget().updateAll(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ModeSurfaces", "Updating the modes widget failed", e)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ModeSurfaces", "Watching modes failed", e)
        }
    }
}
