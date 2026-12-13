package dev.lilrajoo.routines.water

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationModeTest {
    @Test fun `big button by default`() =
        assertEquals(NotificationMode.BIG_BUTTON, notificationMode(false, true))

    @Test fun `live card only when enabled and allowed`() =
        assertEquals(NotificationMode.LIVE_CARD, notificationMode(true, true))

    @Test fun `enabled but refused falls back to big button`() =
        assertEquals(NotificationMode.BIG_BUTTON, notificationMode(true, false))

    @Test fun `neither gives big button`() =
        assertEquals(NotificationMode.BIG_BUTTON, notificationMode(false, false))
}
