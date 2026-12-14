package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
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
        return try {
            Result.success(json.decodeFromString(BackupFile.serializer(), text))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(NOT_A_BACKUP))
        }
    }
}
