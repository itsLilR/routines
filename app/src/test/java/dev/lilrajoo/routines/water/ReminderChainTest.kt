package dev.lilrajoo.routines.water

import java.util.concurrent.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReminderChainTest {
    @Test
    fun `schedule still runs when recording the event throws`() = runTest {
        val calls = mutableListOf<String>()
        val errors = mutableListOf<String>()
        recordThenSchedule(
            record = { throw java.io.IOException("disk full") },
            schedule = { calls += "schedule" },
            onError = { what, _ -> errors += what },
        )
        assertEquals(listOf("schedule"), calls)
        assertEquals(1, errors.size)
    }

    @Test
    fun `both steps run in order when nothing fails`() = runTest {
        val calls = mutableListOf<String>()
        recordThenSchedule({ calls += "record" }, { calls += "schedule" })
        assertEquals(listOf("record", "schedule"), calls)
    }

    @Test
    fun `a failing schedule is reported, not thrown`() = runTest {
        val errors = mutableListOf<String>()
        recordThenSchedule({}, { error("boom") }, onError = { what, _ -> errors += what })
        assertEquals(1, errors.size)
    }

    @Test
    fun `cancellation is rethrown and skips nothing silently`() = runTest {
        try {
            recordThenSchedule({ throw CancellationException("cancelled") }, {})
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertTrue(true)
        }
    }

    @Test
    fun `exclusive blocks run one at a time so a later read sees an earlier write`() = runTest {
        val gate = ScheduleGate()
        var stored = 0
        val seen = mutableListOf<Int>()
        List(3) { n ->
            async {
                gate.exclusive {
                    val read = stored
                    delay(10)
                    stored = read + 1
                    seen += read
                    n
                }
            }
        }.awaitAll()
        assertEquals(listOf(0, 1, 2), seen)
        assertEquals(3, stored)
    }
}
