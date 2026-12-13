# Task 8 report: Water screen

## Implemented
- ui/water/WaterProgress.kt: fillFraction, formatLitres (pure), plus input validators parseGoal, addQuickAmount, isValidWindow.
- ui/water/BottleView.kt: Canvas outline, clipped fill animated with animateFloatAsState, sine wave via rememberInfiniteTransition; wave amplitude 0 when ANIMATOR_DURATION_SCALE == 0. No app state.
- ui/water/WaterViewModel.kt: WaterUiState + one StateFlow built with combine; ViewModelProvider.Factory from the container.
- ui/water/WaterScreen.kt: header "1.2 L / 2.5 L", bottle, +N ml buttons, today's log with SwipeToDismissBox (end-to-start) calling undo(id).
- ui/water/WaterSettingsScreen.kt: goal (500-6000), quick amounts (50-2000, 1-6, no dupes, sorted), whole-hour window pickers (end > start, inline error, not saved otherwise), water places checkboxes, debug-only "Fire reminder now". scheduleNext called after window and place changes.
- MainActivity: rememberSaveable Screen enum (Water/Places/WaterSettings), back returns to Water.
- Tests: WaterProgressTest (brief cases + 2.5 L), WaterInputTest (validators).

## TDD
RED: `gradlew testDebugUnitTest --tests "*WaterProgressTest*"` -> compileDebugUnitTestKotlin FAILED, "Unresolved reference 'fillFraction'/'formatLitres'" (helpers absent). Committed.
GREEN: same command -> BUILD SUCCESSFUL.
Full: `gradlew testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, no warnings, 0 failures.

## Notes / concerns
- No icons dependency in the project, so the top-bar actions are text buttons ("Places", "Settings") rather than icons; avoided adding material-icons-extended.
- Swipe-undo uses LaunchedEffect on currentValue, because confirmValueChange is deprecated in this Compose version.
- System back from the Places screen returns to Water even while editing a place (temporary nav, replaced in Task 10).
- Bottle 100% = water reaches the shoulder (top of body), not the neck.

## Pending device checks
- Install; tap +500 ml: header and bottle level update, wave moves gently.
- Swipe a log row left: row disappears, total drops.
- With animations off in developer options (animator scale 0): no wave.
- Settings: end <= start shows error and does not save; changing window/places reschedules (logcat "Next water reminder at").
- Debug build: "Fire reminder now" posts the notification.
