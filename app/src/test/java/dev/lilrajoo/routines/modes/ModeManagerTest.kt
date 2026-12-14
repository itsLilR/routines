package dev.lilrajoo.routines.modes

import dev.lilrajoo.routines.data.ActiveModeEntity
import dev.lilrajoo.routines.data.ModeDao
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.blocks.RestorableAction
import dev.lilrajoo.routines.engine.blocks.SystemBlocksTest.FakeSystemControl
import dev.lilrajoo.routines.engine.blocks.registerPlaceBlocks
import dev.lilrajoo.routines.engine.blocks.registerSystemBlocks
import dev.lilrajoo.routines.engine.blocks.registerTimeBlocks
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.system.Stream
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeManagerTest {

    class FakeModeDao : ModeDao {
        val modesFlow = MutableStateFlow<List<ModeEntity>>(emptyList())
        val activeFlow = MutableStateFlow<ActiveModeEntity?>(null)
        private var nextId = 1L
        override fun observeModes(): Flow<List<ModeEntity>> = modesFlow
        override suspend fun modes() = modesFlow.value.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        override suspend fun byId(id: Long) = modesFlow.value.firstOrNull { it.id == id }
        override suspend fun upsert(mode: ModeEntity): Long {
            val m = if (mode.id == 0L) mode.copy(id = nextId++) else mode
            modesFlow.value = modesFlow.value.filter { it.id != m.id } + m
            return m.id
        }
        override suspend fun delete(id: Long) { modesFlow.value = modesFlow.value.filter { it.id != id } }
        override suspend fun deleteAll() { modesFlow.value = emptyList() }
        override suspend fun active() = activeFlow.value
        override fun observeActive(): Flow<ActiveModeEntity?> = activeFlow
        var failSet = false
        var failClear = false
        override suspend fun setActive(active: ActiveModeEntity) {
            if (failSet) throw IllegalStateException("disk full")
            activeFlow.value = active
        }
        override suspend fun clearActive() {
            if (failClear) throw IllegalStateException("disk full")
            activeFlow.value = null
        }
    }

    class FakeFlag : ModeSeedFlag {
        var seeded = false
        override suspend fun modesSeeded() = seeded
        override suspend fun setModesSeeded() { seeded = true }
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 14, 22, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private val dao = FakeModeDao()
    private val sys = FakeSystemControl()
    private val flag = FakeFlag()
    private val logs = mutableListOf<Triple<String, Boolean, String>>()
    private val events = mutableListOf<String>()

    /** A restorable action that records its calls and can fail on restore. */
    private inner class Probe(override val config: Map<String, String>) : RestorableAction {
        override val id = "test.probe"
        override suspend fun run(ctx: BlockContext): ActionResult {
            events += "run ${config["n"]}"; return ActionResult(true, "probe ${config["n"]}")
        }
        override suspend fun capture(ctx: BlockContext): String {
            events += "capture ${config["n"]} ringer=${sys._ringer}"
            if (config["captureFails"] == "true") throw IllegalStateException("cannot read")
            return "p${config["n"]}"
        }
        override suspend fun restore(saved: String, ctx: BlockContext): ActionResult {
            events += "restore ${config["n"]} $saved"
            return if (config["restoreFails"] == "true") ActionResult(false, "restore broke") else ActionResult(true, "ok")
        }
    }

    private val registry = BlockRegistry().also {
        registerSystemBlocks(it, sys)
        registerPlaceBlocks(it)
        registerTimeBlocks(it)
        it.register(BlockSpec("test.probe", Kind.ACTION, "Probe", emptyList())) { cfg -> Probe(cfg) }
    }

    private fun manager() = ModeManager(dao, registry, { ctx }, { t, ok, m -> logs += Triple(t, ok, m) }, flag)

    private suspend fun mode(
        name: String,
        changes: List<Pair<String, Map<String, String>>>,
        start: List<Pair<String, Map<String, String>>> = emptyList(),
        end: List<Pair<String, Map<String, String>>> = emptyList(),
    ) = dao.upsert(
        ModeEntity(
            name = name, color = 0, icon = "",
            changesJson = encodeModeBlocks(changes),
            startTriggersJson = encodeModeBlocks(start),
            endTriggersJson = encodeModeBlocks(end),
            sortOrder = 0,
        ),
    )

    @Test fun `start captures then applies and saves the captured values`() = runTest {
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        manager().start(id)
        assertEquals(Ringer.VIBRATE, sys._ringer)
        assertNotNull(dao.active())
        val active = dao.active()!!
        assertEquals(id, active.modeId)
        assertEquals(listOf(SavedChange("action.ringer", mapOf("mode" to "vibrate"), "RING")), decodeSaved(active.savedJson))
        assertEquals(id, manager().active.first()?.modeId)
        assertTrue(logs.last().second)
    }

    @Test fun `stop restores the captured ringer and clears active`() = runTest {
        sys._ringer = Ringer.SILENT
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.start(id)
        m.stop()
        assertEquals(Ringer.SILENT, sys._ringer)
        assertNull(dao.active())
        assertTrue(logs.last().second)
    }

    @Test fun `starting B while A is on restores A before B captures`() = runTest {
        sys._ringer = Ringer.RING
        val a = mode("A", listOf("action.ringer" to mapOf("mode" to "silent")))
        val b = mode("B", listOf("test.probe" to mapOf("n" to "1"), "action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.start(a)
        assertEquals(Ringer.SILENT, sys._ringer)
        m.start(b)
        assertEquals("capture 1 ringer=RING", events.first())
        assertEquals(Ringer.VIBRATE, sys._ringer)
        assertEquals(listOf("p1", "RING"), decodeSaved(dao.active()!!.savedJson).map { it.saved })
        m.stop()
        assertEquals(Ringer.RING, sys._ringer)
    }

    @Test fun `a restore failure is logged and the other restores still run`() = runTest {
        sys._ringer = Ringer.SILENT
        val id = mode(
            "M",
            listOf(
                "action.ringer" to mapOf("mode" to "vibrate"),
                "test.probe" to mapOf("n" to "2", "restoreFails" to "true"),
                "action.volume" to mapOf("stream" to "media", "percent" to "10"),
            ),
        )
        val m = manager()
        m.start(id)
        m.stop()
        assertEquals(Ringer.SILENT, sys._ringer)
        assertEquals(50, sys.volumePct(Stream.MEDIA))
        assertTrue("restore 2 p2" in events)
        val last = logs.last()
        assertFalse(last.second)
        assertTrue(last.third, last.third.contains("restore broke"))
        assertNull(dao.active())
    }

    @Test fun `a failed capture skips that change and is logged`() = runTest {
        val id = mode(
            "M",
            listOf(
                "test.probe" to mapOf("n" to "1", "captureFails" to "true"),
                "action.ringer" to mapOf("mode" to "vibrate"),
            ),
        )
        manager().start(id)
        assertFalse("run 1" in events)
        assertEquals(Ringer.VIBRATE, sys._ringer)
        assertEquals(listOf(SavedChange("action.ringer", mapOf("mode" to "vibrate"), "RING")), decodeSaved(dao.active()!!.savedJson))
        assertFalse(logs.last().second)
    }

    @Test fun `seed runs once even if the user later deletes Sleep`() = runTest {
        val m = manager()
        m.seedSleepIfEmpty()
        val sleep = dao.modes().single()
        assertEquals("Sleep", sleep.name)
        assertEquals(listOf("action.ringer" to mapOf("mode" to "vibrate")), decodeModeBlocks(sleep.changesJson))
        dao.delete(sleep.id)
        m.seedSleepIfEmpty()
        manager().seedSleepIfEmpty()
        assertTrue(dao.modes().isEmpty())
    }

    @Test fun `seed does nothing when modes already exist`() = runTest {
        mode("Mine", emptyList())
        manager().seedSleepIfEmpty()
        assertEquals(listOf("Mine"), dao.modes().map { it.name })
        assertTrue(flag.seeded)
    }

    @Test fun `a rebuilt manager restores from the dao`() = runTest {
        sys._ringer = Ringer.SILENT
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        manager().start(id)
        // Simulated reboot: a brand new manager, same database.
        manager().stop()
        assertEquals(Ringer.SILENT, sys._ringer)
        assertNull(dao.active())
    }

    @Test fun `toggle switches the mode on and off`() = runTest {
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.toggle(id)
        assertEquals(id, dao.active()?.modeId)
        m.toggle(id)
        assertNull(dao.active())
        assertEquals(Ringer.RING, sys._ringer)
    }

    @Test fun `deleting the active mode restores it first`() = runTest {
        sys._ringer = Ringer.SILENT
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.start(id)
        m.deleteMode(id)
        assertEquals(Ringer.SILENT, sys._ringer)
        assertNull(dao.active())
        assertNull(dao.byId(id))
    }

    @Test fun `starting a missing mode logs a failure`() = runTest {
        manager().start(99)
        assertNull(dao.active())
        assertFalse(logs.last().second)
    }

    @Test fun `onEvent starts and ends modes by their triggers`() = runTest {
        val id = mode(
            "Office",
            listOf("action.ringer" to mapOf("mode" to "silent")),
            start = listOf("trigger.arrive_place" to mapOf("placeId" to "5")),
            end = listOf("trigger.leave_place" to mapOf("placeId" to "5")),
        )
        val m = manager()
        m.onEvent(Event.PlaceArrived(5))
        assertEquals(id, dao.active()?.modeId)
        assertEquals(Ringer.SILENT, sys._ringer)
        m.onEvent(Event.PlaceArrived(5))
        m.onEvent(Event.PlaceLeft(5))
        assertNull(dao.active())
        assertEquals(Ringer.RING, sys._ringer)
        m.onEvent(Event.TimeTick(LocalTime.NOON))
        assertNull(dao.active())
    }

    @Test fun `mode time trigger request codes`() {
        assertEquals(50_000 + 3 * 16 + 0, modeRequestCode(3, 0))
        assertEquals(50_000 + 3 * 16 + 8, modeRequestCode(3, 8))
    }

    @Test fun `deleting the active mode then stopping still restores the ringer`() = runTest {
        sys._ringer = Ringer.SILENT
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.start(id)
        dao.delete(id)
        m.stop()
        assertEquals(Ringer.SILENT, sys._ringer)
        assertNull(dao.active())
        assertTrue(logs.last().second)
    }

    @Test fun `editing and reordering the active mode then stopping restores the original values`() = runTest {
        sys._ringer = Ringer.SILENT
        sys.volumes[Stream.MEDIA] = 30
        val id = mode(
            "M",
            listOf(
                "action.ringer" to mapOf("mode" to "vibrate"),
                "action.volume" to mapOf("stream" to "media", "percent" to "80"),
            ),
        )
        val m = manager()
        m.start(id)
        dao.upsert(
            dao.byId(id)!!.copy(
                changesJson = encodeModeBlocks(
                    listOf(
                        "action.volume" to mapOf("stream" to "alarm", "percent" to "5"),
                        "action.dnd" to mapOf("state" to "on"),
                    ),
                ),
            ),
        )
        m.stop()
        assertEquals(Ringer.SILENT, sys._ringer)
        assertEquals(30, sys.volumePct(Stream.MEDIA))
        assertEquals(50, sys.volumePct(Stream.ALARM))
        assertFalse(sys._dnd)
    }

    @Test fun `a failed setActive is logged and nothing is applied`() = runTest {
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        dao.failSet = true
        manager().start(id)
        assertEquals(Ringer.RING, sys._ringer)
        assertFalse(logs.last().second)
    }

    @Test fun `a failed clearActive is logged`() = runTest {
        val id = mode("Sleep", listOf("action.ringer" to mapOf("mode" to "vibrate")))
        val m = manager()
        m.start(id)
        dao.failClear = true
        m.stop()
        assertEquals(Ringer.RING, sys._ringer)
        assertFalse(logs.last().second)
        assertTrue(logs.last().third, logs.last().third.contains("disk full"))
    }

    @Test fun `an event that ends the active mode does not restart it`() = runTest {
        val id = mode(
            "Loop",
            listOf("action.ringer" to mapOf("mode" to "silent")),
            start = listOf("trigger.arrive_place" to mapOf("placeId" to "5")),
            end = listOf("trigger.arrive_place" to mapOf("placeId" to "5")),
        )
        val m = manager()
        m.start(id)
        m.onEvent(Event.PlaceArrived(5))
        assertNull(dao.active())
        assertEquals(Ringer.RING, sys._ringer)
    }

    @Test fun `request code range check`() {
        assertTrue(modeRequestCodeInRange(1))
        assertTrue(modeRequestCode(MAX_MODE_ID, 15) > 0)
        assertFalse(modeRequestCodeInRange(MAX_MODE_ID + 1))
    }
}
