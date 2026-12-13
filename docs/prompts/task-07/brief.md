> **From the plan header.** Its Global Constraints bind this task. The
> rest is context for the whole plan, not work for this task: your
> requirements are the Task 7 section after the line of dashes.

# Routines App Implementation Plan

**Goal:** A sideloaded Android app with a pluggable rule engine (location/time triggers, Tailscale actions), a randomised water-reminder tracker with a live notification, a filling-bottle screen and a resizable home-screen widget.

**Architecture:** Single Gradle module `:app`. Pure-Kotlin cores (rule engine, place enter/exit state, water scheduling) hold all logic and are unit-tested on the JVM; thin Android adapters (geofencing, AlarmManager, notifications, Glance widget, Room) call into them. Releases are built locally, signed with a key that never enters the repo, and published as GitHub Releases.

**Tech Stack:** Kotlin 2.x, Jetpack Compose (Material 3), Jetpack Glance, Room, DataStore (Preferences), Google Play Services Location (geofencing + fused location), osmdroid (map picker, no API key), AlarmManager, JUnit 4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-13-automation-app-design.md`

## Global Constraints

- Package / applicationId: `dev.lilrajoo.routines`. App label: `Routines`.
- minSdk 34, targetSdk 36, compileSdk 36. Build-tools 36.0.0 (installed).
- JDK: Android Studio's bundled JBR, `C:\Program Files\Android\Android Studio\jbr` (set `JAVA_HOME` for command-line builds).
- Use the latest stable AGP and Kotlin that support compileSdk 36; record exact versions in `gradle/libs.versions.toml` (version catalog).
- Water defaults: goal **2.5 L** (2500 ml), quick amounts **250 ml, 500 ml**, waking window **09:00–22:00**, min gap **25 min**. Notification **Drank** always logs **250 ml**.
- Tailscale package: `com.tailscale.ipn`; receiver component `com.tailscale.ipn/.IPNReceiver`.
- No network permission, no analytics, no accounts. All data on device.
- Never commit `*.jks`, `*.keystore`, `keystore.properties` (already in `.gitignore`).
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Day rollover:** the daily total resets at local midnight, and a reminder that would land after 22:00 moves to the first hour block of the next window (09:xx), not 23:xx. Pinned in Task 6.
2. **Reboot / app update:** alarms and geofences are wiped by Android on reboot and on reinstall. Both are re-registered on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`. Pinned in Tasks 4 and 7.
3. **Overlapping areas of one place:** moving from area 1 into area 2 of "Work" must not fire Leave+Arrive; only the first entry and the last exit count. Pinned in Task 4.
4. **Tailscale missing or the broadcast ignored:** the action must not crash. It logs a failure and posts a "Tap to open Tailscale" notification. Pinned in Task 5.
5. **Double logging:** a Drank tap on the notification plus a widget tap in the same minute are two drinks (both logged), but one notification tap never logs twice (the button is disabled by cancelling the notification before the write). Pinned in Task 7.

---

## File Structure

```
app/src/main/java/dev/lilrajoo/routines/
  RoutinesApp.kt                 Application; builds AppContainer
  AppContainer.kt                manual DI: db, repos, registry, schedulers
  MainActivity.kt                Compose host, bottom nav (Routines | Water | Log)
  engine/Blocks.kt               Trigger/Condition/Action interfaces, BlockContext, Event
  engine/BlockRegistry.kt        id -> block factory; list for editor UI
  engine/RuleEngine.kt           event -> matching rules -> conditions -> actions
  engine/blocks/*.kt             ArrivePlaceTrigger, LeavePlaceTrigger, TimeTrigger,
                                 InPlaceCondition, TimeWindowCondition,
                                 NotifyAction, TailscaleAction
  data/AppDatabase.kt            Room db
  data/Entities.kt               RuleEntity, PlaceEntity, AreaEntity, DrinkEntity, LogEntity
  data/Daos.kt
  data/Settings.kt               DataStore wrapper (water settings, place-inside state)
  places/PlaceStateTracker.kt    pure: area enter/exit -> place arrive/leave
  places/GeofenceManager.kt      register/unregister all areas
  places/GeofenceReceiver.kt     transitions -> tracker -> RuleEngine
  places/BootReceiver.kt         re-register geofences + water alarm
  tailscale/TailscaleController.kt
  water/WaterScheduler.kt        pure: next reminder time
  water/WaterRepository.kt       log drink, today total, reschedule
  water/ReminderReceiver.kt      alarm fires -> gate -> notify -> schedule next
  water/DrankReceiver.kt         notification button
  water/WaterNotifications.kt
  ui/rules/*  ui/places/*  ui/water/*  ui/log/*  ui/setup/*
  widget/WaterWidget.kt          Glance widget + receiver
app/src/test/java/dev/lilrajoo/routines/...   JVM unit tests mirror packages
scripts/release.ps1              build signed APK, create GitHub release
```

---

### Task 7: Water reminders and live notification

**Files:**
- Create: `water/WaterRepository.kt`, `water/WaterReminders.kt`, `water/ReminderReceiver.kt`, `water/DrankReceiver.kt`, `water/WaterNotifications.kt`
- Modify: `places/BootReceiver.kt` (call `WaterReminders.scheduleNext()`), `AndroidManifest.xml` (receivers, `SCHEDULE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`)
- Test: `water/WaterRepositoryTest.kt`

**Interfaces:**
- Consumes: `WaterScheduler.nextReminder` (Task 6), `DrinkDao`, `Settings` (Task 3), `PlaceStateTracker` state via `Settings.insidePlaceAreas` (Task 4).
- Produces:
  - `class WaterRepository(dao, settings, clock: () -> ZonedDateTime) { suspend fun logDrink(ml: Int); fun todayTotalMl(): Flow<Int>; fun todayDrinks(): Flow<List<DrinkEntity>>; suspend fun undo(id: Long) }` — `logDrink` sets `lastWaterEventMillis` and calls `onChanged` hooks (reschedule + widget refresh).
  - `object WaterReminders { suspend fun scheduleNext(context); fun cancel(context) }` using `setExactAndAllowWhileIdle`.
  - Notification channel `water`, notification id `1001`, action `Drank` → `DrankReceiver` with extra `ml=250`.

- [ ] **Step 1: Write failing tests** for `WaterRepository` with an in-memory fake DAO:
  - `today total sums only drinks since local midnight` (Review Focus 1).
  - `logDrink updates lastWaterEvent`.
  - `undo removes drink from total`.
  - `two logs at the same minute count twice` (Review Focus 5).
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** repository.
- [ ] **Step 4: Run**; expect PASS.
- [ ] **Step 5: Implement adapters.** `ReminderReceiver`: if `waterPlaceIds` is non-empty and the user is in none of them, post nothing; set `lastWaterEventMillis` to now either way; schedule next. Otherwise post the notification (ongoing, `setRequestPromotedOngoing(true)` on Android 16 for live-update style, falls back silently), one `Drank` action. `DrankReceiver`: cancel notification 1001 **first**, then `logDrink(250)` (Review Focus 5).
- [ ] **Step 6: Device check.** Use a "Fire reminder now" button (shown in debug builds only, on the Water settings screen) to post the notification; tap Drank; notification disappears; today total shows 250 ml; `adb shell dumpsys alarm | findstr routines` shows the next alarm in the next hour block. Reboot phone; alarm is present again (Review Focus 2).
- [ ] **Step 7: Commit.**

