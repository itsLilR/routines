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
    data class Level(val pct: Int) : Brightness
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

    @Volatile private var torchState = false
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { torchState = enabled }
    }
    private val torchRegistered: Boolean by lazy {
        try {
            camera.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            true
        } catch (_: Exception) {
            false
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

    override fun setDnd(on: Boolean) {
        needPolicy()
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
        )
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
        // Ring and notification volumes are blocked while Do Not Disturb is on without policy access.
        if (stream == Stream.RING || stream == Stream.NOTIFICATION) needPolicy()
        val max = audio.getStreamMaxVolume(stream.type())
        audio.setStreamVolume(stream.type(), Math.round(pct * max / 100f), 0)
    }

    override fun brightness(): Brightness {
        val cr = ctx.contentResolver
        val mode = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        if (mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) return Brightness.Auto
        val raw = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        return Brightness.Level(Math.round(raw.coerceIn(0, 255) * 100f / 255f))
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

    private fun torchCameraId(): String? = camera.cameraIdList.firstOrNull {
        camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }

    override fun torchOn(): Boolean {
        torchRegistered
        return torchState
    }

    override fun setTorch(on: Boolean) {
        val id = torchCameraId() ?: throw IllegalStateException("This phone has no flashlight")
        torchRegistered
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
