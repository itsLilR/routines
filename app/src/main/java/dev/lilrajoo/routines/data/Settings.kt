package dev.lilrajoo.routines.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class Settings(private val dataStore: DataStore<Preferences>) {

    private val goalKey = intPreferencesKey("goal_ml")
    private val quickAmountsKey = stringPreferencesKey("quick_amounts_ml")
    private val windowStartKey = intPreferencesKey("window_start_min")
    private val windowEndKey = intPreferencesKey("window_end_min")
    private val waterPlacesKey = stringSetPreferencesKey("water_place_ids")
    private val insideAreasKey = stringPreferencesKey("inside_place_areas")
    private val lastWaterEventKey = longPreferencesKey("last_water_event_millis")

    private val quickAmountsSerializer = ListSerializer(Int.serializer())
    private val insideAreasSerializer =
        MapSerializer(Long.serializer(), SetSerializer(Long.serializer()))

    val goalMl: Flow<Int> = dataStore.data.map { it[goalKey] ?: DEFAULT_GOAL_ML }

    val quickAmountsMl: Flow<List<Int>> = dataStore.data.map { prefs ->
        prefs[quickAmountsKey]?.let { Json.decodeFromString(quickAmountsSerializer, it) }
            ?: DEFAULT_QUICK_AMOUNTS
    }

    val windowStart: Flow<LocalTime> = dataStore.data.map {
        minutesToTime(it[windowStartKey] ?: DEFAULT_WINDOW_START_MIN)
    }

    val windowEnd: Flow<LocalTime> = dataStore.data.map {
        minutesToTime(it[windowEndKey] ?: DEFAULT_WINDOW_END_MIN)
    }

    /** Empty means reminders apply everywhere. */
    val waterPlaceIds: Flow<Set<Long>> = dataStore.data.map { prefs ->
        prefs[waterPlacesKey].orEmpty().map { it.toLong() }.toSet()
    }

    /** Place id -> ids of that place's areas the device is currently inside. */
    val insidePlaceAreas: Flow<Map<Long, Set<Long>>> = dataStore.data.map { prefs ->
        prefs[insideAreasKey]?.let { Json.decodeFromString(insideAreasSerializer, it) }
            ?: emptyMap()
    }

    val lastWaterEventMillis: Flow<Long?> = dataStore.data.map { it[lastWaterEventKey] }

    suspend fun setGoalMl(value: Int) {
        dataStore.edit { it[goalKey] = value }
    }

    suspend fun setQuickAmountsMl(value: List<Int>) {
        dataStore.edit { it[quickAmountsKey] = Json.encodeToString(quickAmountsSerializer, value) }
    }

    suspend fun setWindowStart(value: LocalTime) {
        dataStore.edit { it[windowStartKey] = timeToMinutes(value) }
    }

    suspend fun setWindowEnd(value: LocalTime) {
        dataStore.edit { it[windowEndKey] = timeToMinutes(value) }
    }

    suspend fun setWaterPlaceIds(value: Set<Long>) {
        dataStore.edit { it[waterPlacesKey] = value.map { id -> id.toString() }.toSet() }
    }

    suspend fun setInsidePlaceAreas(value: Map<Long, Set<Long>>) {
        dataStore.edit { it[insideAreasKey] = Json.encodeToString(insideAreasSerializer, value) }
    }

    suspend fun setLastWaterEventMillis(value: Long?) {
        dataStore.edit { prefs ->
            if (value == null) prefs.remove(lastWaterEventKey) else prefs[lastWaterEventKey] = value
        }
    }

    private fun minutesToTime(minutes: Int): LocalTime = LocalTime.of(minutes / 60, minutes % 60)

    private fun timeToMinutes(time: LocalTime): Int = time.hour * 60 + time.minute

    private companion object {
        const val DEFAULT_GOAL_ML = 2500
        val DEFAULT_QUICK_AMOUNTS = listOf(250, 500)
        const val DEFAULT_WINDOW_START_MIN = 9 * 60
        const val DEFAULT_WINDOW_END_MIN = 22 * 60
    }
}
