package dev.lilrajoo.routines.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.ui.theme.AppTheme
import dev.lilrajoo.routines.ui.theme.ThemeMode
import dev.lilrajoo.routines.water.WaterReminders
import java.time.LocalTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps `routines-backup.json` in a user-chosen folder up to date, and restores from such a file. */
class BackupManager(private val container: AppContainer, context: Context) {
    private val appContext = context.applicationContext
    private val writeLock = Mutex()

    /**
     * Begins watching rules, modes, places, areas and settings. The first emission is the state at launch and is
     * never written (it could overwrite a backup that was made before a reinstall); only later changes write,
     * 3 s after the last one, and only while a folder is chosen.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        scope.launch { encryptOldFile() }
        scope.launch {
            combine(
                container.ruleDao.observeAll(),
                container.modeDao.observeModes(),
                container.placeDao.observePlaces(),
                container.placeDao.observeAreas(),
                container.settings.backupSettings,
            ) { rules, modes, places, areas, settings -> listOf(rules, modes, places, areas, settings) }
                .distinctUntilChanged()
                .drop(1)
                .debounce(WRITE_DELAY_MS)
                .collect { writeNow() }
        }
    }

    /**
     * Remembers [uri] as the backup folder (with permission that survives reboots). An existing backup file there
     * is left alone, so picking the old folder after a reinstall can't overwrite it with fresh-install data;
     * the file is created only when the folder has none.
     */
    suspend fun setFolder(uri: Uri) {
        appContext.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        container.settings.setBackupTreeUri(uri.toString())
        val exists = try {
            withContext(Dispatchers.IO) {
                DocumentFile.fromTreeUri(appContext, uri)?.findFile(FILE_NAME)?.exists() == true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!exists) writeNow()
    }

    /** The backup file inside the folder [treeUri], or null when there is none (or the folder can't be read). */
    suspend fun findBackupIn(treeUri: Uri): Uri? = try {
        withContext(Dispatchers.IO) {
            DocumentFile.fromTreeUri(appContext, treeUri)?.findFile(FILE_NAME)?.takeIf { it.exists() }?.uri
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Looking for a backup failed", e)
        null
    }

    /** Writes the current data as a backup to a document the user created (Export a copy). */
    suspend fun exportTo(uri: Uri): Result<Unit> = try {
        val text = BackupCodec.encode(snapshot())
        withContext(Dispatchers.IO) { writeAndVerify(uri, text.toByteArray(Charsets.UTF_8)) }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Export failed", e)
        Result.failure(e)
    }

    /**
     * Backups were plain text before v2.2.0: swaps the one in the backup folder for an encrypted copy of itself.
     * It converts the file's own contents rather than writing the current data, so nothing in it can be lost.
     */
    private suspend fun encryptOldFile() = writeLock.withLock {
        val treeUri = container.settings.backupTreeUri.first()?.let(Uri::parse) ?: return@withLock
        try {
            withContext(Dispatchers.IO) {
                val uri = DocumentFile.fromTreeUri(appContext, treeUri)?.findFile(FILE_NAME)?.uri ?: return@withContext
                val raw = readText(uri) ?: return@withContext
                BackupCodec.encryptPlain(raw)?.let { writeSafely(treeUri, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The plain file still restores, and the next change writes an encrypted one.
            Log.e(TAG, "Encrypting the old backup failed", e)
        }
    }

    private fun readText(uri: Uri): String? =
        appContext.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }

    /** Writes the backup file now; failures are stored in settings and logged, never thrown. */
    suspend fun writeNow() = writeLock.withLock {
        val treeUri = container.settings.backupTreeUri.first() ?: return@withLock
        try {
            val text = BackupCodec.encode(snapshot())
            withContext(Dispatchers.IO) { writeSafely(Uri.parse(treeUri), text) }
            container.settings.setBackupSaved(System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Writing backup failed", e)
            val message = e.message ?: e.javaClass.simpleName
            try {
                container.settings.setBackupError(message)
            } catch (inner: CancellationException) {
                throw inner
            } catch (inner: Exception) {
                Log.e(TAG, "Recording backup error failed", inner)
            }
            container.logEvent("Backup", "Couldn't save backup: $message", ok = false)
        }
    }

    /**
     * SAF can't rename over an existing document atomically, so a valid copy is kept at every moment instead:
     * the text goes to a temp document first and is read back and checked; only then is the real file
     * truncated and rewritten (and checked again); the temp copy is deleted last. A crash mid-write leaves the
     * verified temp copy next to the file.
     */
    private fun writeSafely(treeUri: Uri, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val tree = DocumentFile.fromTreeUri(appContext, treeUri)
            ?: throw IllegalStateException("Backup folder is not available")
        tree.findFile(TEMP_NAME)?.delete()
        val temp = tree.createFile("application/octet-stream", TEMP_NAME)
            ?: throw IllegalStateException("Couldn't create a temporary file in the backup folder")
        writeAndVerify(temp.uri, bytes)
        val file = tree.findFile(FILE_NAME) ?: tree.createFile("application/json", FILE_NAME)
            ?: throw IllegalStateException("Couldn't create $FILE_NAME in the backup folder")
        writeAndVerify(file.uri, bytes)
        temp.delete()
    }

    private fun writeAndVerify(uri: Uri, bytes: ByteArray) {
        val out = appContext.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Couldn't open the backup file for writing")
        out.use { it.write(bytes) }
        val back = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (back == null || !back.contentEquals(bytes)) throw IllegalStateException("Backup file didn't read back correctly")
    }

    /** Reads and checks a backup file; a failure carries a message fit to show the user. */
    suspend fun readFrom(uri: Uri): Result<BackupFile> = try {
        val text = withContext(Dispatchers.IO) { readText(uri) }
        if (text == null) Result.failure(IllegalStateException("Couldn't open the file")) else BackupCodec.decode(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Replaces rules, modes, places and areas in one transaction, then re-arms everything. An invalid file is
     * refused before anything changes. On success the list holds warnings (settings or re-arming that failed),
     * each of which is also logged; empty means everything worked.
     */
    suspend fun restore(file: BackupFile): Result<List<String>> {
        BackupCodec.validate(file)?.let { problem ->
            container.logEvent("Backup restore", "Refused: $problem", ok = false)
            return Result.failure(IllegalArgumentException("Backup is invalid: $problem"))
        }
        val warnings = mutableListOf<String>()
        try {
            // An active mode's restore record belongs to the data being replaced; undo it first.
            container.modeManager.stop()
            val oldRuleIds = container.ruleDao.all().map { it.id }
            val oldModeIds = container.modeDao.modes().map { it.id }
            container.db.withTransaction {
                container.ruleDao.deleteAll()
                container.modeDao.deleteAll()
                container.placeDao.deleteAllAreas()
                container.placeDao.deleteAllPlaces()
                file.places.forEach { container.placeDao.insertPlace(it) }
                file.areas.forEach { container.placeDao.insertArea(it) }
                file.rules.forEach { container.ruleDao.upsert(it) }
                file.modes.forEach { container.modeDao.upsert(it) }
            }
            step(warnings, "Applying water and theme settings") { applySettings(file) }
            step(warnings, "Cancelling old alarms") {
                oldRuleIds.forEach { TimeTriggerScheduler.cancel(appContext, it) }
                oldModeIds.forEach { TimeTriggerScheduler.cancelMode(appContext, it) }
            }
            step(warnings, "Registering geofences") { container.geofenceManager.registerAll() }
            step(warnings, "Arming time triggers") {
                if (!TimeTriggerScheduler.rearmAllSafely(appContext)) error("some alarms could not be set")
            }
            step(warnings, "Scheduling water reminder") { WaterReminders.scheduleNext(appContext) }
            container.logEvent(
                "Backup restored",
                "${file.rules.size} rules, ${file.modes.size} modes, ${file.places.size} places" +
                    if (warnings.isEmpty()) "" else "; warnings: ${warnings.joinToString("; ")}",
                ok = warnings.isEmpty(),
            )
            // The restored data is now what the folder should hold.
            writeNow()
            return Result.success(warnings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Restore failed", e)
            container.logEvent("Backup restore", "Restore failed: ${e.message}", ok = false)
            return Result.failure(e)
        }
    }

    private suspend fun applySettings(file: BackupFile) {
        val s = container.settings
        val w = file.water
        s.setGoalMl(w.goalMl)
        s.setReminderTiming(w.reminderMinGapMin, w.reminderExtraMin)
        // After setGoalMl, so the restored history replaces the change it just recorded.
        s.restoreStreakState(w.goalHistory, w.streakRestores)
        s.setQuickAmountsMl(w.quickAmountsMl)
        s.setWindow(
            LocalTime.of(w.windowStartMin / 60, w.windowStartMin % 60),
            LocalTime.of(w.windowEndMin / 60, w.windowEndMin % 60),
        )
        s.setWaterPlaceIds(w.placeIds.toSet())
        s.setLiveCardEnabled(w.liveCard)
        s.setThemeMode(ThemeMode.fromKey(file.theme))
        s.setAppTheme(AppTheme.fromKey(file.palette))
        s.setPureBlack(file.pureBlack)
    }

    /** Each step independent: one failing must not leave the others un-done; failures become logged warnings. */
    private suspend fun step(warnings: MutableList<String>, what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$what after restore failed", e)
            val message = "$what failed: ${e.message}"
            warnings += message
            container.logEvent("Backup restore", message, ok = false)
        }
    }

    private suspend fun snapshot(): BackupFile {
        val (water, theme, palette, pureBlack) = container.settings.backupSettings.first()
        return BackupFile(
            rules = container.ruleDao.all(),
            modes = container.modeDao.modes(),
            places = container.placeDao.places(),
            areas = container.placeDao.areas(),
            water = water,
            theme = theme,
            palette = palette,
            pureBlack = pureBlack,
        )
    }

    companion object {
        const val FILE_NAME = "routines-backup.json"
        private const val TEMP_NAME = "routines-backup.json.tmp"
        private const val WRITE_DELAY_MS = 3000L
        private const val TAG = "BackupManager"
    }
}
