You are implementing Task 2 of release v0.1.0 for "Routines", a personal Android app (Kotlin) on an OPPO Find X9 Pro. On this phone, exact alarms set with `setExactAndAllowWhileIdle` are recorded with `exactAllowReason=permission` but still get a window of 75% of the delay (flags 0x8), so water reminders fire up to ~45 min late. Alarm-clock alarms are never deferred, so this task switches the water reminder and time triggers to them.

1. Read your task brief first. It is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## Facts the brief can't know
- Call sites: `water/WaterReminders.kt` `scheduleNext` (the exact/inexact if-block) and `engine/TimeTriggerScheduler.kt` `arm`. Keep their PendingIntents and log lines unchanged.
- `widget/WidgetMidnightRefresh.kt` stays inexact. Don't touch it.
- MainActivity honours the extra `tab=water`.
- In the report, list the device checks: `dumpsys alarm` shows the reminder with `window=0` and the alarm-clock type; the status-bar alarm icon appears; the reminder fires on the minute.
