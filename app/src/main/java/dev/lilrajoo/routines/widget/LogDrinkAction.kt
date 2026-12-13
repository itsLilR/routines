package dev.lilrajoo.routines.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import dev.lilrajoo.routines.RoutinesApp
import kotlin.coroutines.cancellation.CancellationException

/** Widget button: logs the drink, then refreshes this widget instance straight away. */
class LogDrinkAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ml = parameters[ML_KEY]
        if (ml == null || ml <= 0) {
            Log.w(TAG, "Ignoring widget tap with invalid ml: $ml")
            return
        }
        try {
            val container = (context.applicationContext as RoutinesApp).container
            // The repository's onChanged hook refreshes every widget first thing after the insert.
            container.waterRepository.logDrink(ml)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Logging drink from widget failed", e)
            // Fallback so the tapped widget still redraws (e.g. shows its current state) when logging failed.
            try {
                WaterWidget().update(context, glanceId)
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                Log.e(TAG, "Fallback widget update failed", e2)
            }
        }
    }

    companion object {
        private const val TAG = "LogDrinkAction"
        val ML_KEY = ActionParameters.Key<Int>("ml")

        /** The parameters one button carries; each button gets its own amount. */
        fun paramsFor(ml: Int): ActionParameters = actionParametersOf(ML_KEY to ml)
    }
}
