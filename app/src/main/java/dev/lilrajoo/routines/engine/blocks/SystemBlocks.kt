package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.system.Brightness
import dev.lilrajoo.routines.system.MediaKey
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.system.Stream
import dev.lilrajoo.routines.system.SystemControl
import kotlin.coroutines.cancellation.CancellationException

/** An action that can remember the phone's current value and put it back later (used by modes). */
interface RestorableAction : Action {
    suspend fun capture(ctx: BlockContext): String
    suspend fun restore(saved: String, ctx: BlockContext): ActionResult
}

private inline fun guarded(what: String, block: () -> ActionResult): ActionResult = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: SecurityException) {
    ActionResult(false, e.message ?: "$what isn't allowed")
} catch (e: Exception) {
    ActionResult(false, "$what failed: ${e.message}")
}

private fun <T> choice(config: Map<String, String>, key: String, parse: (String) -> T?): T =
    requireNotNull(parse(config[key].orEmpty())) { "Invalid $key: ${config[key] ?: "(missing)"}" }

private fun onOff(s: String): Boolean? = when (s) { "on" -> true; "off" -> false; else -> null }
private fun label(on: Boolean) = if (on) "on" else "off"

/** Shared plumbing: subclasses give apply/read/write; failures become ok=false results. */
private abstract class SystemAction(
    override val id: String,
    override val config: Map<String, String>,
    private val what: String,
) : RestorableAction {
    abstract fun apply(): String
    abstract fun read(): String
    abstract fun write(saved: String)

    override suspend fun run(ctx: BlockContext) = guarded(what) { ActionResult(true, apply()) }
    override suspend fun capture(ctx: BlockContext) = read()
    override suspend fun restore(saved: String, ctx: BlockContext) =
        guarded(what) { write(saved); ActionResult(true, "$what restored") }
}

private class RingerAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.ringer", config, "Ringer") {
    private val mode = choice(config, "mode") { runCatching { Ringer.valueOf(it.uppercase()) }.getOrNull() }
    override fun apply() = run { sys.setRinger(mode); "Ringer set to ${mode.name.lowercase()}" }
    override fun read() = sys.ringer().name
    override fun write(saved: String) = sys.setRinger(Ringer.valueOf(saved))
}

private class DndAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.dnd", config, "Do Not Disturb") {
    private val on = choice(config, "state", ::onOff)
    private fun guard() {
        if (!sys.hasPolicyAccess()) {
            throw SecurityException("Do Not Disturb access isn't granted. Allow it for Routines in Settings.")
        }
    }
    override fun apply() = run { guard(); sys.setDnd(on); "Do Not Disturb turned ${label(on)}" }
    override fun read() = sys.dndFilter().toString()
    override fun write(saved: String) { guard(); sys.setDndFilter(saved.toInt()) }
}

private class VolumeAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.volume", config, "Volume") {
    private val stream = choice(config, "stream") { runCatching { Stream.valueOf(it.uppercase()) }.getOrNull() }
    private val pct = choice(config, "percent") { it.toIntOrNull()?.takeIf { p -> p in 0..100 } }
    override fun apply() = run { sys.setVolumePct(stream, pct); "${stream.name.lowercase()} volume set to $pct%" }
    override fun read() = sys.volumePct(stream).toString()
    override fun write(saved: String) = sys.setVolumePct(stream, saved.toInt())
}

private class MediaAction(override val config: Map<String, String>, private val sys: SystemControl) : Action {
    override val id = "action.media"
    private val key = choice(config, "key") {
        when (it) { "play_pause" -> MediaKey.PLAY_PAUSE; "next" -> MediaKey.NEXT; "previous" -> MediaKey.PREVIOUS; else -> null }
    }
    override suspend fun run(ctx: BlockContext) = guarded("Media key") {
        sys.mediaKey(key)
        ActionResult(true, "Media: ${config["key"]}")
    }
}

private class BrightnessAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.brightness", config, "Brightness") {
    private val level: Brightness = when (config["mode"]) {
        "auto" -> Brightness.Auto
        "level" -> Brightness.Level(choice(config, "percent") { it.toIntOrNull()?.takeIf { p -> p in 0..100 } })
        else -> throw IllegalArgumentException("Invalid mode: ${config["mode"] ?: "(missing)"}")
    }
    override fun apply() = run {
        sys.setBrightness(level)
        "Brightness set to " + if (level is Brightness.Level) "${level.pct}%" else "auto"
    }
    override fun read() = when (val b = sys.brightness()) {
        Brightness.Auto -> "auto"
        is Brightness.Raw -> "raw:${b.value}"
        is Brightness.Level -> "raw:${Math.round(b.pct * 255 / 100f)}"
    }
    override fun write(saved: String) = sys.setBrightness(
        if (saved == "auto") Brightness.Auto else Brightness.Raw(saved.removePrefix("raw:").toInt()),
    )
}

private class RotateAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.rotate", config, "Auto-rotate") {
    private val on = choice(config, "state", ::onOff)
    override fun apply() = run { sys.setAutoRotate(on); "Auto-rotate turned ${label(on)}" }
    override fun read() = sys.autoRotate().toString()
    override fun write(saved: String) = sys.setAutoRotate(saved.toBoolean())
}

private val TIMEOUT_SECONDS = listOf("15", "30", "60", "120", "300", "600", "1800")

private class TimeoutAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.timeout", config, "Screen timeout") {
    private val seconds = choice(config, "seconds") { it.takeIf { s -> s in TIMEOUT_SECONDS }?.toInt() }
    override fun apply() = run { sys.setScreenTimeoutMs(seconds * 1000); "Screen timeout set to ${seconds}s" }
    override fun read() = sys.screenTimeoutMs().toString()
    override fun write(saved: String) = sys.setScreenTimeoutMs(saved.toInt())
}

private class TorchAction(config: Map<String, String>, private val sys: SystemControl) :
    SystemAction("action.torch", config, "Flashlight") {
    private val state = choice(config, "state") { it.takeIf { s -> s in listOf("on", "off", "toggle") } }
    override fun apply() = run {
        val target = if (state == "toggle") !sys.torchOn() else state == "on"
        sys.setTorch(target)
        "Flashlight turned ${label(target)}"
    }
    override fun read() = sys.torchOn().toString()
    override fun write(saved: String) = sys.setTorch(saved.toBoolean())
}

fun registerSystemBlocks(registry: BlockRegistry, control: SystemControl) {
    val onOffChoices = listOf("on", "off")
    fun reg(
        id: String,
        label: String,
        group: String,
        description: String,
        icon: String,
        params: List<ParamSpec>,
        restorable: Boolean = true,
        factory: (Map<String, String>) -> Any,
    ) = registry.register(
        BlockSpec(id, Kind.ACTION, label, params, group, description, icon, restorable),
        factory,
    )

    reg("action.ringer", "Set ringer mode", "Sound", "Ring, vibrate or silent", "volume_up",
        listOf(ParamSpec("mode", "Mode", ParamType.CHOICE, listOf("ring", "vibrate", "silent")))) { RingerAction(it, control) }
    reg("action.dnd", "Do Not Disturb", "Sound", "Turn Do Not Disturb on or off", "do_not_disturb_on",
        listOf(ParamSpec("state", "Do Not Disturb", ParamType.CHOICE, onOffChoices))) { DndAction(it, control) }
    reg("action.volume", "Set volume", "Sound", "Set a volume level", "volume_down",
        listOf(
            ParamSpec("stream", "Stream", ParamType.CHOICE, listOf("media", "ring", "alarm", "notification")),
            ParamSpec("percent", "Volume %", ParamType.NUMBER, min = 0, max = 100),
        )) { VolumeAction(it, control) }
    reg("action.media", "Media control", "Sound", "Play, pause, skip or go back", "play_pause",
        listOf(ParamSpec("key", "Button", ParamType.CHOICE, listOf("play_pause", "next", "previous"))),
        restorable = false) { MediaAction(it, control) }
    reg("action.brightness", "Set brightness", "Screen", "Auto or a brightness level", "brightness_6",
        listOf(
            ParamSpec("mode", "Brightness", ParamType.CHOICE, listOf("auto", "level")),
            ParamSpec("percent", "Level %", ParamType.NUMBER, min = 0, max = 100, onlyWhen = "mode" to "level"),
        )) { BrightnessAction(it, control) }
    reg("action.rotate", "Auto-rotate", "Screen", "Turn auto-rotate on or off", "screen_rotation",
        listOf(ParamSpec("state", "Auto-rotate", ParamType.CHOICE, onOffChoices))) { RotateAction(it, control) }
    reg("action.timeout", "Screen timeout", "Screen", "How long before the screen turns off", "timer",
        listOf(ParamSpec("seconds", "Seconds", ParamType.CHOICE, TIMEOUT_SECONDS))) { TimeoutAction(it, control) }
    reg("action.torch", "Flashlight", "Screen", "Turn the flashlight on, off or toggle it", "flashlight_on",
        listOf(ParamSpec("state", "Flashlight", ParamType.CHOICE, listOf("on", "off", "toggle")))) { TorchAction(it, control) }
}
