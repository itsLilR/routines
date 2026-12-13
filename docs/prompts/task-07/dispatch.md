You are implementing Task 7: Water reminders and live notification — for "Routines", a personal Android app (Kotlin). This is the feature the user cares most about day to day: a reminder fires at a random minute each hour, shows a live notification with a **Drank** button that logs 250 ml and disappears, and the next reminder is scheduled.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–6, merged) — read these files for exact names
- `water/WaterScheduler.kt`: `WaterScheduler.nextReminder(now, lastEvent, windowStart, windowEnd, minGap = 25 min, random): ZonedDateTime`. It can throw `IllegalArgumentException`/`IllegalStateException` on bad input.
- `data/Daos.kt`: the drink DAO has `insert(drink): Long`, `drinksBetween(start, end)`, `observeDrinksBetween(start, end): Flow<List<DrinkEntity>>`. Add `delete`/`deleteById` if undo needs it.
- `data/Settings.kt`: `waterPlaceIds: Flow<Set<Long>>`, `lastWaterEventMillis: Flow<Long?>`, `setLastWaterEventMillis`, `windowStart`/`windowEnd: Flow<LocalTime>`, `insidePlaceAreas: Flow<Map<Long, Set<Long>>>`.
- `places/BootReceiver.kt` re-registers geofences on BOOT_COMPLETED / MY_PACKAGE_REPLACED. Add the water reschedule there.
- A notification helper `NotificationChannels.ensureAlerts(...)` exists (from Task 5). Add `ensureWater(...)` beside it (channel id `water`, name "Water reminders").
- `AppContainer` holds db, settings and other singletons. Add `waterRepository` there.

## Controller rulings for this task
- **R15:** `ReminderReceiver` wraps the whole schedule computation in try/catch (rethrow CancellationException). On failure it logs and returns, and never crashes. Use `goAsync()` with `finish()` in `finally`, as `GeofenceReceiver` does.
- **Exact alarms:** `SCHEDULE_EXACT_ALARM` is user-granted on Android 14+. If `alarmManager.canScheduleExactAlarms()` is false, fall back to `setAndAllowWhileIdle`. Task 11 adds the prompt. Use one PendingIntent (request code 0, FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT) so rescheduling replaces the old alarm.
- **Live update:** build with `Notification.Builder`, `setOngoing(true)`, a "Drink water" title, and text like "1.2 L of 2.5 L today". The goal comes from `Settings.goalMl` and today's total from the repository. Call `setRequestPromotedOngoing(true)` (API 36). If POST_NOTIFICATIONS isn't granted, skip posting but still schedule the next alarm.
- **Debug "Fire reminder now":** the Water settings screen doesn't exist until Task 8. In this task, expose `WaterReminders.fireNow(context)` (posts the reminder notification immediately, ignoring the place gate), and register a **debug-only** receiver in `app/src/debug/AndroidManifest.xml` for action `dev.lilrajoo.routines.debug.FIRE_REMINDER`, so the device session can run `adb shell am broadcast -a dev.lilrajoo.routines.debug.FIRE_REMINDER -p dev.lilrajoo.routines`. Task 8 adds the button. The release build must not contain that receiver.
- **Place gate:** "inside one of `waterPlaceIds`" means the `insidePlaceAreas` map has a non-empty set for at least one of those ids. An empty `waterPlaceIds` means everywhere.
- `WaterRepository(dao, settings, clock: () -> ZonedDateTime, onChanged: suspend () -> Unit = {})` uses a single `onChanged` hook. `AppContainer` wires it to `WaterReminders.scheduleNext(context)`, and Task 9 will add the widget refresh to the same hook. The JVM tests use an in-memory fake DAO (implement the DAO interface in the test) and a fake Settings-like source. If `Settings` can't be faked because it needs a DataStore, introduce a tiny interface `WaterState { suspend fun setLastWaterEvent(millis: Long) }`, have `Settings` implement it, and depend on that.
- "Today" = from local midnight in the clock's zone to the next midnight.
- Device check (Step 6) is pending (R2). List it, with the adb broadcast above, in your report.
