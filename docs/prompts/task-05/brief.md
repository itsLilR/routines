> **From the plan header.** Its Global Constraints bind this task. The
> rest is context for the whole plan, not work for this task: your
> requirements are the Task 5 section after the line of dashes.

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

### Task 5: Tailscale action

**Files:**
- Create: `tailscale/TailscaleController.kt`, `engine/blocks/TailscaleAction.kt`, `engine/blocks/NotifyAction.kt`
- Modify: `AndroidManifest.xml` (`<queries><package android:name="com.tailscale.ipn"/></queries>`)
- Test: `engine/blocks/TailscaleActionTest.kt`

**Interfaces:**
- Consumes: `Action`, `ActionResult` (Task 2).
- Produces:
  - `interface TailscaleController { fun isInstalled(): Boolean; fun setConnected(on: Boolean) }`
  - `object TailscaleIntents { const val PACKAGE = "com.tailscale.ipn"; const val RECEIVER = "com.tailscale.ipn.IPNReceiver"; var CONNECT; var DISCONNECT }` — action strings set from Step 1's findings.
  - Block ids: `action.tailscale` (param `state` = `on`|`off`), `action.notify` (params `title`, `text`).

- [ ] **Step 1: Verify the action names on the phone.** With Tailscale installed and USB debugging on, run `adb shell dumpsys package com.tailscale.ipn | findstr /i "IPNReceiver CONNECT"`. Record the exact action strings in `TailscaleIntents`. Then test: `adb shell am broadcast -n com.tailscale.ipn/.IPNReceiver -a <CONNECT action>`, check that Tailscale connects; same for disconnect.
- [ ] **Step 2: Write failing tests** with a fake controller:
  - `state on calls setConnected(true) and returns ok`.
  - `not installed returns ok=false with message "Tailscale not installed"` and does not call `setConnected` (Review Focus 4).
  - `controller throwing returns ok=false` (Review Focus 4).
- [ ] **Step 3: Run**; expect FAIL.
- [ ] **Step 4: Implement** `AndroidTailscaleController` sending an explicit broadcast to `RECEIVER`; on `ok=false`, the action also posts a notification "Tailscale couldn't be switched — tap to open" that launches Tailscale.
- [ ] **Step 5: Run**; expect PASS.
- [ ] **Step 6: Device check.** Create rule "Arrive Home → Tailscale on", "Leave Home → Tailscale off"; trigger by editing the area onto/off your position; Tailscale toggles and the Log shows both entries.
- [ ] **Step 7: Commit.**

