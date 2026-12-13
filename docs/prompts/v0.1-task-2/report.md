# Task 2 report: On-time reminders with alarm-clock alarms

Status: DONE (device checks pending; phone not available).

## Implemented
- New `app/src/main/java/dev/lilrajoo/routines/alarms/ExactAlarms.kt`:
  - `enum class AlarmKind { ALARM_CLOCK, INEXACT }`
  - `fun alarmKind(canExact: Boolean): AlarmKind` (pure)
  - `ExactAlarms.schedule(context, triggerAtMillis, operation)`: when `canScheduleExactAlarms()`, calls `setAlarmClock(AlarmClockInfo(trigger, showIntent), operation)`; on `SecurityException` logs and falls back to `setAndAllowWhileIdle(RTC_WAKEUP, ...)`. Otherwise uses `setAndAllowWhileIdle`.
  - `showIntent`: activity PendingIntent, request code 3, MainActivity with extra `tab=water`, IMMUTABLE | UPDATE_CURRENT.
- `water/WaterReminders.kt` `scheduleNext`: exact/inexact if-block replaced by `ExactAlarms.schedule`. PendingIntent (`alarmIntent`) and `Log.i` line unchanged.
- `engine/TimeTriggerScheduler.kt`: `arm` now calls `ExactAlarms.schedule`. The unused `AlarmManager` parameter was removed from `arm`, `rearm` and `rearmAll` (`cancel` still uses AlarmManager). PendingIntent and log line unchanged.
- `app/src/test/java/dev/lilrajoo/routines/alarms/ExactAlarmsTest.kt`: two tests for `alarmKind`.
- Not touched: `widget/WidgetMidnightRefresh.kt` (stays inexact).

## TDD evidence
- RED: commit `2a07d1e` (failing test only). `./gradlew.bat testDebugUnitTest --tests "*ExactAlarmsTest*"` failed at `compileDebugUnitTestKotlin`: `Unresolved reference 'AlarmKind'` / `'alarmKind'`. Expected, since the type did not exist yet.
- GREEN: after implementation, focused run passed: `TEST-dev.lilrajoo.routines.alarms.ExactAlarmsTest.xml` tests=2 failures=0 errors=0.

## Full suite
- `./gradlew.bat testDebugUnitTest assembleDebug --rerun-tasks`: BUILD SUCCESSFUL. 19 suites, 109 tests, 0 skipped, 0 failures, 0 errors. No compiler warnings (`w:` lines) in output.
- ASCII scan of the four touched Kotlin files: clean.

## Commits (pushed to v0.1-notification)
- `2a07d1e` Add failing tests for alarm-clock scheduling choice
- `93a0c63` Use alarm-clock alarms for water and time triggers

Note: commit trailers use `Co-Authored-By: Claude Opus 5.5`, as required by the implementer rules and the brief, not the Haiku trailer from the session attribution reminder.

## Self-review
- Names and signatures match the brief's Interfaces block.
- `ExactAlarms.schedule` keeps the call sites' PendingIntents, so `cancel` still matches.
- Not covered by unit tests: the `setAlarmClock` path, the SecurityException fallback, and `showIntent`. These need Android framework and are checked on device only.

## Pending device checks
1. `adb shell dumpsys alarm` shows the water reminder (`dev.lilrajoo.routines` ReminderReceiver) with `window=0` and the alarm-clock type (`AlarmClockInfo` / `type=0`).
2. The status-bar alarm icon appears once a reminder is scheduled.
3. The water reminder fires on the minute at the scheduled time.
4. Time-trigger rule: `dumpsys alarm` shows the rule's PendingIntent (request code 10000 + rule id) with `window=0`.
5. Revoke exact alarms in settings, reschedule, and confirm no crash and inexact fallback (`Exact alarm permission revoked` in logcat).
