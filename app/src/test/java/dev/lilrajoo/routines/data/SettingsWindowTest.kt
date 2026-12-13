package dev.lilrajoo.routines.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class SettingsWindowTest {
    private val nine = LocalTime.of(9, 0)
    private val ten = LocalTime.of(22, 0)

    @Test
    fun `a valid stored pair is used`() {
        assertEquals(LocalTime.of(13, 0) to LocalTime.of(20, 0), resolveWindow(13 * 60, 20 * 60))
    }

    @Test
    fun `start not before end falls back to the defaults`() {
        assertEquals(nine to ten, resolveWindow(13 * 60, 12 * 60))
        assertEquals(nine to ten, resolveWindow(9 * 60, 9 * 60))
    }

    @Test
    fun `missing or out of range values fall back to the defaults`() {
        assertEquals(nine to ten, resolveWindow(null, null))
        assertEquals(nine to ten, resolveWindow(-5, 20 * 60))
        assertEquals(LocalTime.of(10, 0) to ten, resolveWindow(10 * 60, null))
    }

    private fun withSettings(block: suspend (Settings) -> Unit) {
        val file = File.createTempFile("settings-test", ".preferences_pb").also { it.delete() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { file }
            runBlocking { block(Settings(store)) }
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    @Test
    fun `setWindow stores both ends together`() = withSettings { settings ->
        settings.setWindow(LocalTime.of(13, 0), LocalTime.of(20, 0))
        assertEquals(LocalTime.of(13, 0), settings.windowStart.first())
        assertEquals(LocalTime.of(20, 0), settings.windowEnd.first())
    }

    @Test
    fun `setWindow rejects a bad pair and keeps the old window`() = withSettings { settings ->
        settings.setWindow(LocalTime.of(10, 0), LocalTime.of(18, 0))
        try {
            settings.setWindow(LocalTime.of(20, 0), LocalTime.of(12, 0))
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertEquals(LocalTime.of(10, 0), settings.windowStart.first())
        assertEquals(LocalTime.of(18, 0), settings.windowEnd.first())
    }

    @Test
    fun `updateWaterPlaceIds transforms the stored set`() = withSettings { settings ->
        settings.setWaterPlaceIds(setOf(1L, 2L))
        settings.updateWaterPlaceIds { it - 1L }
        assertEquals(setOf(2L), settings.waterPlaceIds.first())
    }
}
