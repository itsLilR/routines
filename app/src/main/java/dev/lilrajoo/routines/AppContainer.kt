package dev.lilrajoo.routines

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import dev.lilrajoo.routines.data.AppDatabase
import dev.lilrajoo.routines.data.LogEntity
import dev.lilrajoo.routines.data.MIGRATION_1_2
import dev.lilrajoo.routines.data.Settings
import dev.lilrajoo.routines.data.toRule
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.RuleEngine
import dev.lilrajoo.routines.engine.describeBlock
import dev.lilrajoo.routines.engine.blocks.MacroRunner
import dev.lilrajoo.routines.engine.blocks.ModeSwitcher
import dev.lilrajoo.routines.engine.blocks.registerAppBlocks
import dev.lilrajoo.routines.engine.blocks.registerNotifyBlock
import dev.lilrajoo.routines.engine.blocks.registerDeviceBlocks
import dev.lilrajoo.routines.engine.blocks.registerExtraActions
import dev.lilrajoo.routines.engine.blocks.registerStateConditions
import dev.lilrajoo.routines.system.AndroidPhoneState
import dev.lilrajoo.routines.engine.blocks.registerPlaceBlocks
import dev.lilrajoo.routines.engine.blocks.registerRoutineBlocks
import dev.lilrajoo.routines.engine.blocks.registerSystemBlocks
import dev.lilrajoo.routines.engine.blocks.registerTailscaleBlocks
import dev.lilrajoo.routines.engine.blocks.registerTimeBlocks
import dev.lilrajoo.routines.modes.ModeManager
import dev.lilrajoo.routines.system.AndroidSystemControl
import dev.lilrajoo.routines.system.SystemControl
import dev.lilrajoo.routines.notifications.AndroidAlertNotifier
import dev.lilrajoo.routines.places.GeofenceManager
import dev.lilrajoo.routines.tailscale.AndroidTailscaleController
import dev.lilrajoo.routines.tailscale.TailscaleKeeper
import dev.lilrajoo.routines.tailscale.TailscaleRequest
import dev.lilrajoo.routines.tailscale.wantedAtPlace
import androidx.glance.appwidget.updateAll
import dev.lilrajoo.routines.water.WaterNotifications
import dev.lilrajoo.routines.water.WaterReminders
import dev.lilrajoo.routines.widget.WaterWidget
import dev.lilrajoo.routines.water.WaterRepository
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Outlives any screen; for work that must finish even when the UI that started it goes away. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val db: AppDatabase =
        Room.databaseBuilder(appContext, AppDatabase::class.java, "routines.db")
            .addMigrations(MIGRATION_1_2)
            .build()
    val ruleDao = db.ruleDao()
    val placeDao = db.placeDao()
    val drinkDao = db.drinkDao()
    val logDao = db.logDao()
    val modeDao = db.modeDao()

    val settings = Settings(appContext.settingsDataStore)

    /** Download progress (0..1) of an update in flight, or null; lives here so it survives rotation. */
    val updateProgress = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)

    val alertNotifier = AndroidAlertNotifier(appContext)

    val systemControl: SystemControl = AndroidSystemControl(appContext)

    private val tailscaleController = AndroidTailscaleController(appContext)

    val registry = BlockRegistry().also {
        registerPlaceBlocks(it)
        registerDeviceBlocks(it)
        registerStateConditions(it, AndroidPhoneState(appContext, systemControl))
        registerTimeBlocks(it)
        registerTailscaleBlocks(it, tailscaleController, alertNotifier) { on ->
            try {
                settings.setTailscaleRequest(TailscaleRequest(on, System.currentTimeMillis()))
                TailscaleKeeper.checkSoon(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Still send the switch; only the follow-up check is lost.
                Log.e(TAG, "Recording the Tailscale request failed", e)
            }
        }
        registerNotifyBlock(it, alertNotifier)
        registerSystemBlocks(it, systemControl)
        registerAppBlocks(it)
        registerExtraActions(it)
        // Providers are lazy: waterRepository and engine are built after the registry.
        registerRoutineBlocks(
            it,
            logWater = { ml -> waterRepository.logDrink(ml) },
            modes = { modeSwitcher },
            macros = { macroRunner },
        )
    }

    val tailscaleKeeper = TailscaleKeeper(
        controller = tailscaleController,
        store = settings,
        wanted = {
            wantedAtPlace(
                ruleDao.enabled().mapNotNull { entity -> runCatching { entity.toRule(registry) }.getOrNull() },
                AndroidBlockContext(appContext, settings),
            )
        },
        log = { ok, message -> logEvent("Tailscale check", message, ok) },
        notifyFailed = { alertNotifier.tailscaleFailed(true) },
    )

    val modeManager = ModeManager(
        dao = modeDao,
        registry = registry,
        ctx = { AndroidBlockContext(appContext, settings) },
        log = { title, ok, message -> logEvent(title, message, ok) },
        seedFlag = settings,
    )

    val modeSwitcher: ModeSwitcher get() = modeManager

    private val macroRunner: MacroRunner = MacroRunner { id, ctx -> engine.run(id, ctx) }

    val waterRepository = WaterRepository(
        dao = drinkDao,
        state = settings,
        clock = { ZonedDateTime.now() },
        // A new drink makes any ongoing reminder's total stale; an undo does not need that.
        onLogged = {
            try {
                WaterNotifications.cancel(appContext)
            } catch (e: Exception) {
                Log.e(TAG, "Clearing the water notification failed", e)
            }
        },
        onChanged = {
            // Widget first so the tap shows at once. Independent steps: a failure in one must not stop the other.
            try {
                WaterWidget().updateAll(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Updating water widget failed", e)
            }
            try {
                WaterReminders.scheduleNext(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Rescheduling water reminder failed", e)
            }
        },
    )

    val backupManager: dev.lilrajoo.routines.backup.BackupManager by lazy {
        dev.lilrajoo.routines.backup.BackupManager(this, appContext)
    }

    val geofenceManager = GeofenceManager(appContext, placeDao, settings)

    val engine: RuleEngine = RuleEngine(
        rules = {
            // All rules: dispatch filters on `enabled`, while run() may start a disabled macro on demand.
            ruleDao.all().mapNotNull { entity ->
                try {
                    entity.toRule(registry)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping rule '${entity.name}': ${e.message}")
                    null
                }
            }
        },
        setLastRun = { id, millis, ok -> ruleDao.setLastRun(id, millis, ok) },
        storedIds = { ruleDao.all().map { it.id }.toSet() },
        describe = { id, config -> registry.spec(id)?.let { describeBlock(it, config) } },
        log = { ruleName, result ->
            logDao.insert(
                LogEntity(
                    timestampMillis = System.currentTimeMillis(),
                    title = ruleName,
                    ok = result.ok,
                    message = result.message,
                ),
            )
        },
    )

    /** Adds an app event (notification, reset) to the Log; never throws. */
    suspend fun logEvent(title: String, message: String, ok: Boolean = true) {
        try {
            logDao.insert(LogEntity(timestampMillis = System.currentTimeMillis(), title = title, ok = ok, message = message))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Writing log entry failed", e)
        }
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
