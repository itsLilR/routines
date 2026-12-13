# Routines App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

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

### Task 1: Project scaffold, signing and release script

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `RoutinesApp.kt`, `MainActivity.kt` (shows "Routines" text), `scripts/release.ps1`

**Interfaces:**
- Produces: `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`, `./gradlew assembleRelease` all work; `scripts/release.ps1 -Version 0.1.0`.

- [ ] **Step 1: Generate the Gradle wrapper.** Download the latest Gradle distribution zip from `https://services.gradle.org/distributions/` into the scratchpad, extract it there, run its `gradle wrapper` in the repo root, then delete nothing from the repo except the temp files.
- [ ] **Step 2: Write the Gradle files** with the Global Constraints values; enable Compose; add all Tech Stack dependencies through the version catalog.
- [ ] **Step 3: Signing.** Create `%USERPROFILE%\.routines\release.jks` with `keytool` (alias `routines`, RSA 4096, validity 10000 days). The user types the passwords in a terminal; they go into `%USERPROFILE%\.routines\keystore.properties` (outside the repo). `app/build.gradle.kts` reads that path for `signingConfigs.release` and falls back to debug signing if the file is missing.
- [ ] **Step 4: Build.** Run `.\gradlew.bat assembleDebug` with `JAVA_HOME` set. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 5: Install on phone.** `adb install -r app\build\outputs\apk\debug\app-debug.apk`; launch; expect "Routines" on screen.
- [ ] **Step 6: Write `scripts/release.ps1`** taking `-Version`: sets `versionName`/`versionCode` (from `-Version`, `major*10000+minor*100+patch`) via Gradle properties, runs `assembleRelease`, copies the APK to `routines-v<Version>.apk`, runs `gh release create v<Version> <apk> --title "Routines v<Version>" --generate-notes`.
- [ ] **Step 7: Commit** scaffold + script.
- [ ] **Step 8: Tell the user to back up `%USERPROFILE%\.routines\`** (e.g. to a USB drive or password manager). Without it, future updates cannot install over the current app.

### Task 2: Rule engine core

**Files:**
- Create: `engine/Blocks.kt`, `engine/BlockRegistry.kt`, `engine/RuleEngine.kt`
- Test: `engine/RuleEngineTest.kt`

**Interfaces:**
- Produces:
  - `sealed interface Event { data class PlaceArrived(val placeId: Long); data class PlaceLeft(val placeId: Long); data class TimeTick(val time: java.time.LocalTime) }`
  - `interface Trigger { val config: Map<String,String>; fun matches(event: Event): Boolean }`
  - `interface Condition { val config: Map<String,String>; suspend fun isMet(ctx: BlockContext): Boolean }`
  - `interface Action { val config: Map<String,String>; suspend fun run(ctx: BlockContext): ActionResult }`
  - `data class ActionResult(val ok: Boolean, val message: String)`
  - `interface BlockContext { val now: java.time.ZonedDateTime; suspend fun isInsidePlace(placeId: Long): Boolean; val android: android.content.Context? }`
  - `data class BlockSpec(val id: String, val kind: Kind, val label: String, val params: List<ParamSpec>)` with `enum class Kind { TRIGGER, CONDITION, ACTION }` and `data class ParamSpec(val key: String, val label: String, val type: ParamType)` (`PLACE`, `TIME`, `TEXT`, `CHOICE`)
  - `class BlockRegistry { fun register(spec: BlockSpec, factory: (Map<String,String>) -> Any); fun specs(kind: Kind): List<BlockSpec>; fun create(id: String, config: Map<String,String>): Any }`
  - `data class Rule(val id: Long, val name: String, val enabled: Boolean, val trigger: Trigger, val conditions: List<Condition>, val actions: List<Action>)`
  - `class RuleEngine(private val rules: suspend () -> List<Rule>, private val log: suspend (ruleName: String, result: ActionResult) -> Unit) { suspend fun dispatch(event: Event, ctx: BlockContext) }`

- [ ] **Step 1: Write failing tests** in `RuleEngineTest` with fake blocks:
  - `dispatch runs actions of enabled matching rule` — one action called once.
  - `disabled rule does nothing` — action not called.
  - `unmet condition blocks actions` — action not called.
  - `actions run in order and each result is logged` — log receives two entries in order.
  - `failing action does not stop the next action` — first throws, second still runs, log has `ok=false` then `ok=true`.
- [ ] **Step 2: Run** `.\gradlew.bat testDebugUnitTest --tests "*RuleEngineTest"`; expect FAIL (unresolved references).
- [ ] **Step 3: Implement** the interfaces and `RuleEngine.dispatch` (catch exceptions per action and convert to `ActionResult(false, e.message ?: "error")`).
- [ ] **Step 4: Run** tests; expect PASS.
- [ ] **Step 5: Commit.**

### Task 3: Storage

**Files:**
- Create: `data/Entities.kt`, `data/Daos.kt`, `data/AppDatabase.kt`, `data/Settings.kt`, `AppContainer.kt`
- Test: `data/RuleMapperTest.kt`

**Interfaces:**
- Consumes: `BlockRegistry`, `Rule` (Task 2).
- Produces:
  - `RuleEntity(id, name, enabled, triggerId, triggerConfigJson, conditionsJson, actionsJson)`; JSON is a list of `{ "id": ..., "config": {...} }`.
  - `PlaceEntity(id, name)`, `AreaEntity(id, placeId, lat: Double, lng: Double, radiusM: Float)`
  - `DrinkEntity(id, timestampMillis: Long, ml: Int)`, `LogEntity(id, timestampMillis, title, ok: Boolean, message)`
  - `fun RuleEntity.toRule(registry: BlockRegistry): Rule` / `fun ruleToEntity(...)`
  - `class Settings(dataStore)` with flows + setters: `goalMl` (2500), `quickAmountsMl` (`[250, 500]`), `windowStart` (09:00), `windowEnd` (22:00), `waterPlaceIds: Set<Long>` (empty = everywhere), `insidePlaceAreas: Map<Long, Set<Long>>`, `lastWaterEventMillis: Long?`.
  - `class AppContainer(context)` exposing db, daos, settings, registry, engine.

- [ ] **Step 1: Write failing test** `round trip keeps block ids and config` — build a `RuleEntity` with an ArrivePlace trigger (`placeId=3`) and a fake action, `toRule` then back, assert equal JSON.
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** entities, DAOs (`Flow` queries for lists; `drinksBetween(start, end)`), database (version 1, `exportSchema = true` into `app/schemas`), mapper (kotlinx.serialization), `Settings`, `AppContainer`.
- [ ] **Step 4: Run**; expect PASS. Run `assembleDebug`; expect success.
- [ ] **Step 5: Commit.**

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

### Task 6: Water scheduling algorithm

**Files:**
- Create: `water/WaterScheduler.kt`
- Test: `water/WaterSchedulerTest.kt`

**Interfaces:**
- Produces: `object WaterScheduler { fun nextReminder(now: ZonedDateTime, lastEvent: ZonedDateTime?, windowStart: LocalTime, windowEnd: LocalTime, minGap: Duration = Duration.ofMinutes(25), random: Random): ZonedDateTime }`

Rule (spec: one reminder per clock hour, random minute, ≥25 min after last drink or reminder, missed → next hour):
- If `lastEvent` is in the current hour or later, the target block is the next clock hour; otherwise the current hour.
- Earliest = max(block start, `lastEvent + minGap`, `now`); latest = block end (exclusive). Pick uniformly in [earliest, latest).
- If the block is outside [windowStart, windowEnd) or earliest ≥ latest, move to the next block; if past `windowEnd`, jump to `windowStart` on the next day (Review Focus 1).

- [ ] **Step 1: Write failing tests** (seeded `Random`, zone `Asia/Kolkata`):
  - `drink at 09:50 gives reminder in 10:15..10:59` (the user's example).
  - `drink at 09:10 gives reminder in 10:00..10:59` (one per hour; a drink fills its hour).
  - `ignored reminder at 10:20 gives next in 11:00..11:59`.
  - `no events today at 08:00 gives first reminder in 09:00..09:59`.
  - `drink at 21:40 gives reminder next day 09:00..09:59` (Review Focus 1).
  - `result is never before now` across 1000 random seeds and minutes.
  - `drink at 09:50 recomputed at 11:30 gives reminder in 11:30..11:59` (after a reboot, the current hour still gets its reminder).
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** `nextReminder`.
- [ ] **Step 4: Run**; expect PASS.
- [ ] **Step 5: Commit.**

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

### Task 8: Water screen

**Files:**
- Create: `ui/water/WaterScreen.kt`, `ui/water/BottleView.kt`, `ui/water/WaterSettingsScreen.kt`, `ui/water/WaterViewModel.kt`
- Test: `ui/water/WaterProgressTest.kt`

**Interfaces:**
- Consumes: `WaterRepository`, `Settings` (Tasks 3, 7).
- Produces: `fun fillFraction(totalMl: Int, goalMl: Int): Float` (clamped 0..1); `fun formatLitres(ml: Int): String` (`1250 -> "1.25 L"`, `1200 -> "1.2 L"`, `0 -> "0 L"`); `@Composable fun BottleView(fraction: Float, modifier: Modifier)`.

- [ ] **Step 1: Write failing tests:** `fillFraction(1200, 2500) == 0.48f`, `fillFraction(3000, 2500) == 1f`, `fillFraction(0, 0) == 0f`; the three `formatLitres` cases above.
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** helpers, then UI: header `"1.2 L / 2.5 L"`, `BottleView` (Canvas bottle outline, water fill with animated level and a gentle wave), one button per quick amount (`+250 ml`, `+500 ml`), today's log list with swipe-to-undo. Settings screen: goal, quick amounts (add/remove), window start/end, places where reminders run.
- [ ] **Step 4: Run**; expect PASS. Install and check the bottle fills when tapping `+500 ml`.
- [ ] **Step 5: Commit.**

### Task 9: Resizable widget

**Files:**
- Create: `widget/WaterWidget.kt`, `widget/WaterWidgetReceiver.kt`, `widget/LogDrinkAction.kt`, `res/xml/water_widget_info.xml`
- Modify: `WaterRepository` change hook calls `WaterWidget().updateAll(context)`

**Interfaces:**
- Consumes: `WaterRepository.logDrink`, `fillFraction`, `formatLitres` (Tasks 7, 8), `Settings.quickAmountsMl`.
- Produces: `SizeMode.Responsive(setOf(SMALL = DpSize(57.dp, 57.dp), MEDIUM = DpSize(130.dp, 130.dp), LARGE = DpSize(250.dp, 130.dp)))`; `LogDrinkAction` reads parameter key `ml`.

- [ ] **Step 1: Implement** widget info (`resizeMode="horizontal|vertical"`, `minWidth/minHeight` 57dp, `targetCellWidth/Height` 2) and layouts per the spec: small = progress + `+250`; medium = small bottle image (pre-rendered fill levels 0–10 as vector drawables) + progress + `+250` `+500`; large = bigger bottle + progress + all quick amounts + "last 10:42". Tapping background opens `MainActivity` on the Water tab. A widget tap goes through `logDrink`, so it resets the 25-minute rule.
- [ ] **Step 2: Build and install;** add the widget on the ColorOS home screen; resize through all three sizes; tap `+500` and see the total and the in-app screen update within a second.
- [ ] **Step 3: Commit.**

### Task 10: Rule editor, log, navigation

**Files:**
- Create: `ui/rules/RulesScreen.kt`, `ui/rules/RuleEditorScreen.kt`, `ui/log/LogScreen.kt`, `engine/blocks/TimeBlocks.kt` (`trigger.time` param `time`; `condition.time_window` params `start`, `end`), `engine/TimeTriggerScheduler.kt`
- Modify: `MainActivity.kt` (bottom nav: Routines | Water | Log; Places reachable from Routines)
- Test: `engine/blocks/TimeBlocksTest.kt`

**Interfaces:**
- Consumes: `BlockRegistry.specs`, `RuleEngine`, DAOs (Tasks 2–5).

- [ ] **Step 1: Write failing tests:** `time window 22:00-06:00 contains 23:30 and 05:00, not 12:00` (overnight window); `time trigger matches only its minute`.
- [ ] **Step 2: Run**; expect FAIL.
- [ ] **Step 3: Implement** time blocks and `TimeTriggerScheduler` (one exact alarm per enabled time rule, re-armed after firing, on boot and on rule edit).
- [ ] **Step 4: Run**; expect PASS.
- [ ] **Step 5: UI.** Rules list with enable switches; editor: pick trigger from `registry.specs(TRIGGER)`, add conditions/actions, render each `ParamSpec` (`PLACE` = place dropdown, `TIME` = time picker, `CHOICE` = segmented buttons, `TEXT` = text field). Log screen: newest first, red/green dot for `ok`.
- [ ] **Step 6: Commit.**

### Task 11: First-run setup and health check

**Files:**
- Create: `ui/setup/SetupScreen.kt`, `ui/setup/HealthCheck.kt`
- Modify: `MainActivity.kt` (show setup until all required items pass; health card on Routines tab if any later fails)

**Interfaces:**
- Produces: `data class HealthItem(val id: String, val label: String, val ok: Boolean, val fix: Intent)`; `fun healthItems(context): List<HealthItem>` covering: notifications, fine location, background location, exact alarms, ignore battery optimisations, and a manual "ColorOS auto-start / allow background activity" item (cannot be detected; user ticks it after opening the app's info page).

- [ ] **Step 1: Implement** screen that walks through items in order, each with a "Fix" button opening the right settings page.
- [ ] **Step 2: Device check** on the Find X9 Pro: every item can be satisfied; after locking the phone for an hour, a reminder still arrives in the next hour block.
- [ ] **Step 3: Commit.**

### Task 12: First release

- [ ] **Step 1:** Update README roadmap checkboxes and add two real screenshots (`docs/screenshots/water.png`, `docs/screenshots/widget.png`) captured with `adb exec-out screencap -p`.
- [ ] **Step 2:** Run all tests: `.\gradlew.bat testDebugUnitTest`; expect `BUILD SUCCESSFUL` with 0 failures.
- [ ] **Step 3:** Run `scripts\release.ps1 -Version 0.1.0`; expect a release at `https://github.com/lilrajoo/routines/releases/tag/v0.1.0` with `routines-v0.1.0.apk`.
- [ ] **Step 4:** User installs from the release page on the phone (through the OPPO install prompt). If the debug build is installed, uninstall it first (different signature).
- [ ] **Step 5:** Commit README changes and push.
