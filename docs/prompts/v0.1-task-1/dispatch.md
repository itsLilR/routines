You are implementing Task 1 of release v0.1.0 (water reminder notification) for "Routines", a personal Android app (Kotlin, Compose) on an OPPO Find X9 Pro (ColorOS 16, reports Android 17). The user wants the water reminder to pop up and show an always-visible, full-width "Drank 250 ml" button on the lock screen, like Google Maps' "Exit navigation" pill. A Maps-style promoted Live Update is only an opt-in extra.

1. Read your task brief first. It is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## Facts the brief can't know
- Device check: appops shows `POST_PROMOTED_NOTIFICATIONS: ignore`; the system rejected our promotion request. So on this phone `canPostPromoted` will be false and BIG_BUTTON is what the user sees. Make BIG_BUTTON solid; it is the primary path.
- The old channel `water` has banners off, which is why there's no pop-up. The new HIGH channel is the fix. Deleting the old channel cancels its notifications.
- Existing code to read: `water/WaterNotifications.kt` (show, reflective `requestPromotedOngoing`, `litres`), `water/DrankReceiver.kt`, `notifications/AlertNotifier.kt` (`NotificationChannels`, `ensureWater`), `data/Settings.kt` (pattern: `colorOsAutostartKey` / `setColorOsAutostartConfirmed`), `ui/water/WaterSettingsScreen.kt`, `ui/setup/HealthCheck.kt` (`HealthIds`, `PermissionSnapshot`, `healthItems`, `startSafely`, `appDetailsIntent`) and `ui/setup/SetupScreen.kt`.
- MainActivity already honours the launch extra `tab=water`.

## Controller rulings
- **Ruling V1:** when `canPostPromoted` is false, the "Maps-style live card" switch is disabled. Under it, show "Only works if your phone supports it. Turn on Live updates for Routines in your phone's notification settings." plus a text button "Open notification settings" that opens `Settings.ACTION_APP_NOTIFICATION_SETTINGS` with `EXTRA_APP_PACKAGE`, through `startSafely`.
- **RemoteViews layout:** keep it simple and RemoteViews-safe (LinearLayout, TextView, Button only). Use the system notification text appearances (`@android:style/TextAppearance.Material.Notification.Title` / `.Info`) so it reads in light and dark mode. The button is full-width with a 48dp minimum height. Its pill background is `?android:attr/colorAccent` at 24dp radius (or a fixed `#1E88E5` if the attr won't resolve in RemoteViews), with white text.
- **ic_stat_water:** a simple single-path water drop, `android:tint="@android:color/white"`, 24dp viewport.
- No device install this task; list the device checks in your report.
