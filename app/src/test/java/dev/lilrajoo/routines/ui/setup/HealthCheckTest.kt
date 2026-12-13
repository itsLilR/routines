package dev.lilrajoo.routines.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthCheckTest {
    private val allOk = PermissionSnapshot(
        notifications = true,
        popupAllowed = true,
        fineLocation = true,
        backgroundLocation = true,
        exactAlarms = true,
        batteryUnrestricted = true,
        colorOsAutostartConfirmed = true,
    )

    @Test
    fun itemsComeInTheDocumentedOrder() {
        assertEquals(
            listOf(
                HealthIds.NOTIFICATIONS,
                HealthIds.POPUP,
                HealthIds.FINE_LOCATION,
                HealthIds.BACKGROUND_LOCATION,
                HealthIds.EXACT_ALARMS,
                HealthIds.BATTERY,
                HealthIds.COLOROS_AUTOSTART,
            ),
            healthItems(allOk).map { it.id },
        )
    }

    @Test
    fun okFlagsFollowTheSnapshot() {
        val items = healthItems(
            allOk.copy(notifications = false, exactAlarms = false, colorOsAutostartConfirmed = false),
        ).associateBy { it.id }
        assertFalse(items.getValue(HealthIds.NOTIFICATIONS).ok)
        assertTrue(items.getValue(HealthIds.FINE_LOCATION).ok)
        assertTrue(items.getValue(HealthIds.BACKGROUND_LOCATION).ok)
        assertFalse(items.getValue(HealthIds.EXACT_ALARMS).ok)
        assertTrue(items.getValue(HealthIds.BATTERY).ok)
        assertFalse(items.getValue(HealthIds.COLOROS_AUTOSTART).ok)
    }

    @Test
    fun onlyPopupAndColorOsAutostartAreOptional() {
        val optional = healthItems(allOk).filterNot { it.required }.map { it.id }
        assertEquals(listOf(HealthIds.POPUP, HealthIds.COLOROS_AUTOSTART), optional)
    }

    @Test
    fun popupIsNotRequiredAndFollowsTheSnapshot() {
        val item = healthItems(allOk.copy(popupAllowed = false)).first { it.id == HealthIds.POPUP }
        assertFalse(item.required)
        assertFalse(item.ok)
        assertTrue(allRequiredOk(healthItems(allOk.copy(popupAllowed = false))))
    }

    @Test
    fun allRequiredOkWhenEverythingGranted() {
        assertTrue(allRequiredOk(healthItems(allOk)))
    }

    @Test
    fun allRequiredOkIgnoresTheUnconfirmedAutostartItem() {
        assertTrue(allRequiredOk(healthItems(allOk.copy(colorOsAutostartConfirmed = false))))
    }

    @Test
    fun allRequiredOkFalseWhenARequiredItemIsMissing() {
        assertFalse(allRequiredOk(healthItems(allOk.copy(batteryUnrestricted = false))))
    }

    @Test
    fun backgroundLocationIsNotOkWithoutFineLocation() {
        val items = healthItems(allOk.copy(fineLocation = false)).associateBy { it.id }
        assertFalse(items.getValue(HealthIds.FINE_LOCATION).ok)
        assertFalse(items.getValue(HealthIds.BACKGROUND_LOCATION).ok)
    }

    @Test
    fun missingListsOnlyFailingRequiredItems() {
        val s = allOk.copy(notifications = false, colorOsAutostartConfirmed = false)
        assertEquals(listOf(HealthIds.NOTIFICATIONS), missingRequired(healthItems(s)).map { it.id })
    }

    @Test
    fun shouldRearmOnlyOnFalseToTrue() {
        assertTrue(shouldRearm(prev = false, now = true))
        assertFalse(shouldRearm(prev = null, now = true))
        assertFalse(shouldRearm(prev = true, now = true))
        assertFalse(shouldRearm(prev = false, now = false))
        assertFalse(shouldRearm(prev = true, now = false))
        assertFalse(shouldRearm(prev = null, now = false))
    }
}
