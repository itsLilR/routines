package dev.lilrajoo.routines.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
        assertEquals(nine, resolveWindow(-5, 20 * 60).first)
        assertEquals(LocalTime.of(10, 0) to ten, resolveWindow(10 * 60, null))
    }

    /** In-memory DataStore: updateData is serialised like the real one, without touching the file system. */
    private class FakeStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        private val lock = Mutex()
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            lock.withLock { transform(state.value).also { state.value = it } }
    }

    private fun withSettings(block: suspend (Settings) -> Unit) {
        runBlocking { block(Settings(FakeStore())) }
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
