# Task 4 report: Places and geofencing

## Implemented
- places/PlaceStateTracker.kt (pure), engine/blocks/PlaceBlocks.kt (trigger.arrive_place, trigger.leave_place, condition.in_place; registerPlaceBlocks), engine/AndroidBlockContext.kt (R9)
- places/GeofenceManager.kt (ids "$placeId:$areaId", ENTER|EXIT, NEVER_EXPIRE, SecurityException caught and logged), GeofenceReceiver.kt (defensive id parsing, goAsync finished in finally, state saved to Settings then engine.dispatch), BootReceiver.kt (BOOT_COMPLETED + MY_PACKAGE_REPLACED, goAsync)
- ui/places/PlacesScreen.kt, PlaceEditorScreen.kt (name, areas list, osmdroid map tap-to-pin, radius slider 100-1000 default 150, "Use my current location" requesting ACCESS_FINE_LOCATION only on tap; registerAll after save/delete)
- AppContainer registers place blocks and owns geofenceManager; MainActivity shows PlacesScreen (R10); manifest: INTERNET (R6), FINE/BACKGROUND location, RECEIVE_BOOT_COMPLETED, receivers; build.gradle.kts buildConfig = true (needed for BuildConfig.APPLICATION_ID as osmdroid user agent).

## TDD
- RED: `gradlew testDebugUnitTest --tests "*PlaceStateTrackerTest*" --tests "*PlaceBlocksTest*"` -> compileDebugUnitTestKotlin failed: Unresolved reference 'registerPlaceBlocks' (and PlaceStateTracker missing). Commit 54b800a.
- GREEN: same command -> BUILD SUCCESSFUL; PlaceStateTrackerTest 6/6, PlaceBlocksTest 3/3.
- Full: `gradlew clean testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, all tests pass (2+4+14+3+6), no compiler warnings (only an AGP strip notice).

## Self-review / concerns
- Added tests beyond brief: leave trigger, in-place condition, exit-without-inside.
- registerAll does not prune stale inside-state for deleted/moved areas (GeofenceManager signature has no Settings); a deleted area that was "inside" keeps the place inside until another exit. Could be handled in Task 11/later.
- osmdroid cache is pointed at cacheDir; ACCESS_NETWORK_STATE not declared (R6: INTERNET only); tiles may fail silently if osmdroid needs it.
- ACCESS_BACKGROUND_LOCATION is declared but not requested at runtime (Task 11). Without it geofences won't fire in the background.
- Commit trailer follows implementer-rules (Claude Opus 5.5), which differs from the harness attribution reminder (Sonnet 5.5).

## Pending device checks (R2)
Step 7: install; create place "Home" with an area on current position; `adb shell dumpsys activity broadcasts | findstr GeofenceReceiver` shows receiver registered; app log shows `PlaceArrived(placeId=...)` (tag GeofenceReceiver) / "Arrived Home" after re-entering, or use Android Studio location mock.

## Pre-review fixes
- R12: added `pruneInside(inside, existing)` in PlaceStateTracker.kt; `GeofenceManager(context, placeDao, settings)` now prunes stale inside-state in `registerAll()` (no events). AppContainer updated. Note: pruning runs inside the SecurityException try block, after removeGeofences, so it is skipped when location permission is missing.
- RED: 3 new PlaceStateTrackerTest cases -> Unresolved reference 'pruneInside' (commit "Add failing tests for pruneInside"). GREEN: PlaceStateTrackerTest 9/9; full `testDebugUnitTest assembleDebug` BUILD SUCCESSFUL.
- R11: ACCESS_NETWORK_STATE added to manifest.

## Fix round 1
- Race: `Settings.updateInsidePlaceAreas(transform)` does decode/transform/encode inside one `dataStore.edit`, returns the new map. `GeofenceReceiver` computes the tracker event inside the transform and dispatches after the edit. `registerAll()` prune uses the same function. Old `setInsidePlaceAreas` is kept (no remaining callers; Task 3 API).
- registerAll/unregisterAll now catch Exception (rethrow CancellationException) after SecurityException; prune moved before `removeGeofences`.
- Receiver processes each request id in its own try/catch, so one failure no longer aborts the rest.
- Test added: `sequential transforms enter two areas of one place emit one Arrived` (PlaceStateTrackerTest 10/10). DataStore not tested on JVM.
- `testDebugUnitTest assembleDebug`: BUILD SUCCESSFUL, no warnings.
