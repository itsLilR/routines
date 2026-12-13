### Spec Compliance
- ❌ Issues found:
  - The alarm chain has no starting point on a fresh install (see Important 2). Nothing in `app/src` calls `WaterReminders.scheduleNext` except `onChanged`, `BootReceiver` and `ReminderReceiver`. `MY_PACKAGE_REPLACED` does not fire on first install, so reminders never begin until the first logged drink or a reboot.
  - Review Focus 1 holds only for one-shot reads. The observed flows are frozen to the day they were created (Important 3).
  - "After a reminder fires (posted or gated out) ... next alarm is scheduled" is not guaranteed. A throw from `WaterNotifications.show` skips both the `lastWaterEventMillis` write and the reschedule (Important 1).
- ⚠️ Cannot verify from diff:
  - Device checks (Step 6): notification appears, Drank removes it and the total shows 250 ml, `dumpsys alarm` shows the next hour block, and the alarm survives a reboot. These are pending (R2).
  - Whether `setRequestPromotedOngoing` exists on the device's API level, and whether the notification is actually promoted (see Important 4).
  - `WaterScheduler.nextReminder` behaviour when `lastEvent == now` (Task 6). The "never re-fires in the same hour" claim relies on it.

### Strengths
- `DrankReceiver` cancels 1001 before the async write. Each `logDrink` is an independent insert, so one tap logs once and two logs in the same minute both count (Review Focus 5). Test 4 pins this.
- `WaterRepository` is small and clean. The `WaterState` seam avoids DataStore in JVM tests. `todayBounds` uses `atStartOfDay(zone)` for both ends, so it is DST-safe. The window end is exclusive, and the test covers both boundaries (23:59 yesterday and next midnight excluded).
- One PendingIntent (request code 0, `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`) means rescheduling replaces the alarm. The exact-alarm fallback via `canScheduleExactAlarms()` is correct.
- All three receivers follow `goAsync()` with `finish()` in `finally`, rethrow `CancellationException` and catch `Exception`. `BootReceiver` isolates the geofence and water failures from each other.
- The debug receiver lives only in `app/src/debug`, so it merges into debug builds only. The channel `water`, id 1001, 250 ml and manifest permissions match the brief. Both receivers are `exported=false`. There is no network use.
- The reflective call catches `ReflectiveOperationException`, which includes `InvocationTargetException` and `NoSuchMethodException`. It is gated on `SDK_INT >= 36`, so it cannot crash on older levels.

### Issues

#### Critical (Must Fix)
None.

#### Important (Should Fix)
1. **`ReminderReceiver.kt:27-35`: a failure while posting kills the reminder chain.**
   - Order is `show()`, then `setLastWaterEventMillis`, then `scheduleNext`, all in one try. If `show` throws (`notify` SecurityException, a DB read error in `todayTotalMlNow`, a DataStore read error), the next alarm is never set and the reminders silently stop forever. The report's "never crashes" holds, but the app goes dead.
   - Fix: wrap the post step in its own try/catch. Run the `lastWaterEventMillis` write and `scheduleNext` in a `finally`, or at least independently. If `scheduleNext` itself throws, consider a fallback such as a fixed +1 h alarm.
2. **No component starts the alarm chain on first install** (spec ⚠️ above; grep confirms). Add a `scheduleNext` call at app start (for example `RoutinesApp.onCreate` or `AppContainer` init, off the main thread), or when the user first enables water, so a fresh install actually reminds. Task 11 or 8 might cover this, but then it must be recorded as a dependency. Today the device check would only pass after a reboot or a Drank.
3. **`WaterRepository.kt:46-52,71-76`: `todayDrinks()` and `todayTotalMl()` fix the day bounds when called.** A collector that stays alive across midnight, such as the Water screen or the widget in Tasks 8 and 9, keeps summing yesterday's range until it re-subscribes. This misses Review Focus 1 for the live flows. Fix: re-evaluate bounds on a midnight tick, for example `flow { while (true) { emit(todayBounds()); delay(untilNextMidnight) } }.flatMapLatest { dao.observe... }`. Add a test with a fake clock advanced past midnight.
4. **`WaterNotifications.kt:34-39`: Live Update promotion probably does not happen.** Android 16 promotion normally needs the `POST_PROMOTED_NOTIFICATIONS` permission. That permission is absent from the manifest. The notification also lacks the other promotion criteria (no `setShortCriticalText` and no `contentIntent`). Verify on the Android 16 device. If it is not promoted, add the permission and a content intent. Also widen the catch to `Exception`, since `SecurityException` and `IllegalArgumentException` are not `ReflectiveOperationException`, so "no exception escaping" is not strictly true.
5. **Untested decision logic in adapters** (the task prompt asks for this judgement). Three decisions are inline in Android classes and have no JVM test:
   - The place gate at `ReminderReceiver.kt:29`: `places.isEmpty() || places.any { !inside[it].isNullOrEmpty() }`. This is a core requirement ("reminders only run inside chosen places, empty = everywhere").
   - The "gated or not, set lastEvent = now then reschedule" sequencing, in the same receiver.
   - The `WaterReminders.scheduleNext` inputs: zone, `lastEvent` conversion, window and the exact-versus-inexact choice.
   - Fix: extract a pure `WaterGate.shouldNotify(placeIds, inside)` with tests for empty set, inside, outside and an empty area set. Optionally extract a pure `planNext(now, lastMillis, window, random)`. Also add a test for `litres()` formatting.

#### Minor (Nice to Have)
- `DrankReceiver.kt:409-410`: the `WaterNotifications.cancel` call and the `RoutinesApp` cast sit outside the try. A failure there would crash the receiver. Move them inside, keeping cancel first.
- `ReminderReceiver` and `WaterReminders.cancel`: a stale ongoing notification from an earlier hour stays when a later reminder is gated out (the user left the place) or after the window closes. Consider cancelling 1001 on the gated path.
- `WaterNotifications.kt:35`: the placeholder icon `ic_dialog_info` and the missing `setContentIntent` mean a tap on the body does nothing.
- `AlertNotifier.kt:309`: `ensureWater` is an extension on the object, unlike the member `ensureAlerts`. Move it into `NotificationChannels` for consistency.
- No alarm reschedule on `ACTION_TIMEZONE_CHANGED`, `TIME_SET` or `ACTION_SCHEDULE_EXACT_ALARM_STATE_CHANGED`. The last one is relevant once Task 11 adds the prompt.
- `logDrink` runs `onChanged()` after the insert. If scheduling throws, the caller sees a failure even though the drink is saved. Consider catching and logging inside the hook wiring.
- Tests have no DST-day case, and there is no flow-rollover test (see Important 3).

### Assessment
**Task quality:** Needs fixes
**Reasoning:** The repository and the Drank-once logic are sound and well tested. The reminder chain is fragile, though. A throw while posting stops all future reminders, nothing starts the chain on a fresh install, and the live flows do not roll over at midnight. The place gate is untested logic that should be extracted.
