package dev.lilrajoo.routines.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import dev.lilrajoo.routines.RoutinesApp
import kotlin.coroutines.cancellation.CancellationException

/** Widget button: logs the drink through the repository, which reschedules and refreshes the widget. */
class LogDrinkAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ml = parameters[ML_KEY]
        if (ml == null || ml <= 0) {
            Log.w(TAG, "Ignoring widget tap with invalid ml: $ml")
            return
        }
        try {
            val container = (context.applicationContext as RoutinesApp).container
            container.waterRepository.logDrink(ml)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Logging drink from widget failed", e)
        }
    }

    companion object {
        private const val TAG = "LogDrinkAction"
        val ML_KEY = ActionParameters.Key<Int>("ml")
    }
}
