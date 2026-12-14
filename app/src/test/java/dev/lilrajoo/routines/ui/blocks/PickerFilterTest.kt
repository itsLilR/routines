package dev.lilrajoo.routines.ui.blocks

import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerFilterTest {
    private fun spec(id: String, label: String, group: String, description: String = "") =
        BlockSpec(id, Kind.ACTION, label, emptyList(), group, description)

    private val specs = listOf(
        spec("a.ringer", "Set ringer mode", "Sound"),
        spec("a.ts", "Tailscale", "Connectivity", "VPN over WiFi or mobile"),
        spec("a.volume", "Set volume", "Sound"),
        spec("a.wifi", "Wi-Fi settings", "Connectivity", "Open WIFI panel"),
        spec("a.notify", "Notify", "Apps & info"),
    )

    @Test
    fun `empty query returns all groups in registration order`() {
        val out = filterSpecs(specs, "  ")
        assertEquals(listOf("Sound", "Connectivity", "Apps & info"), out.map { it.first })
        assertEquals(listOf("a.ringer", "a.volume"), out[0].second.map { it.id })
    }

    @Test
    fun `query matches label or description case-insensitively`() {
        val out = filterSpecs(specs, "wifi")
        assertEquals(listOf("Connectivity"), out.map { it.first })
        assertEquals(listOf("a.ts", "a.wifi"), out[0].second.map { it.id })
        assertEquals(listOf("a.ringer"), filterSpecs(specs, "RINGER").flatMap { it.second }.map { it.id })
    }

    @Test
    fun `no match gives empty list`() {
        assertEquals(emptyList<Pair<String, List<BlockSpec>>>(), filterSpecs(specs, "zzz"))
    }

    @Test
    fun `permission needed by block`() {
        assertEquals(Permission.POLICY, permissionFor("action.dnd", emptyMap()))
        assertEquals(Permission.POLICY, permissionFor("action.ringer", mapOf("mode" to "silent")))
        assertEquals(null, permissionFor("action.ringer", mapOf("mode" to "vibrate")))
        assertEquals(Permission.POLICY, permissionFor("action.volume", mapOf("stream" to "ring")))
        assertEquals(null, permissionFor("action.volume", mapOf("stream" to "media")))
        assertEquals(Permission.WRITE_SETTINGS, permissionFor("action.brightness", emptyMap()))
        assertEquals(Permission.WRITE_SETTINGS, permissionFor("action.timeout", emptyMap()))
        assertEquals(null, permissionFor("action.notify", emptyMap()))
    }
}
