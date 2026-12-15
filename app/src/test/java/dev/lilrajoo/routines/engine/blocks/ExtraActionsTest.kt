package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime

class ExtraActionsTest {
    private class Recorder(val code: Int = 200, val fail: Boolean = false) : WebRequester {
        val calls = mutableListOf<Triple<String, String, String>>()
        override suspend fun send(url: String, method: String, body: String): Int {
            calls += Triple(url, method, body)
            if (fail) throw IOException("no route")
            return code
        }
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private fun create(r: Recorder, id: String, vararg config: Pair<String, String>): Action =
        BlockRegistry().also { registerExtraActions(it, r) }.create(id, mapOf(*config)) as Action

    @Test fun getSendsTheAddressAndReportsSuccess() = runTest {
        val r = Recorder()
        val result = create(r, "action.web_request", "url" to "https://example.com/hook", "method" to "GET").run(ctx)
        assertTrue(result.message, result.ok)
        assertEquals(listOf(Triple("https://example.com/hook", "GET", "")), r.calls)
    }

    @Test fun postSendsTheBody() = runTest {
        val r = Recorder()
        create(r, "action.web_request", "url" to "https://x.io/a", "method" to "POST", "body" to "lights off").run(ctx)
        assertEquals("lights off", r.calls.single().third)
    }

    @Test fun serverErrorIsAFailureWithTheCode() = runTest {
        val result = create(Recorder(code = 503), "action.web_request", "url" to "https://x.io", "method" to "GET").run(ctx)
        assertFalse(result.ok)
        assertTrue(result.message, result.message.contains("503"))
    }

    @Test fun networkErrorIsAFailureNotACrash() = runTest {
        val result = create(Recorder(fail = true), "action.web_request", "url" to "https://x.io", "method" to "GET").run(ctx)
        assertFalse(result.ok)
        assertTrue(result.message, result.message.contains("no route"))
    }

    @Test fun onlyHttpsAddressesAreAccepted() {
        for (bad in listOf("http://x.io", "ftp://x.io", "x.io", "https://", "")) {
            assertThrows(bad, IllegalArgumentException::class.java) {
                create(Recorder(), "action.web_request", "url" to bad, "method" to "GET")
            }
        }
    }

    @Test fun methodMustBeGetOrPost() {
        assertThrows(IllegalArgumentException::class.java) {
            create(Recorder(), "action.web_request", "url" to "https://x.io", "method" to "DELETE")
        }
    }

    @Test fun soundAndMessageNeedTheirParams() {
        assertThrows(IllegalArgumentException::class.java) { create(Recorder(), "action.play_sound", "sound" to "kazoo") }
        assertThrows(IllegalArgumentException::class.java) { create(Recorder(), "action.toast", "text" to " ") }
    }
}
