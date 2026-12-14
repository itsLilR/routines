package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.system.Brightness
import dev.lilrajoo.routines.system.MediaKey
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.system.Stream
import dev.lilrajoo.routines.system.SystemControl
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBlocksTest {

    class FakeSystemControl(var policy: Boolean = true, var write: Boolean = true) : SystemControl {
        var _ringer = Ringer.RING
        var _dnd = false
        val volumes = mutableMapOf<Stream, Int>().withDefault { 50 }
        var _brightness: Brightness = Brightness.Level(40)
        var _rotate = true
        var _timeoutMs = 30_000
        var _torch = false
        val keys = mutableListOf<MediaKey>()
        override fun ringer() = _ringer
        override fun setRinger(value: Ringer) { _ringer = value }
        var _filter = 1
        override fun dndFilter() = _filter
        override fun setDndFilter(filter: Int) {
            if (!policy) throw SecurityException("Do Not Disturb access isn't granted")
            _filter = filter
            _dnd = filter != 1
        }
        override fun dndOn() = _dnd
        override fun setDnd(on: Boolean) = setDndFilter(if (on) 2 else 1)
        override fun volumePct(stream: Stream) = volumes.getValue(stream)
        override fun setVolumePct(stream: Stream, pct: Int) { volumes[stream] = pct }
        override fun brightness() = _brightness
        override fun setBrightness(value: Brightness) {
            if (!write) throw SecurityException("Modify system settings isn't allowed")
            _brightness = value
        }
        override fun autoRotate() = _rotate
        override fun setAutoRotate(on: Boolean) { _rotate = on }
        override fun screenTimeoutMs() = _timeoutMs
        override fun setScreenTimeoutMs(ms: Int) { _timeoutMs = ms }
        override fun torchOn() = _torch
        override fun setTorch(on: Boolean) { _torch = on }
        override fun mediaKey(key: MediaKey) { keys += key }
        override fun hasPolicyAccess() = policy
        override fun canWriteSettings() = write
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private fun setup(fake: FakeSystemControl = FakeSystemControl()) =
        BlockRegistry().also { registerSystemBlocks(it, fake) } to fake

    @Test fun ringerActionSetsVibrate() = runTest {
        val (r, fake) = setup()
        val result = (r.create("action.ringer", mapOf("mode" to "vibrate")) as Action).run(ctx)
        assertTrue(result.ok)
        assertEquals(Ringer.VIBRATE, fake._ringer)
    }

    @Test fun captureThenRestoreReturnsOriginal() = runTest {
        val (r, fake) = setup()
        fake._ringer = Ringer.SILENT
        val a = r.create("action.ringer", mapOf("mode" to "vibrate")) as RestorableAction
        val saved = a.capture(ctx)
        a.run(ctx)
        assertEquals(Ringer.VIBRATE, fake._ringer)
        assertTrue(a.restore(saved, ctx).ok)
        assertEquals(Ringer.SILENT, fake._ringer)
    }

    @Test fun brightnessAutoRestoresAuto() = runTest {
        val (r, fake) = setup()
        fake._brightness = Brightness.Auto
        val a = r.create("action.brightness", mapOf("mode" to "level", "percent" to "10")) as RestorableAction
        val saved = a.capture(ctx)
        a.run(ctx)
        assertEquals(Brightness.Level(10), fake._brightness)
        a.restore(saved, ctx)
        assertEquals(Brightness.Auto, fake._brightness)
    }

    @Test fun dndRestoresExactFilter() = runTest {
        for (original in listOf(4, 3, 2, 1)) {
            val (r, fake) = setup()
            fake.setDndFilter(original)
            val a = r.create("action.dnd", mapOf("state" to "off")) as RestorableAction
            val saved = a.capture(ctx)
            a.run(ctx)
            assertEquals(1, fake._filter)
            assertTrue(a.restore(saved, ctx).ok)
            assertEquals(original, fake._filter)
        }
    }

    @Test fun brightnessRawRoundTripIsExact() = runTest {
        val (r, fake) = setup()
        fake._brightness = Brightness.Raw(300)
        val a = r.create("action.brightness", mapOf("mode" to "level", "percent" to "10")) as RestorableAction
        val saved = a.capture(ctx)
        a.run(ctx)
        a.restore(saved, ctx)
        assertEquals(Brightness.Raw(300), fake._brightness)
    }

    @Test fun brightnessRejectsBadPercent() {
        val (r, _) = setup()
        for (bad in listOf("abc", "150", "")) {
            try {
                r.create("action.brightness", mapOf("mode" to "level", "percent" to bad))
                org.junit.Assert.fail("expected failure for $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test fun torchTrackerFollowsCallbacks() {
        val t = dev.lilrajoo.routines.system.TorchTracker()
        assertFalse(t.isOn("0"))
        t.onChanged("0", true)
        assertTrue(t.isOn("0"))
        assertFalse(t.isOn("1"))
        t.onUnavailable("0")
        assertFalse(t.isOn("0"))
    }

    @Test fun dndWithoutPolicyAccessFails() = runTest {
        val (r, fake) = setup(FakeSystemControl(policy = false))
        val result = (r.create("action.dnd", mapOf("state" to "on")) as Action).run(ctx)
        assertFalse(result.ok)
        assertTrue(result.message, result.message.contains("Do Not Disturb access"))
        assertFalse(fake._dnd)
    }

    @Test fun brightnessWithoutWriteSettingsFailsWithMessage() = runTest {
        val (r, _) = setup(FakeSystemControl(write = false))
        val result = (r.create("action.brightness", mapOf("mode" to "auto")) as Action).run(ctx)
        assertFalse(result.ok)
        assertTrue(result.message.contains("Modify system settings"))
    }

    @Test fun volumeRejectsOutOfRange() {
        val (r, _) = setup()
        try {
            r.create("action.volume", mapOf("stream" to "media", "percent" to "101"))
            org.junit.Assert.fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun volumeSetsStream() = runTest {
        val (r, fake) = setup()
        assertTrue((r.create("action.volume", mapOf("stream" to "alarm", "percent" to "70")) as Action).run(ctx).ok)
        assertEquals(70, fake.volumes[Stream.ALARM])
    }

    @Test fun torchToggleFlips() = runTest {
        val (r, fake) = setup()
        val a = r.create("action.torch", mapOf("state" to "toggle")) as Action
        a.run(ctx)
        assertTrue(fake._torch)
        a.run(ctx)
        assertFalse(fake._torch)
    }

    @Test fun mediaSendsKeyAndIsNotRestorable() = runTest {
        val (r, fake) = setup()
        assertTrue((r.create("action.media", mapOf("key" to "next")) as Action).run(ctx).ok)
        assertEquals(listOf(MediaKey.NEXT), fake.keys)
        assertFalse(r.spec("action.media")!!.restorable)
        assertTrue(r.spec("action.torch")!!.restorable)
    }

    @Test fun everyRegisteredActionHasMetadata() {
        val registry = BlockRegistry()
        registerSystemBlocks(registry, FakeSystemControl())
        registerTimeBlocks(registry)
        registerPlaceBlocks(registry)
        val specs = registry.specs(Kind.ACTION) + registry.specs(Kind.TRIGGER) + registry.specs(Kind.CONDITION)
        for (s in specs) {
            assertTrue(s.id, s.group.isNotBlank() && s.description.isNotBlank() && s.icon.isNotBlank())
        }
        assertEquals(8, registry.specs(Kind.ACTION).size)
    }
}
