package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.ui.theme.AppTheme
import dev.lilrajoo.routines.ui.theme.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.cancellation.CancellationException

/** Water settings only; drink history is deliberately not backed up. */
@Serializable
data class WaterBackup(
    val goalMl: Int,
    val quickAmountsMl: List<Int>,
    val windowStartMin: Int,
    val windowEndMin: Int,
    val placeIds: List<Long>,
    val liveCard: Boolean,
    // Added in v1.6.3; older files fall back to the defaults.
    val reminderMinGapMin: Int = dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_MIN_GAP_MIN,
    val reminderExtraMin: Int = dev.lilrajoo.routines.water.WaterScheduler.DEFAULT_EXTRA_MIN,
    /** [dev.lilrajoo.routines.water.GoalHistory] encoded; empty when never changed. */
    val goalHistory: String = "",
    /** [dev.lilrajoo.routines.water.StreakRestores] encoded. */
    val streakRestores: String = "",
)

/** Rules, modes, places and areas keep their ids so ids stored inside block configs stay valid. The Log and the active mode are not included. */
@Serializable
data class BackupFile(
    val formatVersion: Int = BackupCodec.FORMAT_VERSION,
    val rules: List<RuleEntity>,
    val modes: List<ModeEntity>,
    val places: List<PlaceEntity>,
    val areas: List<AreaEntity>,
    val water: WaterBackup,
    val theme: String,
    /** Colour source key; absent in files from before v1.0.1, which used the wallpaper. */
    val palette: String = AppTheme.DEFAULT.key,
    /** Pure black dark theme; absent in files from before v2.0.0. */
    val pureBlack: Boolean = false,
)

object BackupCodec {
    const val FORMAT_VERSION = 1
    const val NOT_A_BACKUP = "Not a Routines backup"
    const val NEWER = "Made by a newer version of Routines"

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; prettyPrint = true }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): Result<BackupFile> {
        val version = try {
            val obj: JsonObject = json.parseToJsonElement(text).jsonObject
            obj["formatVersion"]?.jsonPrimitive?.int
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return Result.failure(IllegalArgumentException(NOT_A_BACKUP))
        if (version > FORMAT_VERSION) return Result.failure(IllegalArgumentException(NEWER))
        if (version < 1) return Result.failure(IllegalArgumentException(NOT_A_BACKUP))
        return try {
            val file = json.decodeFromString(BackupFile.serializer(), text)
            val problem = validate(file)
            if (problem != null) Result.failure(IllegalArgumentException("Backup is invalid: $problem")) else Result.success(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(NOT_A_BACKUP))
        }
    }

    /** Why [file] can't be restored safely, or null if it is fine. Checked before anything is replaced. */
    fun validate(file: BackupFile): String? {
        val w = file.water
        val day = 24 * 60
        return when {
            file.formatVersion != FORMAT_VERSION -> "unsupported format version"
            w.goalMl <= 0 -> "water goal must be positive"
            w.quickAmountsMl.isEmpty() || w.quickAmountsMl.any { it <= 0 } -> "water quick amounts are invalid"
            w.windowStartMin !in 0 until day || w.windowEndMin !in 0 until day -> "reminder window is out of range"
            w.windowStartMin >= w.windowEndMin -> "reminder window must start before it ends"
            w.reminderMinGapMin !in 15..240 || w.reminderExtraMin !in 0..120 -> "reminder timing is out of range"
            ThemeMode.entries.none { it.key == file.theme } -> "unknown theme '${file.theme}'"
            !AppTheme.isKnownKey(file.palette) -> "unknown colours '${file.palette}'"
            else -> null
        }
    }
}
