package dev.lilrajoo.routines.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.lilrajoo.routines.modes.ModeSeedFlag
import dev.lilrajoo.routines.tailscale.TailscaleRequest
import dev.lilrajoo.routines.tailscale.TailscaleRequestStore
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The settings that go into the backup file besides the water ones. */
data class BackupSettings(
    val water: dev.lilrajoo.routines.backup.WaterBackup,
    val theme: String,
    val palette: String,
    val pureBlack: Boolean,
)

/** The slice of settings the water repository writes; lets the repository be tested without DataStore. */
interface WaterState {
    suspend fun setLastWaterEvent(millis: Long)
    suspend fun lastWaterEvent(): Long?
}

class Settings(private val dataStore: DataStore<Preferences>) : WaterState, ModeSeedFlag, TailscaleRequestStore {

    private val goalKey = intPreferencesKey("goal_ml")
    private val goalHistoryKey = stringPreferencesKey("goal_history")
    private val quickAmountsKey = stringPreferencesKey("quick_amounts_ml")
    private val windowStartKey = intPreferencesKey("window_start_min")
    private val windowEndKey = intPreferencesKey("window_end_min")
    private val reminderGapKey = intPreferencesKey("reminder_min_gap_min")
    private val reminderExtraKey = intPreferencesKey("reminder_extra_min")
    private val waterPlacesKey = stringSetPreferencesKey("water_place_ids")
    private val insideAreasKey = stringPreferencesKey("inside_place_areas")
    private val lastWaterEventKey = longPreferencesKey("last_water_event_millis")
    private val colorOsAutostartKey = booleanPreferencesKey("coloros_autostart_confirmed")
    private val setupCompleteKey = booleanPreferencesKey("setup_complete")
    private val liveCardKey = booleanPreferencesKey("live_card_enabled")
    private val autoUpdateCheckKey = booleanPreferencesKey("auto_update_check")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val pureBlackKey = booleanPreferencesKey("pure_black")
    private val appThemeKey = stringPreferencesKey("colour_source")
    private val lastNotifiedUpdateKey = stringPreferencesKey("last_notified_update")
    private val modesSeededKey = booleanPreferencesKey("modes_seeded")
    private val backupTreeUriKey = stringPreferencesKey("backup_tree_uri")
    private val backupLastSavedKey = longPreferencesKey("backup_last_saved")
    private val backupLastErrorKey = stringPreferencesKey("backup_last_error")
    private val backupKeySaltKey = stringPreferencesKey("backup_key_salt")
    private val backupKeyIterationsKey = intPreferencesKey("backup_key_iterations")
    private val backupPasswordSkippedKey = booleanPreferencesKey("backup_password_skipped")
    private val welcomeDoneKey = booleanPreferencesKey("welcome_done")
    private val lastSeenVersionKey = stringPreferencesKey("last_seen_version")
    private val streakRestoresKey = stringPreferencesKey("streak_restores")

    private val quickAmountsSerializer = ListSerializer(Int.serializer())
    private val insideAreasSerializer =
        MapSerializer(Long.serializer(), SetSerializer(Long.serializer()))

    val goalMl: Flow<Int> = dataStore.data.map { it[goalKey] ?: DEFAULT_GOAL_ML }

    /** Which goal applied on which day, so past days keep the goal they had. */
    val goalHistory: Flow<dev.lilrajoo.routines.water.GoalHistory> = dataStore.data.map {
        dev.lilrajoo.routines.water.GoalHistory.decode(it[goalHistoryKey], it[goalKey] ?: DEFAULT_GOAL_ML)
    }.distinctUntilChanged()

    /** Minimum minutes between water reminders. */
    val reminderMinGapMin: Flow<Int> = dataStore.data.map {
        (it[reminderGapKey] ?: dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_MIN_GAP_MIN).coerceIn(15, 240)
    }

    /** Up to this many random minutes are added on top of the minimum gap. */
    val reminderExtraMin: Flow<Int> = dataStore.data.map {
        (it[reminderExtraKey] ?: dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_EXTRA_MIN).coerceIn(0, 120)
    }

    suspend fun setReminderTiming(minGapMin: Int, extraMin: Int) {
        dataStore.edit {
            it[reminderGapKey] = minGapMin.coerceIn(15, 240)
            it[reminderExtraKey] = extraMin.coerceIn(0, 120)
        }
    }

    val quickAmountsMl: Flow<List<Int>> = dataStore.data.map { prefs ->
        decodeQuickAmounts(prefs[quickAmountsKey])
    }

    val windowStart: Flow<LocalTime> = dataStore.data.map {
        resolveWindow(it[windowStartKey], it[windowEndKey]).first
    }

    val windowEnd: Flow<LocalTime> = dataStore.data.map {
        resolveWindow(it[windowStartKey], it[windowEndKey]).second
    }

    /** Empty means reminders apply everywhere. */
    val waterPlaceIds: Flow<Set<Long>> = dataStore.data.map { prefs ->
        decodePlaceIds(prefs[waterPlacesKey])
    }

    /** Place id -> ids of that place's areas the device is currently inside. */
    val insidePlaceAreas: Flow<Map<Long, Set<Long>>> = dataStore.data.map { prefs ->
        decodeInsideAreas(prefs[insideAreasKey])
    }

    suspend fun insideNow(): Map<Long, Set<Long>> = insidePlaceAreas.first()

    private val tailscaleRequestKey = stringPreferencesKey("tailscale_request")

    override suspend fun tailscaleRequest(): TailscaleRequest? =
        TailscaleRequest.decode(dataStore.data.first()[tailscaleRequestKey])

    override suspend fun replaceTailscaleRequest(expected: TailscaleRequest?, next: TailscaleRequest): Boolean {
        var replaced = false
        dataStore.edit {
            replaced = TailscaleRequest.decode(it[tailscaleRequestKey]) == expected
            if (replaced) it[tailscaleRequestKey] = next.encode()
        }
        return replaced
    }

    /** A new switch from an automation or macro; replaces whatever was asked for before. */
    suspend fun setTailscaleRequest(request: TailscaleRequest) {
        dataStore.edit { it[tailscaleRequestKey] = request.encode() }
    }

    private val lastBatteryKey = intPreferencesKey("last_battery_pct")
    private val streakCelebratedKey = stringPreferencesKey("streak_celebrated_on")

    /** ISO date of the last day the streak celebration was shown, so it plays once a day. */
    val streakCelebratedOn: Flow<String?> = dataStore.data.map { it[streakCelebratedKey] }

    suspend fun setStreakCelebratedOn(isoDate: String) {
        dataStore.edit { it[streakCelebratedKey] = isoDate }
    }

    suspend fun lastBatteryPct(): Int? = dataStore.data.first()[lastBatteryKey]

    suspend fun setLastBatteryPct(pct: Int) {
        dataStore.edit { it[lastBatteryKey] = pct }
    }

    val lastWaterEventMillis: Flow<Long?> = dataStore.data.map { it[lastWaterEventKey] }

    /** The user ticked that ColorOS auto-launch and background activity are allowed (cannot be detected). */
    val colorOsAutostartConfirmed: Flow<Boolean> = dataStore.data.map { it[colorOsAutostartKey] ?: false }

    val setupComplete: Flow<Boolean> = dataStore.data.map { it[setupCompleteKey] ?: false }

    /** Opt-in Maps-style promoted Live Update for the water reminder; off by default. */
    val liveCardEnabled: Flow<Boolean> = dataStore.data.map { it[liveCardKey] ?: false }

    /** Daily background check for a new release; on by default. */
    val autoUpdateCheck: Flow<Boolean> = dataStore.data.map { it[autoUpdateCheckKey] ?: true }

    /** App theme; follows the phone unless the user picks light or dark. */
    val themeMode: Flow<dev.lilrajoo.routines.ui.theme.ThemeMode> =
        dataStore.data.map { dev.lilrajoo.routines.ui.theme.ThemeMode.fromKey(it[themeModeKey]) }

    /** The colour theme; [AppTheme.DEFAULT] is Sunset / Midnight, with Material You on Follow phone. */
    val appTheme: Flow<dev.lilrajoo.routines.ui.theme.AppTheme> =
        dataStore.data.map { dev.lilrajoo.routines.ui.theme.AppTheme.fromKey(it[appThemeKey]) }

    /** Folder (tree URI) the auto-backup file is written into; null until the user picks one. */
    val backupTreeUri: Flow<String?> = dataStore.data.map { it[backupTreeUriKey] }

    /** Epoch millis of the last successful backup write. */
    val backupLastSaved: Flow<Long?> = dataStore.data.map { it[backupLastSavedKey] }

    /** Message of the last failed backup write; null when the last write worked. */
    val backupLastError: Flow<String?> = dataStore.data.map { it[backupLastErrorKey] }

    /** True once the "Welcome back" screen was shown or skipped; it never shows again. */
    val welcomeDone: Flow<Boolean> = dataStore.data.map { it[welcomeDoneKey] ?: false }

    suspend fun setWelcomeDone() {
        dataStore.edit { it[welcomeDoneKey] = true }
    }

    /** Missed days saved with a streak restore. */
    val streakRestores: Flow<dev.lilrajoo.routines.water.StreakRestores> = dataStore.data.map {
        dev.lilrajoo.routines.water.StreakRestores.decode(it[streakRestoresKey])
    }.distinctUntilChanged()

    /** Puts back the goal history and used restores from a backup; blank values leave the current ones. */
    suspend fun restoreStreakState(goalHistory: String, streakRestores: String) {
        dataStore.edit {
            if (goalHistory.isNotBlank()) it[goalHistoryKey] = goalHistory
            if (streakRestores.isNotBlank()) it[streakRestoresKey] = streakRestores
        }
    }

    /** Saves [day] with one of this month's restores; does nothing when none are left. */
    suspend fun useStreakRestore(day: java.time.LocalDate, today: java.time.LocalDate = java.time.LocalDate.now()) {
        dataStore.edit {
            it[streakRestoresKey] = dev.lilrajoo.routines.water.StreakRestores.decode(it[streakRestoresKey]).use(day, today).encode()
        }
    }

    /** The app version whose "What's new" was last shown (or skipped on a fresh install). */
    val lastSeenVersion: Flow<String?> = dataStore.data.map { it[lastSeenVersionKey] }

    suspend fun setLastSeenVersion(version: String) {
        dataStore.edit { it[lastSeenVersionKey] = version }
    }

    /** Salt and iterations of the current password's key (the key itself is in the key store); null until one is set. */
    val backupKeyInfo: Flow<Pair<String, Int>?> = dataStore.data.map { prefs ->
        prefs[backupKeySaltKey]?.let { salt -> prefs[backupKeyIterationsKey]?.let { salt to it } }
    }

    suspend fun setBackupKeyInfo(salt: String, iterations: Int) {
        dataStore.edit {
            it[backupKeySaltKey] = salt
            it[backupKeyIterationsKey] = iterations
        }
    }

    /** Auto-backup is on without a password, and the user hasn't said "Not now" since choosing the folder. */
    val askForBackupPassword: Flow<Boolean> = dataStore.data.map {
        it[backupTreeUriKey] != null && it[backupKeySaltKey] == null && it[backupPasswordSkippedKey] != true
    }

    suspend fun skipBackupPassword() {
        dataStore.edit { it[backupPasswordSkippedKey] = true }
    }

    suspend fun setBackupTreeUri(uri: String) {
        dataStore.edit {
            it[backupTreeUriKey] = uri
            it.remove(backupPasswordSkippedKey)
        }
    }

    suspend fun setBackupSaved(millis: Long) {
        dataStore.edit {
            it[backupLastSavedKey] = millis
            it.remove(backupLastErrorKey)
        }
    }

    suspend fun clearBackupError() {
        dataStore.edit { it.remove(backupLastErrorKey) }
    }

    suspend fun setBackupError(message: String) {
        dataStore.edit { it[backupLastErrorKey] = message }
    }

    /** The water and theme settings that go into the backup file; emits only when they change. */
    val backupSettings: Flow<BackupSettings> = dataStore.data.map { prefs ->
        val window = resolveWindow(prefs[windowStartKey], prefs[windowEndKey])
        dev.lilrajoo.routines.backup.WaterBackup(
            goalMl = prefs[goalKey] ?: DEFAULT_GOAL_ML,
            quickAmountsMl = decodeQuickAmounts(prefs[quickAmountsKey]),
            windowStartMin = timeToMinutes(window.first),
            windowEndMin = timeToMinutes(window.second),
            placeIds = decodePlaceIds(prefs[waterPlacesKey]).sorted(),
            liveCard = prefs[liveCardKey] ?: false,
            reminderMinGapMin = (prefs[reminderGapKey] ?: dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_MIN_GAP_MIN).coerceIn(15, 240),
            reminderExtraMin = (prefs[reminderExtraKey] ?: dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_EXTRA_MIN).coerceIn(0, 120),
            goalHistory = prefs[goalHistoryKey].orEmpty(),
            streakRestores = prefs[streakRestoresKey].orEmpty(),
        ).let { water ->
            BackupSettings(
                water,
                dev.lilrajoo.routines.ui.theme.ThemeMode.fromKey(prefs[themeModeKey]).key,
                dev.lilrajoo.routines.ui.theme.AppTheme.fromKey(prefs[appThemeKey]).key,
                prefs[pureBlackKey] ?: false,
            )
        }
    }.distinctUntilChanged()

    /** Dark theme on true black (AMOLED). */
    val pureBlack: Flow<Boolean> = dataStore.data.map { it[pureBlackKey] ?: false }

    suspend fun setPureBlack(value: Boolean) {
        dataStore.edit { it[pureBlackKey] = value }
    }

    suspend fun setThemeMode(mode: dev.lilrajoo.routines.ui.theme.ThemeMode) {
        dataStore.edit { it[themeModeKey] = mode.key }
    }

    suspend fun setAppTheme(source: dev.lilrajoo.routines.ui.theme.AppTheme) {
        dataStore.edit { it[appThemeKey] = source.key }
    }

    suspend fun setAutoUpdateCheck(value: Boolean) {
        dataStore.edit { it[autoUpdateCheckKey] = value }
    }

    /** Tag of the last release the daily check notified about, so each version notifies once. */
    val lastNotifiedUpdate: Flow<String?> = dataStore.data.map { it[lastNotifiedUpdateKey] }

    suspend fun setLastNotifiedUpdate(tag: String) {
        dataStore.edit { it[lastNotifiedUpdateKey] = tag }
    }

    suspend fun setLiveCardEnabled(value: Boolean) {
        dataStore.edit { it[liveCardKey] = value }
    }

    suspend fun setColorOsAutostartConfirmed(value: Boolean) {
        dataStore.edit { it[colorOsAutostartKey] = value }
    }

    suspend fun setSetupComplete(value: Boolean) {
        dataStore.edit { it[setupCompleteKey] = value }
    }

    /** Sets the goal from today on; earlier days keep the goal they had. */
    suspend fun setGoalMl(value: Int, today: java.time.LocalDate = java.time.LocalDate.now()) {
        dataStore.edit {
            val history = dev.lilrajoo.routines.water.GoalHistory.decode(it[goalHistoryKey], it[goalKey] ?: DEFAULT_GOAL_ML)
            it[goalHistoryKey] = history.withGoal(value, today).encode()
            it[goalKey] = value
        }
    }

    suspend fun setQuickAmountsMl(value: List<Int>) {
        dataStore.edit { it[quickAmountsKey] = Json.encodeToString(quickAmountsSerializer, value) }
    }

    /** Writes both ends in one edit, so a cancelled caller can never leave a start after the end. */
    suspend fun setWindow(start: LocalTime, end: LocalTime) {
        require(start < end) { "window start must be before its end" }
        dataStore.edit {
            it[windowStartKey] = timeToMinutes(start)
            it[windowEndKey] = timeToMinutes(end)
        }
    }

    suspend fun setWaterPlaceIds(value: Set<Long>) {
        dataStore.edit { it[waterPlacesKey] = value.map { id -> id.toString() }.toSet() }
    }

    /** Atomically reads, transforms and stores the water place ids. */
    suspend fun updateWaterPlaceIds(transform: (Set<Long>) -> Set<Long>) {
        dataStore.edit { prefs ->
            val next = transform(decodePlaceIds(prefs[waterPlacesKey]))
            prefs[waterPlacesKey] = next.map { id -> id.toString() }.toSet()
        }
    }

    /** Atomically reads, transforms and stores the inside-areas map; returns the new value. */
    suspend fun updateInsidePlaceAreas(
        transform: (Map<Long, Set<Long>>) -> Map<Long, Set<Long>>,
    ): Map<Long, Set<Long>> {
        var result: Map<Long, Set<Long>> = emptyMap()
        dataStore.edit { prefs ->
            result = transform(decodeInsideAreas(prefs[insideAreasKey]))
            prefs[insideAreasKey] = Json.encodeToString(insideAreasSerializer, result)
        }
        return result
    }

    suspend fun setLastWaterEventMillis(value: Long?) {
        dataStore.edit { prefs ->
            if (value == null) prefs.remove(lastWaterEventKey) else prefs[lastWaterEventKey] = value
        }
    }

    override suspend fun setLastWaterEvent(millis: Long) = setLastWaterEventMillis(millis)

    override suspend fun lastWaterEvent(): Long? = lastWaterEventMillis.first()

    /** True once the built-in Sleep mode has been offered; it is never re-added after the user deletes it. */
    override suspend fun modesSeeded(): Boolean = dataStore.data.first()[modesSeededKey] ?: false

    override suspend fun setModesSeeded() {
        dataStore.edit { it[modesSeededKey] = true }
    }

    private fun timeToMinutes(time: LocalTime): Int = time.hour * 60 + time.minute

    private companion object {
        const val DEFAULT_GOAL_ML = 2500
    }
}

private val DEFAULT_WINDOW_START: LocalTime = LocalTime.of(9, 0)
private val DEFAULT_WINDOW_END: LocalTime = LocalTime.of(22, 0)

private val DEFAULT_QUICK_AMOUNTS = listOf(250, 500)
private val quickAmountsDecoder = ListSerializer(Int.serializer())
private val insideAreasDecoder = MapSerializer(Long.serializer(), SetSerializer(Long.serializer()))

internal fun decodeQuickAmounts(raw: String?): List<Int> =
    raw?.let { runCatching { Json.decodeFromString(quickAmountsDecoder, it) }.getOrNull() }
        ?: DEFAULT_QUICK_AMOUNTS

internal fun decodeInsideAreas(raw: String?): Map<Long, Set<Long>> =
    raw?.let { runCatching { Json.decodeFromString(insideAreasDecoder, it) }.getOrNull() }
        ?: emptyMap()

internal fun decodePlaceIds(raw: Set<String>?): Set<Long> =
    raw.orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

internal fun minutesToTime(minutes: Int?, default: LocalTime): LocalTime =
    if (minutes != null && minutes in 0 until 24 * 60) LocalTime.of(minutes / 60, minutes % 60) else default

/** The stored window, or the defaults for each end that is missing; both defaults if start is not before end. */
internal fun resolveWindow(startMin: Int?, endMin: Int?): Pair<LocalTime, LocalTime> {
    val start = minutesToTime(startMin, DEFAULT_WINDOW_START)
    val end = minutesToTime(endMin, DEFAULT_WINDOW_END)
    return if (start < end) start to end else DEFAULT_WINDOW_START to DEFAULT_WINDOW_END
}
