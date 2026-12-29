package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.ui.theme.AppTheme
import dev.lilrajoo.routines.ui.theme.ThemeMode
import javax.crypto.SecretKey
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

/** A backup that was read, with the key from its password when one had to be typed. */
class OpenedBackup(val file: BackupFile, val key: BackupKey? = null)

object BackupCodec {
    const val FORMAT_VERSION = 1
    const val NOT_A_BACKUP = "Not a Routines backup"
    const val DAMAGED = "This backup file is damaged"
    const val PASSWORD_NEEDED = "This backup needs its password"
    const val WRONG_PASSWORD = "Wrong password, or the file is damaged"
    const val NEWER = "Made by a newer version of Routines"

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; prettyPrint = true }

    /** The backup as plain JSON; what goes into a file is [encode]. */
    internal fun toJson(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** The encrypted text to write to a file; [key] is null until a password is set. */
    fun encode(file: BackupFile, key: BackupKey?): String = BackupCrypto.encrypt(toJson(file), key)

    /**
     * The same backup as [raw] but protected with [key]; null when it already is, or when it can't be read.
     * Handles plain files, the built-in key and an earlier password.
     */
    fun reprotect(raw: String, key: BackupKey?, savedKey: (salt: String) -> SecretKey?): String? {
        if (BackupCrypto.isEncryptedWith(raw, key) || decode(raw, savedKey).isFailure) return null
        return BackupCrypto.decrypt(raw, savedKey).getOrNull()?.let { BackupCrypto.encrypt(it, key) }
    }

    /** Opens a password-protected backup with [password]. */
    fun decodeWithPassword(raw: String, password: String): Result<OpenedBackup> {
        val key = BackupCrypto.keyFor(raw, password) ?: return Result.failure(IllegalArgumentException(DAMAGED))
        return decode(raw) { key.secret }.fold(
            onSuccess = { Result.success(OpenedBackup(it, key)) },
            onFailure = { Result.failure(if (it.message == DAMAGED) IllegalArgumentException(WRONG_PASSWORD) else it) },
        )
    }

    /** Reads a backup file: password-protected, with the built-in key, or (from before v2.2.0) plain. */
    fun decode(raw: String, savedKey: (salt: String) -> SecretKey? = { null }): Result<BackupFile> {
        val text = BackupCrypto.decrypt(raw, savedKey).getOrElse { return Result.failure(it) }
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
