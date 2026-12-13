> **From the plan header.** Its Global Constraints bind this task. The
> rest is context for the whole plan, not work for this task: your
> requirements are the Task 4 section after the line of dashes.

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

### Task 4: Places and geofencing

**Files:**
- Create: `places/PlaceStateTracker.kt`, `places/GeofenceManager.kt`, `places/GeofenceReceiver.kt`, `places/BootReceiver.kt`, `engine/blocks/PlaceBlocks.kt` (Arrive/Leave triggers, InPlace condition), `ui/places/PlacesScreen.kt`, `ui/places/PlaceEditorScreen.kt`
- Test: `places/PlaceStateTrackerTest.kt`, `engine/blocks/PlaceBlocksTest.kt`

**Interfaces:**
- Consumes: `Event`, `Trigger`, `Condition`, `RuleEngine` (Task 2); `Settings.insidePlaceAreas`, place DAOs (Task 3).
- Produces:
  - `class PlaceStateTracker { fun onAreaEnter(placeId: Long, areaId: Long, inside: Map<Long, Set<Long>>): Pair<Map<Long, Set<Long>>, Event?>; fun onAreaExit(...): Pair<Map<Long, Set<Long>>, Event?> }` returning new state and `PlaceArrived`/`PlaceLeft` only on first entry / last exit.
  - `class GeofenceManager(context, placeDao) { suspend fun registerAll(); suspend fun unregisterAll() }` with request id `"$placeId:$areaId"`.
  - Block ids: `trigger.arrive_place`, `trigger.leave_place`, `condition.in_place` (param `placeId`).

- [ ] **Step 1: Write failing tests** in `PlaceStateTrackerTest`:
  - `first area entry emits Arrived`.
  - `second area entry of same place emits nothing` (Review Focus 3).
  - `exit of one area while inside another emits nothing` (Review Focus 3).
  - `exit of last area emits Left`.
  - `duplicate enter for same area emits nothing`.
  And in `PlaceBlocksTest`: `arrive trigger matches only its placeId`.
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** tracker and blocks; register blocks in `AppContainer`.
- [ ] **Step 4: Run**; expect PASS.
- [ ] **Step 5: Implement adapters.** `GeofenceManager` (enter+exit transitions, `NEVER_EXPIRE`), `GeofenceReceiver` (map request ids, update tracker state in `Settings`, dispatch event via `goAsync()`), `BootReceiver` for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` (Review Focus 2) that calls `registerAll()` (Task 7 adds the water reschedule to this same receiver). Re-register after every place edit.
- [ ] **Step 6: Places UI.** List of places; editor with name, list of areas, osmdroid map to drop a pin, radius slider 100–1000 m (default 150 m), "Use my current location" button.
- [ ] **Step 7: Device check.** Install; create place "Home" with an area on your current position; check `adb shell dumpsys activity broadcasts | findstr GeofenceReceiver` shows the receiver registered and the app log shows `Arrived Home` after re-entering (or use Android Studio's location mock).
- [ ] **Step 8: Commit.**

