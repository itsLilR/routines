package dev.lilrajoo.routines.water

import android.app.NotificationManager
import android.content.Context
import android.os.Build

enum class NotificationMode { BIG_BUTTON, LIVE_CARD }

/** The live card needs both the user's opt-in and a phone that allows promoted notifications. */
fun notificationMode(liveCardEnabled: Boolean, canPromote: Boolean): NotificationMode =
    if (liveCardEnabled && canPromote) NotificationMode.LIVE_CARD else NotificationMode.BIG_BUTTON

/**
 * Whether this phone lets the app post promoted (Live Update) notifications. The method is missing
 * from the compileSdk 36.0 stubs, so it is called reflectively; any failure means false.
 */
fun canPostPromoted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    return try {
        NotificationManager::class.java
            .getMethod("canPostPromotedNotifications")
            .invoke(context.getSystemService(NotificationManager::class.java)) as? Boolean ?: false
    } catch (e: Exception) {
        false
    }
}
