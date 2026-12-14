package dev.lilrajoo.routines.modes

import dev.lilrajoo.routines.data.ActiveModeEntity
import dev.lilrajoo.routines.data.ModeDao
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.blocks.ModeSwitcher
import dev.lilrajoo.routines.engine.blocks.RestorableAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/** The DataStore flag that makes the Sleep seed a one-time thing. */
interface ModeSeedFlag {
    suspend fun modesSeeded(): Boolean
    suspend fun setModesSeeded()
}

/**
 * Switches modes on and off. One mode at a time; values are captured before a mode's changes apply and
 * stored in the database, so ending a mode after a reboot still restores the user's own values.
 */
class ModeManager(
    private val dao: ModeDao,
    private val registry: BlockRegistry,
    private val ctx: () -> BlockContext,
    private val log: suspend (title: String, ok: Boolean, message: String) -> Unit,
    private val seedFlag: ModeSeedFlag? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ModeSwitcher {
    private val mutex = Mutex()

    val active: Flow<ActiveModeEntity?> = dao.observeActive()

    override suspend fun start(modeId: Long) = mutex.withLock { startLocked(modeId) }

    override suspend fun stop() = mutex.withLock { stopLocked() }

    suspend fun toggle(modeId: Long) = mutex.withLock {
        if (dao.active()?.modeId == modeId) stopLocked() else startLocked(modeId)
    }

    /** Ends the active mode if one of its end triggers matches, then starts the first mode whose start trigger does. */
    suspend fun onEvent(event: Event, onlyModeId: Long? = null) = mutex.withLock {
        val modes = dao.modes().filter { onlyModeId == null || it.id == onlyModeId }
        val current = dao.active()
        val currentMode = current?.let { a -> modes.firstOrNull { it.id == a.modeId } }
        if (currentMode != null && matches(currentMode, event, start = false)) stopLocked()
        val activeId = dao.active()?.modeId
        val toStart = modes.firstOrNull { it.id != activeId && matches(it, event, start = true) }
        if (toStart != null) startLocked(toStart.id)
    }

    suspend fun seedSleepIfEmpty() = mutex.withLock {
        val flag = seedFlag
        if (flag != null && flag.modesSeeded()) return@withLock
        if (dao.modes().isEmpty()) {
            dao.upsert(
                ModeEntity(
                    name = "Sleep",
                    color = SLEEP_COLOR,
                    icon = "bedtime",
                    changesJson = encodeModeBlocks(listOf("action.ringer" to mapOf("mode" to "vibrate"))),
                    startTriggersJson = "[]",
                    endTriggersJson = "[]",
                    sortOrder = 0,
                ),
            )
        }
        flag?.setModesSeeded()
    }

    private suspend fun matches(mode: ModeEntity, event: Event, start: Boolean): Boolean = try {
        val triggers = if (start) mode.startTriggers(registry) else mode.endTriggers(registry)
        triggers.any { it.matches(event) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Mode '${mode.name}'", false, "Trigger can't be read: ${e.message}")
        false
    }

    private suspend fun startLocked(modeId: Long) {
        val existing = dao.active()
        if (existing?.modeId == modeId) return
        // Restore the previous mode first, so this one captures the user's real values.
        if (existing != null) stopLocked()
        val mode = dao.byId(modeId)
        if (mode == null) {
            log("Mode #$modeId", false, "Mode no longer exists")
            return
        }
        val title = "Mode '${mode.name}' on"
        val changes = try {
            decodeModeBlocks(mode.changesJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(title, false, "Changes can't be read: ${e.message}")
            return
        }
        val context = ctx()
        val notes = mutableListOf<String>()
        var ok = true
        // Capture everything first and store it, so a crash while applying still leaves a restore record.
        val saved = LinkedHashMap<String, String>()
        val toApply = mutableListOf<RestorableAction>()
        changes.forEachIndexed { index, (id, config) ->
            try {
                val action = registry.create(id, config) as? RestorableAction
                if (action == null) {
                    ok = false
                    notes += "$id can't be undone, skipped"
                    return@forEachIndexed
                }
                saved[index.toString()] = action.capture(context)
                toApply += action
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ok = false
                notes += "$id skipped: can't read current value (${e.message})"
            }
        }
        dao.setActive(ActiveModeEntity(modeId = modeId, startedMillis = clock(), savedJson = encodeSaved(saved)))
        for (action in toApply) {
            val result = try {
                action.run(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dev.lilrajoo.routines.engine.ActionResult(false, "${action.id} failed: ${e.message}")
            }
            if (!result.ok) ok = false
            notes += result.message
        }
        log(title, ok, notes.joinToString("; ").ifEmpty { "No changes" })
    }

    private suspend fun stopLocked() {
        val active = dao.active() ?: return
        val mode = dao.byId(active.modeId)
        val title = "Mode '${mode?.name ?: "#${active.modeId}"}' off"
        if (mode == null) {
            dao.clearActive()
            log(title, false, "Mode was deleted; its settings could not be restored")
            return
        }
        val context = ctx()
        val notes = mutableListOf<String>()
        var ok = true
        val changes = try {
            decodeModeBlocks(mode.changesJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ok = false
            notes += "Changes can't be read: ${e.message}"
            emptyList()
        }
        val saved = try {
            decodeSaved(active.savedJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ok = false
            notes += "Saved values can't be read: ${e.message}"
            emptyMap()
        }
        // Undo in reverse order of applying; one failure must not stop the rest.
        for ((key, value) in saved.entries.reversed()) {
            val index = key.toIntOrNull()
            val change = index?.let { changes.getOrNull(it) }
            if (change == null) {
                ok = false
                notes += "Change $key no longer exists, not restored"
                continue
            }
            val result = try {
                val action = registry.create(change.first, change.second) as? RestorableAction
                    ?: throw IllegalStateException("${change.first} can't be restored")
                action.restore(value, context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dev.lilrajoo.routines.engine.ActionResult(false, "${change.first} restore failed: ${e.message}")
            }
            if (!result.ok) ok = false
            notes += result.message
        }
        dao.clearActive()
        log(title, ok, notes.joinToString("; ").ifEmpty { "Nothing to restore" })
    }

    private companion object {
        const val SLEEP_COLOR = 0xFF5C6BC0.toInt()
    }
}
