package dev.lilrajoo.routines.engine.blocks

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.widget.Toast
import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException

/** Sends one web request and returns the HTTP status code; throws on network errors. */
fun interface WebRequester {
    suspend fun send(url: String, method: String, body: String): Int
}

/** The real thing: a plain [HttpURLConnection] with short timeouts, off the main thread. */
object UrlConnectionRequester : WebRequester {
    override suspend fun send(url: String, method: String, body: String): Int = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            if (method == "POST") {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }
}

private class WebRequestAction(override val config: Map<String, String>, private val requester: WebRequester) : Action {
    override val id = "action.web_request"
    private val url = requireNotNull(config["url"]?.trim()?.takeIf { it.startsWith("https://") && it.length > "https://".length }) {
        "Address must start with https://"
    }
    private val method = when (config["method"]) {
        "GET", "POST" -> config["method"]!!
        else -> throw IllegalArgumentException("Invalid method: ${config["method"] ?: "(missing)"}")
    }
    private val body = config["body"].orEmpty()

    override suspend fun run(ctx: BlockContext): ActionResult = try {
        val code = requester.send(url, method, body)
        if (code in 200..299) ActionResult(true, "Web request $method returned $code")
        else ActionResult(false, "Web request failed: server answered $code")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ActionResult(false, "Web request failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

private class PlaySoundAction(override val config: Map<String, String>) : Action {
    override val id = "action.play_sound"
    private val type = when (config["sound"]) {
        "notification" -> RingtoneManager.TYPE_NOTIFICATION
        "alarm" -> RingtoneManager.TYPE_ALARM
        "ringtone" -> RingtoneManager.TYPE_RINGTONE
        else -> throw IllegalArgumentException("Invalid sound: ${config["sound"] ?: "(missing)"}")
    }

    override suspend fun run(ctx: BlockContext): ActionResult {
        val context = ctx.android ?: return ActionResult(false, "Playing a sound failed: no Android context")
        return try {
            val uri = RingtoneManager.getDefaultUri(type)
            val tone = RingtoneManager.getRingtone(context, uri)
                ?: return ActionResult(false, "Playing a sound failed: no default sound set")
            val usage = if (type == RingtoneManager.TYPE_ALARM) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
            tone.audioAttributes = AudioAttributes.Builder().setUsage(usage).build()
            tone.play()
            ActionResult(true, "Played the ${config["sound"]} sound")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionResult(false, "Playing a sound failed: ${e.message}")
        }
    }
}

private class ToastAction(override val config: Map<String, String>) : Action {
    override val id = "action.toast"
    private val text = requireNotNull(config["text"]?.takeIf { it.isNotBlank() }) { "Nothing to show" }

    override suspend fun run(ctx: BlockContext): ActionResult {
        val context = ctx.android ?: return ActionResult(false, "Showing a message failed: no Android context")
        return try {
            withContext(Dispatchers.Main) { Toast.makeText(context.applicationContext as Context, text, Toast.LENGTH_LONG).show() }
            ActionResult(true, "Showed a message")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionResult(false, "Showing a message failed: ${e.message}")
        }
    }
}

fun registerExtraActions(registry: BlockRegistry, requester: WebRequester = UrlConnectionRequester) {
    fun reg(id: String, label: String, group: String, description: String, icon: String, params: List<ParamSpec>, factory: (Map<String, String>) -> Any) =
        registry.register(BlockSpec(id, Kind.ACTION, label, params, group, description, icon), factory)

    reg("action.web_request", "Send a web request", "Apps & info", "Call a web address, e.g. a smart-home or webhook link (https only)", "public",
        listOf(
            ParamSpec("url", "Address (https://…)", ParamType.TEXT),
            ParamSpec("method", "Method", ParamType.CHOICE, listOf("GET", "POST")),
            ParamSpec("body", "Body text", ParamType.TEXT, optional = true, onlyWhen = "method" to "POST"),
        )) { WebRequestAction(it, requester) }
    reg("action.play_sound", "Play a sound", "Sound", "Play your default notification, alarm or ringtone sound once", "music_note",
        listOf(ParamSpec("sound", "Sound", ParamType.CHOICE, listOf("notification", "alarm", "ringtone")))) { PlaySoundAction(it) }
    reg("action.toast", "Show a message", "Apps & info", "Pop up a short message on screen", "chat",
        listOf(ParamSpec("text", "Message", ParamType.TEXT))) { ToastAction(it) }
}
