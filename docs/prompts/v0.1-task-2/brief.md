> **From the plan header.** Its Global Constraints bind this task. The
> rest is context for the whole plan, not work for this task: your
> requirements are the Task 2 section after the line of dashes.

# v0.1.0 Water Reminder Notification Implementation Plan

**Goal:** The water reminder pops up with an always-visible full-width "Drank 250 ml" button (an optional Maps-style live card when the phone allows it), and reminders fire on the minute.

**Architecture:**
- A pure `notificationMode` decides between our own big-button layout (default) and an opt-in promoted Live Update.
- `WaterNotifications.show` builds one or the other on a new high-importance channel.
- A shared `ExactAlarms.schedule` uses `setAlarmClock` when exact alarms are allowed, for both the water reminder and time triggers.

**Tech Stack:** Kotlin, Android framework `Notification`/`RemoteViews`/`AlarmManager`, DataStore, Compose (settings + setup screens), JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-13-v0.1-notification-design.md`

## Global Constraints
- **Package and SDKs:** package `dev.lilrajoo.routines`; minSdk 34, target/compileSdk 36.
- **ASCII-only Kotlin/XML sources:** use `\uXXXX` escapes or `strings.xml` for any non-ASCII text.
- **Button text:** exactly `Drank 250 ml`. The button logs 250 ml through the existing `DrankReceiver` (`EXTRA_ML`), with no change to its logic.
- **Notification:** title `Drink water`. Body `<total> of <goal> today`, using the existing `WaterNotifications.litres` formatting (e.g. `1.0 L of 2.5 L today`). No progress bar.
- **Channel:** new id `water_alerts`, name `Water reminders`, `IMPORTANCE_HIGH`. Delete the old channel id `water`.
- **Lock screen:** both modes use `VISIBILITY_PUBLIC`, `CATEGORY_REMINDER` and ongoing, with small icon `R.drawable.ic_stat_water` (vector water drop, white on transparent, 24dp).
- **Live card:** off by default. Setting key `live_card_enabled`, label `Maps-style live card`, note `Only works if your phone supports it`.
- **Exact alarms:** when `canScheduleExactAlarms()`, use `setAlarmClock(AlarmClockInfo(trigger, showIntent), pi)`. `showIntent` opens MainActivity with extra `tab=water`. Otherwise use `setAndAllowWhileIdle(RTC_WAKEUP, ...)`.
- **Commits:** every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus
1. **An existing ongoing reminder** from the old `water` channel when the update installs. Expected: it is cancelled or replaced, not left orphaned (Task 1, deleting the old channel cancels its notifications; verify on device).
2. **Live card switched on but the phone refuses promotion.** Expected: big-button mode is used (`notificationMode` test).
3. **Notifications permission revoked.** Expected: `show` stays a no-op, with no crash (unchanged guard; keep it first).
4. **Exact alarms revoked after an alarm-clock alarm is set.** Expected: the next schedule falls back to `setAndAllowWhileIdle`, with no SecurityException crash (Task 2 catches SecurityException and falls back).
5. **Tapping Drank twice quickly** (heads-up plus shade). Expected: a single 250 ml entry. The existing DrankReceiver cancels the notification first; confirm the RemoteViews button uses the same PendingIntent (request code 1).

---

### Task 2: On-time reminders with alarm-clock alarms

**Files:**
- Create: `app/src/main/java/dev/lilrajoo/routines/alarms/ExactAlarms.kt`
- Modify: `app/src/main/java/dev/lilrajoo/routines/water/WaterReminders.kt` (lines 32-38)
- Modify: `app/src/main/java/dev/lilrajoo/routines/engine/TimeTriggerScheduler.kt` (`arm`, lines 87-97)
- Test: `app/src/test/java/dev/lilrajoo/routines/alarms/ExactAlarmsTest.kt`

**Interfaces:**
- Produces:
  - `enum class AlarmKind { ALARM_CLOCK, INEXACT }`
  - `fun alarmKind(canExact: Boolean): AlarmKind` (pure)
  - `fun ExactAlarms.schedule(context: Context, triggerAtMillis: Long, operation: PendingIntent)`. It calls `setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent(context)), operation)` for ALARM_CLOCK. If that throws `SecurityException`, it logs and falls back to `setAndAllowWhileIdle(RTC_WAKEUP, triggerAtMillis, operation)`.
  - `showIntent` is an activity PendingIntent: request code 3, MainActivity with extra `tab=water`, IMMUTABLE | UPDATE_CURRENT.
- Consumes: the existing PendingIntents in `WaterReminders.alarmIntent` and `TimeTriggerScheduler.pendingIntent`, unchanged, so `cancel` still works.

- [ ] **Step 1: Write failing tests**

```kotlin
@Test fun `exact allowed uses alarm clock`() = assertEquals(AlarmKind.ALARM_CLOCK, alarmKind(true))
@Test fun `exact not allowed is inexact`() = assertEquals(AlarmKind.INEXACT, alarmKind(false))
```

- [ ] **Step 2: Run them; expect a compile failure**

Run: `./gradlew.bat testDebugUnitTest --tests "*ExactAlarmsTest"`

- [ ] **Step 3: Implement `ExactAlarms` and replace both call sites with `ExactAlarms.schedule(...)`.** Keep the existing log lines. The widget midnight refresh stays inexact; leave it unchanged.

- [ ] **Step 4: Run** `./gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, no warnings, ASCII scan clean.

- [ ] **Step 5: Commit** (failing-test commit first), then push. In the report, list the device checks:
  - `dumpsys alarm` shows the reminder with window 0;
  - the status-bar alarm icon appears;
  - the reminder fires on the minute.
