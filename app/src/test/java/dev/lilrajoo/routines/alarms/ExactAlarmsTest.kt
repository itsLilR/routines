package dev.lilrajoo.routines.alarms

import org.junit.Assert.assertEquals
import org.junit.Test

class ExactAlarmsTest {
    @Test fun `exact allowed uses alarm clock`() = assertEquals(AlarmKind.ALARM_CLOCK, alarmKind(true))

    @Test fun `exact not allowed is inexact`() = assertEquals(AlarmKind.INEXACT, alarmKind(false))
}
