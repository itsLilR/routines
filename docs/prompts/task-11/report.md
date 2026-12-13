# Task 11 report: First-run setup and health check

## Implemented
- `ui/setup/HealthCheck.kt`: pure core (`PermissionSnapshot`, `HealthStatus`, `healthItems`, `allRequiredOk`, `missingRequired`, `HealthIds`); Android shell (`readSnapshot`, `settingsFixIntent`, `startSafely` with ActivityNotFoundException fallback to app details, `rearmEverything`, `rememberHealthState` re-reading on ON_RESUME).
- `ui/setup/SetupScreen.kt`: `SetupScreen` (Fix buttons, background location disabled until fine location granted with "Allow all the time" hint, ColorOS tick saved to Settings, Done enabled when required ok, Skip for now) and `HealthCard`.
- `data/Settings.kt`: `colorOsAutostartConfirmed`, `setupComplete` flows and setters (default false).
- `MainActivity.kt`: setup shown until setupComplete (or reopened from the card); health card on Routines tab while a required item is missing; re-arm on not-all-ok -> all-ok transition, and on Done.
- Manifest: `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

## TDD
- RED: `.\gradlew.bat testDebugUnitTest --tests "*HealthCheckTest*"` -> `Unresolved reference 'PermissionSnapshot'` (expected; types did not exist). Committed.
- GREEN: same command after implementation, 8 tests, 0 failures.
- Full suite: `.\gradlew.bat testDebugUnitTest assembleDebug --rerun-tasks` -> BUILD SUCCESSFUL, no warnings.

## Notes / concerns
- Skip sets setupComplete without re-arming; the transition observer re-arms later when permissions arrive. Done re-arms once.
- Android-side UI (launchers, intents, lifecycle refresh) is not unit-tested; covered by device checks.
- Health card is placed by MainActivity above RulesScreen (RulesScreen unchanged).

## Pending device checks (R2)
- Step 2 on the Find X9 Pro: every item can be satisfied (notifications, fine, background "Allow all the time", exact alarms, battery unrestricted, ColorOS auto-start tick); after locking the phone for an hour, a water reminder still arrives in the next hour block.
- Returning from Settings updates the screen; health card disappears once required items are ok; tapping it reopens setup.

## Fix round 1
Changes:
- `AppContainer.appScope` (`CoroutineScope(SupervisorJob() + Dispatchers.Default)`). Done/Skip now launch on it: re-arm first (when all required items are ok, for Skip as well), then write setupComplete, so neither depends on the screen's scope. `onFinished()` is called immediately.
- Permission launchers: on a result still not granted with no rationale available, mark the item denied, show "Denied - enable it in App info > Permissions" and open app details via `startSafely`.
- Pure `shouldRearm(prev: Boolean?, now: Boolean)` (true only for false -> true; null -> true is false). MainActivity sets `wasRequiredOk` before launching the re-arm on `appScope`.
TDD: RED commit "Add failing shouldRearm test": `.\gradlew.bat testDebugUnitTest --tests "*HealthCheckTest*"` -> `Unresolved reference 'shouldRearm'`. GREEN: HealthCheckTest 9 tests, 0 failures.
Full: `.\gradlew.bat testDebugUnitTest assembleDebug --rerun-tasks` -> BUILD SUCCESSFUL, no warnings.
