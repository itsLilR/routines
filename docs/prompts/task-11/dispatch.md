You are implementing Task 11: First-run setup and health check — for "Routines", a personal Android app (Kotlin, Compose) running on an OPPO Find X9 Pro (ColorOS 16, Android 16). ColorOS aggressively kills background apps; without the right permissions and exemptions, geofences and water reminders silently stop. This task walks the user through every grant once and keeps showing what's missing afterwards.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–10, merged) — read the files for exact names
- `MainActivity`: bottom nav Routines | Water | Log (plain state switch), with a snackbar host in its Scaffold.
- Re-arm entry points: `GeofenceManager.registerAll()`, `WaterReminders.scheduleNext(context)`, `WidgetMidnightRefresh.scheduleNextMidnight(context)`, `TimeTriggerScheduler.rearmAllSafely(...)`. Find their exact signatures in the code.
- `data/Settings.kt` (DataStore). Add a boolean `colorOsAutostartConfirmed` (default false) and `setupComplete` (default false) there.
- The manifest already declares fine and background location, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, POST_PROMOTED_NOTIFICATIONS and RECEIVE_BOOT_COMPLETED. Add `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. This is a sideloaded personal app, so the Play policy doesn't apply.

## Controller rulings for this task
- **Pure core, Android shell (R24):** `data class PermissionSnapshot(notifications, fineLocation, backgroundLocation, exactAlarms, batteryUnrestricted, colorOsAutostartConfirmed: Boolean)` plus a pure `fun healthItems(s: PermissionSnapshot): List<HealthStatus>`. Each item has id, label, ok, and `required: Boolean`. Order: notifications, fine location, background location, exact alarms, battery, ColorOS auto-start. The Android side builds the snapshot and maps each id to its fix `Intent`. JVM tests cover order, `ok` flags, "all required ok", and "background location can't be ok without fine location" (background shows not-ok and depends on fine).
- **Required items:** notifications, fine location, background location, exact alarms, battery. ColorOS auto-start is "recommended" (required=false) because it can't be detected; the user ticks it.
- **Fix intents:**
  - Notifications and fine location: runtime permission request (`rememberLauncherForActivityResult`).
  - Background location: on Android 11+ it must be granted on the app's location settings page after fine location. Request `ACCESS_BACKGROUND_LOCATION` via the launcher, which opens that page. Disable the button until fine location is granted, and explain "choose *Allow all the time*".
  - Exact alarms: `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` with `package:` URI.
  - Battery: `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with `package:` URI.
  - ColorOS auto-start: open `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the app, with text "Turn on *Allow auto launch* and *Allow background activity*, then come back and tick this". The tick is saved to Settings.
  - Every `startActivity` is wrapped in try/catch for `ActivityNotFoundException`, falling back to app details.
- **Refresh:** re-read the snapshot on every `ON_RESUME` (lifecycle observer), so returning from Settings updates the screen.
- **After grants:** when the snapshot changes from not-all-ok to all-required-ok (and once on setup completion), call the four re-arm entry points in a guarded coroutine, so geofences and alarms register now that they're allowed.
- **Flow:** show `SetupScreen` until `setupComplete` is true. It has a "Done" button, enabled when all required items are ok, and a "Skip for now" text button that still sets setupComplete. After that, the Routines tab shows a health card listing missing items while any required one is missing. Tapping the card opens the setup screen again.
- Step 2 (the one-hour locked-phone test on the Find X9 Pro) is pending (R2). Put it in the report's device checklist.
