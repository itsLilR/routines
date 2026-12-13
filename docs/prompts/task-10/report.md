# Task 10 report: Rule editor, log, navigation

## Implemented
- `engine/blocks/TimeBlocks.kt`: `trigger.time` (param `time`, "HH:mm", matches same hour+minute), `condition.time_window` (`start`/`end`, inclusive start, exclusive end, overnight wrap, start == end = always), `registerTimeBlocks`, `parseTimeOrNull`, `TIME_FORMAT`. Registered in `AppContainer`.
- `engine/TimeTriggerScheduler.kt`: pure `nextOccurrence(time, now)`; `TimeTriggerScheduler.rearmAll/cancel` (request code 10_000 + ruleId, rule id extra, exact alarm when `canScheduleExactAlarms()` else `setAndAllowWhileIdle`); `TimeTriggerReceiver` (dispatches `TimeTick(configured time)` with `AndroidBlockContext`, then re-arms). Receiver registered in the manifest (not exported). Re-armed from `RoutinesApp.onCreate`, `BootReceiver`, and after every rule save / delete / enable toggle. `rearmAll` cancels the alarm of every disabled or non-time rule; delete also calls `cancel(id)`.
- `ui/rules/RuleDraft.kt`: `BlockDraft`, `RuleDraft`, pure `validateRule(draft): List<String>`, `summarize`, entity<->draft mapping.
- `ui/rules/RulesScreen.kt` (name, one-line summary, switch, delete icon + confirm dialog), `ui/rules/RuleEditorScreen.kt` (trigger / conditions / actions from the registry; PLACE dropdown, TIME Material time picker, CHOICE segmented buttons, TEXT field; Save disabled with a "Still missing" list; draft survives rotation via a JSON saver), `ui/log/LogScreen.kt` (200 newest, green/red dot, title, message, relative time, Clear log behind a confirm dialog).
- `MainActivity`: bottom nav Routines | Water | Log. Navigation choice: **plain state switch** (tab + sub-screen, all `rememberSaveable`), not Navigation Compose. Back: sub-screen -> its tab; non-start tab -> Routines; Routines -> exit. Places opens from the Routines top bar, Water settings from the Water top bar; the widget's `"tab" = "water"` extra is honoured on launch and `onNewIntent`. Places screen got a top bar with back and its inner editor handles back to its list.
- Icons: `material-icons-core` added to the catalog and `build.gradle.kts`; text buttons in Water/WaterSettings/Places replaced with icons.
- Small supporting changes: `RuleDao.all()`, `LogDao.observeRecent(limit)`, `BlockRegistry.spec(id)`.

## Deviation to review
`RuleEngine.dispatch` gained an optional `onlyRuleId: Long? = null` parameter. Each time rule has its own alarm; without it, two rules set to the same minute would each run twice (each alarm dispatches to all matching rules). Default behaviour is unchanged and existing tests pass.

## TDD
RED: `.\gradlew.bat testDebugUnitTest --tests "*TimeBlocksTest*" --tests "*RuleDraftTest*" --tests "*TimeTriggerSchedulerTest*"` -> `compileDebugUnitTestKotlin FAILED`, `Unresolved reference 'registerTimeBlocks'`, `'nextOccurrence'`, `'RuleDraft'`, `'validateRule'` (nothing implemented yet). Commit e2e6fc4.
GREEN: same tests pass (TimeBlocksTest 6, RuleDraftTest 5, TimeTriggerSchedulerTest 4, including the brief's overnight window and trigger-minute tests).
Full suite: `.\gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, 91 tests, 0 failures, no compiler warnings.

## Self-review
- All new source is ASCII (a stray literal bullet in the editor was caught and replaced with `•`).
- Rule summary is generic ("Arrive at place Home -> Switch Tailscale on"), built from block labels and param values, so new blocks need no UI change.
- Rules referencing an unregistered block show "Uses a block that is no longer available" and cannot be opened for editing.
- A deleted place referenced by a rule shows "(deleted place)" in the summary; the editor then treats the PLACE param as unselected only if the id is non-numeric, so such a rule still validates (the pure validator only checks the id parses). Minor gap.
- Commit trailer uses `Claude Opus 5.5` as the implementer rules specify.
- No UI tests (no device, R2); time pickers, dropdowns and nav were only compile-checked.

## Pending device checks
1. Bottom nav shows Routines | Water | Log; app starts on Routines; no double top/bottom inset gap on any tab or sub-screen (edge-to-edge).
2. Back: Places -> Routines; place editor -> Places list; Water settings -> Water; Water/Log -> Routines; Routines -> exits. Rotation keeps tab and a half-filled rule draft.
3. Widget tap opens the Water tab (cold start and while the app is already open).
4. Create "Arrive Home -> Tailscale on": Save disabled until name, trigger, action and params are filled; the missing list updates; the saved row shows the summary; the switch disables it; delete asks to confirm.
5. Time rule: create one 2 minutes ahead, confirm it fires once (log entry), re-arms for the next day, and disabling/deleting it stops it (`adb shell dumpsys alarm | grep routines`). Check behaviour with exact-alarm permission denied (inexact fallback).
6. Reboot / app update re-arms time rules (BootReceiver).
7. Log screen: newest first, green/red dots, relative times, Clear log confirm.

## Fix round 1
Changes:
- RuleDraft.kt: literal U+2192 replaced by the `\u2192` escape. Check (python scan of every file under app/src for bytes > 127, since this shell's grep has no -P): before = `RuleDraft.kt 63` / `files-with-bytes>127 lines: 1`; after = `files-with-bytes>127 lines: 0`.
- `TimeTriggerScheduler.rearmAll` now arms each rule in its own try/catch (CancellationException rethrown), logs failures and returns false if any failed. New `rearmAllSafely` never throws; the editor Save, the Rules enable toggle and delete use it and show the snackbar "Saved, but the time alarm couldn't be set" (host hoisted in MainActivity's Scaffold; rule stays saved).
- `validateRule(draft, existingPlaceIds)`: a PLACE param that is missing or points at a deleted place gives "<block>: Pick a place". Editor passes the live place ids.
- Save button disabled while the save runs (`saving`), re-enabled on validation failure.
- Tests: `onlyRuleId runs just that rule` (RuleEngineTest; this one compiled and passed before the fix because the parameter already existed), `place that no longer exists is reported` (RuleDraftTest).
RED (commit before fixes): `.\gradlew.bat testDebugUnitTest --tests "*RuleDraftTest*" --tests "*RuleEngineTest*"` -> `compileDebugUnitTestKotlin FAILED ... Too many arguments for 'fun validateRule(draft: RuleDraft)'`.
GREEN: same command -> BUILD SUCCESSFUL. Full: `.\gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, 93 tests, 0 failures, no warnings.
