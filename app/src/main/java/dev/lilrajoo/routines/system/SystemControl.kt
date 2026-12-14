package dev.lilrajoo.routines.system

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent

enum class Ringer { RING, VIBRATE, SILENT }

enum class Stream { MEDIA, RING, ALARM, NOTIFICATION }

sealed interface Brightness {
    data object Auto : Brightness
    /** A percentage the user asked for (scale 0..255). */
    data class Level(val pct: Int) : Brightness
    /** The device's exact stored value, used to restore without rounding. */
    data class Raw(val value: Int) : Brightness
}

/** Tracks which cameras have the torch on, from [android.hardware.camera2.CameraManager.TorchCallback] events. */
class TorchTracker {
    private val state = HashMap<String, Boolean>()

    @Synchronized fun onChanged(id: String, enabled: Boolean) { state[id] = enabled }

    /** The torch becomes unavailable when another app uses the camera; treat it as off for that id. */
    @Synchronized fun onUnavailable(id: String) { state[id] = false }

    @Synchronized fun isOn(id: String?): Boolean = if (id == null) state.values.any { it } else state[id] == true
}

enum class MediaKey { PLAY_PAUSE, NEXT, PREVIOUS }

/**
 * Phone settings the blocks and modes change. Setters throw [SecurityException] with a
 * user-readable message when the needed permission has not been granted.
 */
interface SystemControl {
    fun ringer(): Ringer
    fun setRinger(value: Ringer)
    fun dndOn(): Boolean
    fun setDnd(on: Boolean)
    /** Raw NotificationManager interruption filter (1 all, 2 priority, 3 none, 4 alarms). */
    fun dndFilter(): Int
    fun setDndFilter(filter: Int)
    fun volumePct(stream: Stream): Int
    fun setVolumePct(stream: Stream, pct: Int)
    fun brightness(): Brightness
    fun setBrightness(value: Brightness)
    fun autoRotate(): Boolean
    fun setAutoRotate(on: Boolean)
    fun screenTimeoutMs(): Int
    fun setScreenTimeoutMs(ms: Int)
    fun torchOn(): Boolean
    fun setTorch(on: Boolean)
    fun mediaKey(key: MediaKey)
    fun hasPolicyAccess(): Boolean
    fun canWriteSettings(): Boolean
}

class AndroidSystemControl(context: Context) : SystemControl {
    private val ctx = context.applicationContext
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val notifications = ctx.getSystemService(NotificationManager::class.java)
    private val camera = ctx.getSystemService(CameraManager::class.java)

    private val torch = TorchTracker()
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) = torch.onChanged(cameraId, enabled)
        override fun onTorchModeUnavailable(cameraId: String) = torch.onUnavailable(cameraId)
    }

    init {
        // Registered up front so state is known before the first capture/toggle.
        try {
            camera.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            // No camera service: torch actions will report failure when used.
        }
    }

    private fun needPolicy() {
        if (!hasPolicyAccess()) {
            throw SecurityException("Do Not Disturb access isn't granted. Allow it for Routines in Settings > Notifications > Do Not Disturb.")
        }
    }

    private fun needWrite() {
        if (!canWriteSettings()) {
            throw SecurityException("Modify system settings isn't allowed. Allow it for Routines in Settings > Special app access.")
        }
    }

    override fun hasPolicyAccess() = notifications.isNotificationPolicyAccessGranted
    override fun canWriteSettings() = Settings.System.canWrite(ctx)

    override fun ringer() = when (audio.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> Ringer.SILENT
        AudioManager.RINGER_MODE_VIBRATE -> Ringer.VIBRATE
        else -> Ringer.RING
    }

    override fun setRinger(value: Ringer) {
        // Silent mode (and leaving it) goes through the notification policy, so it needs DND access.
        if (value == Ringer.SILENT || audio.ringerMode == AudioManager.RINGER_MODE_SILENT) needPolicy()
        audio.ringerMode = when (value) {
            Ringer.RING -> AudioManager.RINGER_MODE_NORMAL
            Ringer.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            Ringer.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
    }

    override fun dndOn() = notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    override fun setDnd(on: Boolean) =
        setDndFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)

    override fun dndFilter() = notifications.currentInterruptionFilter

    override fun setDndFilter(filter: Int) {
        needPolicy()
        notifications.setInterruptionFilter(filter)
    }

    private fun Stream.type() = when (this) {
        Stream.MEDIA -> AudioManager.STREAM_MUSIC
        Stream.RING -> AudioManager.STREAM_RING
        Stream.ALARM -> AudioManager.STREAM_ALARM
        Stream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
    }

    override fun volumePct(stream: Stream): Int {
        val max = audio.getStreamMaxVolume(stream.type()).coerceAtLeast(1)
        return Math.round(audio.getStreamVolume(stream.type()) * 100f / max)
    }

    override fun setVolumePct(stream: Stream, pct: Int) {
        val max = audio.getStreamMaxVolume(stream.type())
        val target = Math.round(pct * max / 100f)
        // Android only demands policy access for ring/notification when DND is active or the
        // change crosses zero (which flips silent mode).
        if ((stream == Stream.RING || stream == Stream.NOTIFICATION) && !hasPolicyAccess()) {
            val current = audio.getStreamVolume(stream.type())
            if (dndOn() || (target == 0) != (current == 0)) needPolicy()
        }
        audio.setStreamVolume(stream.type(), target, 0)
    }

    override fun brightness(): Brightness {
        val cr = ctx.contentResolver
        val mode = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        if (mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) return Brightness.Auto
        val raw = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        return Brightness.Raw(raw)
    }

    override fun setBrightness(value: Brightness) {
        needWrite()
        val cr = ctx.contentResolver
        when (value) {
            Brightness.Auto ->
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            is Brightness.Level -> {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.round(value.pct * 255 / 100f))
            }
            is Brightness.Raw -> {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, value.value.coerceAtLeast(0))
            }
        }
    }

    override fun autoRotate() = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    override fun setAutoRotate(on: Boolean) {
        needWrite()
        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
    }

    override fun screenTimeoutMs() = Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 30_000)

    override fun setScreenTimeoutMs(ms: Int) {
        needWrite()
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
    }

    /** Back camera with a flash if there is one, otherwise any camera with a flash. */
    private fun torchCameraId(): String? {
        val withFlash = camera.cameraIdList.filter {
            camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        return withFlash.firstOrNull {
            camera.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }

    override fun torchOn(): Boolean = torch.isOn(torchCameraId())

    override fun setTorch(on: Boolean) {
        val id = torchCameraId() ?: throw IllegalStateException("This phone has no flashlight")
        camera.setTorchMode(id, on)
    }

    override fun mediaKey(key: MediaKey) {
        val code = when (key) {
            MediaKey.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaKey.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaKey.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
    }
}
