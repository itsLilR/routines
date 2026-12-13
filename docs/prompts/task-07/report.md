# Task 7 report

## Implemented
- `WaterRepository` (+ `WaterState` interface implemented by `Settings`), `DrinkDao.deleteById`.
- `WaterReminders` (scheduleNext / cancel / fireNow; exact alarm with `setAndAllowWhileIdle` fallback, one PendingIntent code 0), `ReminderReceiver` (R15 try/catch, goAsync/finish), `DrankReceiver` (cancels 1001 first, then logs 250), `WaterNotifications` (channel `water`, id 1001, ongoing, "Drink water", "x.x L of y.y L today", Drank action).
- `NotificationChannels.WATER` + `ensureWater`; `AppContainer.waterRepository` (onChanged -> scheduleNext); `BootReceiver` reschedules water; manifest: SCHEDULE_EXACT_ALARM + two receivers.
- Debug-only `FireReminderReceiver` in `app/src/debug` (action `dev.lilrajoo.routines.debug.FIRE_REMINDER`). Merged release manifest has 0 occurrences, debug has 1.

## TDD
- RED: `.\gradlew.bat testDebugUnitTest --tests "*WaterRepositoryTest*"` -> compileDebugUnitTestKotlin FAILED, Unresolved reference 'WaterRepository' / 'WaterState' (expected, not yet implemented). Committed separately.
- GREEN: same command -> BUILD SUCCESSFUL; 4 tests, 0 failures.
- Full: `.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease` -> BUILD SUCCESSFUL, no warnings.

## Concerns
- `setRequestPromotedOngoing` is absent from compileSdk 36.0 stubs (compile error), so it is called by reflection guarded by SDK_INT >= 36, failing silently. Needs device confirmation on Android 16.
- Not covered by JVM tests: adapters (alarm, notification, receivers).

## Pending device checks (R2)
1. `adb shell am broadcast -a dev.lilrajoo.routines.debug.FIRE_REMINDER -p dev.lilrajoo.routines` -> notification "Drink water" appears (needs POST_NOTIFICATIONS granted).
2. Tap Drank: notification disappears; today total shows 250 ml.
3. `adb shell dumpsys alarm | findstr routines` shows next alarm in the next hour block.
4. Reboot phone; alarm is present again.

## Fix round 1
Changes:
1. `ReminderReceiver`: posting is in its own try/catch; the lastWaterEvent write and `scheduleNext` run in `finally`.
2. `RoutinesApp.onCreate` launches a guarded `scheduleNext`. `BootReceiver` also handles TIME_SET/TIMEZONE_CHANGED/SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (code + manifest filter). Note: `Intent.ACTION_TIME_CHANGED` is the constant for `android.intent.action.TIME_SET`.
3. `WaterRepository.todayDrinks` uses a `dayBounds()` flow (emits, then `pause` until next midnight) with `flatMapLatest`; `pause` is an injectable trailing constructor param (default `delay`). New test `total resets when a live collector crosses midnight` (runTest virtual time, fake clock).
4. Manifest `POST_PROMOTED_NOTIFICATIONS`; content intent opening MainActivity (FLAG_IMMUTABLE); reflective call catches `Exception`.
5. `water/WaterReminderLogic.kt` with `shouldRemind` and `afterFire`; `ReminderReceiver` uses `shouldRemind`. Caveat: `afterFire` is only exercised by tests; production scheduling goes through `WaterReminders.scheduleNext`, which calls `WaterScheduler.nextReminder` with the same inputs (now as last event after the write).
Minor: `DrankReceiver` cancel and cast moved inside the try.

Commands and output:
- RED: `.\gradlew.bat testDebugUnitTest --tests "*WaterReminderLogicTest*" --tests "*WaterRepositoryTest*"` -> compile errors Unresolved reference shouldRemind / afterFire (expected). Committed first.
- GREEN: same command -> BUILD SUCCESSFUL; WaterReminderLogicTest tests=5 failures=0; WaterRepositoryTest tests=5 failures=0.
- Full: `.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease` -> BUILD SUCCESSFUL, no warnings.
