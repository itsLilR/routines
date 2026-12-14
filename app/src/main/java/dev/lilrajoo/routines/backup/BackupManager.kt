package dev.lilrajoo.routines.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps `routines-backup.json` in a user-chosen folder up to date, and restores from such a file. */
class BackupManager(private val container: AppContainer, context: Context) {
    private val appContext = context.applicationContext
    private val writeLock = Mutex()

    /** Begins watching rules, modes, places, areas and settings; writes 3 s after the last change while a folder is chosen. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(
                container.ruleDao.observeAll(),
                container.modeDao.observeModes(),
                container.placeDao.observePlaces(),
                container.placeDao.observeAreas(),
                container.settings.backupSettings,
            ) { _, _, _, _, _ -> Unit }
                .debounce(WRITE_DELAY_MS)
                .collect { writeNow() }
        }
    }

    /** Remembers [uri] as the backup folder (with permission that survives reboots) and writes the file at once. */
    suspend fun setFolder(uri: Uri) {
        appContext.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        container.settings.setBackupTreeUri(uri.toString())
        writeNow()
    }

    /** Writes the backup file now; failures are stored in settings and logged, never thrown. */
    suspend fun writeNow() = writeLock.withLock {
        val treeUri = container.settings.backupTreeUri.first() ?: return@withLock
        try {
            val text = BackupCodec.encode(snapshot())
            withContext(Dispatchers.IO) {
                val tree = DocumentFile.fromTreeUri(appContext, Uri.parse(treeUri))
                    ?: throw IllegalStateException("Backup folder is not available")
                val file = tree.findFile(FILE_NAME)
                    ?: tree.createFile("application/json", FILE_NAME)
                    ?: throw IllegalStateException("Couldn't create $FILE_NAME in the backup folder")
                val out = appContext.contentResolver.openOutputStream(file.uri, "wt")
                    ?: throw IllegalStateException("Couldn't open $FILE_NAME for writing")
                out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            }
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

    /** Reads and checks a backup file; a failure carries a message fit to show the user. */
    suspend fun readFrom(uri: Uri): Result<BackupFile> = try {
        val text = withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        if (text == null) Result.failure(IllegalStateException("Couldn't open the file")) else BackupCodec.decode(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Replaces rules, modes, places and areas in one transaction (current data stays if it fails), then re-arms everything. */
    suspend fun restore(file: BackupFile): Result<Unit> {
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
            applySettings(file)
            oldRuleIds.forEach { TimeTriggerScheduler.cancel(appContext, it) }
            oldModeIds.forEach { TimeTriggerScheduler.cancelMode(appContext, it) }
            afterRestore()
            container.logEvent(
                "Backup restored",
                "${file.rules.size} rules, ${file.modes.size} modes, ${file.places.size} places",
            )
            return Result.success(Unit)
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
        s.setQuickAmountsMl(w.quickAmountsMl)
        val start = LocalTime.of(w.windowStartMin / 60, w.windowStartMin % 60)
        val end = LocalTime.of(w.windowEndMin / 60, w.windowEndMin % 60)
        if (start < end) s.setWindow(start, end)
        s.setWaterPlaceIds(w.placeIds.toSet())
        s.setLiveCardEnabled(w.liveCard)
        s.setThemeMode(ThemeMode.fromKey(file.theme))
    }

    /** Each step independent: one failing must not leave the others un-armed. */
    private suspend fun afterRestore() {
        step("Registering geofences") { container.geofenceManager.registerAll() }
        step("Arming time triggers") { TimeTriggerScheduler.rearmAllSafely(appContext) }
        step("Scheduling water reminder") { WaterReminders.scheduleNext(appContext) }
    }

    private suspend fun step(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$what after restore failed", e)
            container.logEvent("Backup restore", "$what failed: ${e.message}", ok = false)
        }
    }

    private suspend fun snapshot(): BackupFile {
        val (water, theme) = container.settings.backupSettings.first()
        return BackupFile(
            rules = container.ruleDao.all(),
            modes = container.modeDao.modes(),
            places = container.placeDao.places(),
            areas = container.placeDao.areas(),
            water = water,
            theme = theme,
        )
    }

    companion object {
        const val FILE_NAME = "routines-backup.json"
        private const val WRITE_DELAY_MS = 3000L
        private const val TAG = "BackupManager"
    }
}
