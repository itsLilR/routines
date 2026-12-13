### Spec Compliance
- ✅ Spec compliant. Header "1.2 L / 2.5 L" (WaterScreen.kt:62), helpers and signatures match the Interfaces block (WaterProgress.kt:4-13), `BottleView(fraction, modifier)` is state-free, quick buttons `+N ml`, swipe-to-undo, settings with goal / quick amounts / whole-hour window / places, debug-only button (`BuildConfig.DEBUG`, WaterSettingsScreen.kt:57), both commits carry the required trailer, RED commit precedes GREEN.
- ⚠️ Cannot verify from diff: build output is warning-free (report claims it; diff shows no `confirmValueChange` use, so the deprecation is avoided, but no build log is attached); on-device behaviour (bottle fill, wave, animator-scale 0, swipe feel); `WaterReminders.scheduleNext`/`fireNow` signatures (called from a coroutine, assumed suspend-compatible; compiled per report).

### Strengths
- Pure helpers have no Compose imports; BigDecimal-based `formatLitres` handles 1250/1200/0/2500 correctly. Validators are extracted as pure functions and unit-tested, including boundaries.
- `BottleView` reads `level` and `phase` only inside the Canvas draw lambda, so animation causes redraws, not recompositions. It uses only theme colours and the system animator scale. Wave amplitude is 0 when scale is 0.
- ViewModel is a single `combine` StateFlow with `WhileSubscribed(5_000)`; `undo`/`log` run in `viewModelScope`.
- Rows are keyed by `drink.id`, so swipe state follows the row, not the index.

### Issues
#### Critical (Must Fix)
None.

#### Important (Should Fix)
None.

#### Minor (Nice to Have)
1. WaterScreen.kt:106-109 (swipe-to-undo). Judged against the stated risks: wrong row is not possible (state is keyed by id via `items(key = it.id)`), and double undo is not possible in normal flow (the effect re-runs only when `currentValue` changes, and the row leaves the list after the delete). Residual: if `undo` fails or is slow, the row stays swiped off-screen with no reset path. Fix: add a `LaunchedEffect`/`else` branch calling `dismissState.reset()` if the id is still present after the call, or just accept it. Also `undo(id)` should be idempotent (delete by id), which holds as far as the diff shows.
2. WaterSettingsScreen.kt:~148-153 (`apply`). The window start and end are two separate DataStore writes followed by `scheduleNext`, launched in `rememberCoroutineScope`. Leaving the screen mid-flight cancels the scope, which could leave only the start written, or skip rescheduling. A reader between the writes sees a transient window. Fix: launch on `viewModelScope`/application scope, or write both in one `edit` transaction if Settings offers one.
3. Reschedule requirement is met for window and place changes (WaterSettingsScreen.kt:~152, ~219), but goal and quick-amount changes correctly do not reschedule. Stale place ids for deleted places remain in `waterPlaceIds`; if all remaining selected ids are stale, reminders may be gated everywhere. Prune ids not in `places` or note for Task 10.
4. BottleView.kt:34-36. `animationsEnabled` is read once per `remember(context)`, so toggling animator scale while the app is open is not picked up until recreation. Also the infinite transition keeps running with amplitude 0. Acceptable; no accessibility semantics (contentDescription such as "1.2 of 2.5 litres") on the bottle.
5. WaterScreen.kt:~88. `state.drinks.sortedByDescending` is recomputed on every recomposition; wrap in `remember(state.drinks)` or sort in the ViewModel. `WaterUiState()` default has empty quick amounts, so buttons pop in after the first emission.
6. MainActivity.kt: back from Places while editing a place discards the editor (already disclosed, temporary until Task 10).

### Assessment
**Task quality:** Approved
**Reasoning:** Requirements and interface names are met, validators block saving invalid input, rescheduling happens on window and place changes, swipe-undo is keyed correctly, and BottleView is stateless and honours animator scale 0. Remaining items are minor robustness polish; confirm the clean build log and device checks in the device session.
