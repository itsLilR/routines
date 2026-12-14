package dev.lilrajoo.routines.engine.blocks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.VibrationEffect
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

private fun guardedAndroid(what: String, ctx: BlockContext, block: (Context) -> ActionResult): ActionResult {
    val context = ctx.android ?: return ActionResult(false, "$what failed: no Android context")
    return try {
        block(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ActionResult(false, "$what failed: ${e.message}")
    }
}

private class OpenAppAction(override val config: Map<String, String>) : Action {
    override val id = "action.open_app"
    private val pkg = requireNotNull(config["app"]?.takeIf { it.isNotBlank() }) { "No app chosen" }

    override suspend fun run(ctx: BlockContext) = guardedAndroid("Opening app", ctx) { context ->
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return@guardedAndroid ActionResult(false, "App isn't installed: $pkg")
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ActionResult(true, "Asked to open $pkg")
    }
}

private class OpenLinkAction(override val config: Map<String, String>) : Action {
    override val id = "action.open_link"
    private val url = requireNotNull(config["url"]?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }) {
        "Link must start with http:// or https://"
    }

    override suspend fun run(ctx: BlockContext) = guardedAndroid("Opening link", ctx) { context ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ActionResult(true, "Asked to open $url")
    }
}

private class SpeakAction(override val config: Map<String, String>) : Action {
    override val id = "action.speak"
    private val text = requireNotNull(config["text"]?.takeIf { it.isNotBlank() }) { "Nothing to say" }

    override suspend fun run(ctx: BlockContext): ActionResult {
        val context = ctx.android ?: return ActionResult(false, "Speaking failed: no Android context")
        var tts: TextToSpeech? = null
        return try {
            withTimeout(SPEAK_TIMEOUT_MS) {
                suspendCancellableCoroutine<ActionResult> { cont ->
                    fun finish(r: ActionResult) { if (cont.isActive) cont.resume(r) {} }
                    tts = TextToSpeech(context.applicationContext) { status ->
                        val engine = tts
                        if (status != TextToSpeech.SUCCESS || engine == null) {
                            finish(ActionResult(false, "Speaking failed: text-to-speech isn't available"))
                            return@TextToSpeech
                        }
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) { finish(ActionResult(true, "Spoke the message")) }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                finish(ActionResult(false, "Speaking failed: text-to-speech error"))
                            }
                        })
                        if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "routines-speak") != TextToSpeech.SUCCESS) {
                            finish(ActionResult(false, "Speaking failed: couldn't start speech"))
                        }
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            ActionResult(false, "Speaking failed: timed out")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionResult(false, "Speaking failed: ${e.message}")
        } finally {
            tts?.shutdown()
        }
    }
}

private const val SPEAK_TIMEOUT_MS = 30_000L

private class ClipboardAction(override val config: Map<String, String>) : Action {
    override val id = "action.clipboard"
    private val text = config["text"].orEmpty()

    override suspend fun run(ctx: BlockContext) = guardedAndroid("Copying", ctx) { context ->
        val cm = context.getSystemService(ClipboardManager::class.java)
            ?: return@guardedAndroid ActionResult(false, "Copying failed: no clipboard")
        cm.setPrimaryClip(ClipData.newPlainText("Routines", text))
        ActionResult(true, "Copied to clipboard")
    }
}

private class VibrateAction(override val config: Map<String, String>) : Action {
    override val id = "action.vibrate"
    private val millis = when (config["pattern"]) {
        "short" -> 200L
        "long" -> 1000L
        else -> throw IllegalArgumentException("Invalid pattern: ${config["pattern"] ?: "(missing)"}")
    }

    override suspend fun run(ctx: BlockContext) = guardedAndroid("Vibrating", ctx) { context ->
        val vm = context.getSystemService(VibratorManager::class.java)
            ?: return@guardedAndroid ActionResult(false, "Vibrating failed: no vibrator")
        vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
        ActionResult(true, "Vibrated (${config["pattern"]})")
    }
}

fun registerAppBlocks(registry: BlockRegistry) {
    fun reg(id: String, label: String, description: String, icon: String, params: List<ParamSpec>, factory: (Map<String, String>) -> Any) =
        registry.register(BlockSpec(id, Kind.ACTION, label, params, "Apps & info", description, icon), factory)

    reg("action.open_app", "Open an app", "Launch an installed app", "apps",
        listOf(ParamSpec("app", "App", ParamType.APP))) { OpenAppAction(it) }
    reg("action.open_link", "Open a link", "Open a web address", "link",
        listOf(ParamSpec("url", "Link (http:// or https://)", ParamType.TEXT))) { OpenLinkAction(it) }
    reg("action.speak", "Speak text", "Read a message out loud", "record_voice_over",
        listOf(ParamSpec("text", "Text", ParamType.TEXT))) { SpeakAction(it) }
    reg("action.clipboard", "Copy to clipboard", "Put text on the clipboard", "content_copy",
        listOf(ParamSpec("text", "Text", ParamType.TEXT))) { ClipboardAction(it) }
    reg("action.vibrate", "Vibrate", "Buzz the phone briefly", "vibration",
        listOf(ParamSpec("pattern", "Length", ParamType.CHOICE, listOf("short", "long")))) { VibrateAction(it) }
}
