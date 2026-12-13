You are implementing Task 8: Water screen — for "Routines", a personal Android app (Kotlin, Jetpack Compose, Material 3). This is the screen the user will look at most: "1.2 L / 2.5 L" with a bottle that fills up as they drink, like health apps do, plus quick buttons to log 250 ml / 500 ml.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–7, merged) — read the files for exact names
- `water/WaterRepository.kt`: `logDrink(ml)`, `todayTotalMl(): Flow<Int>`, `todayDrinks(): Flow<List<DrinkEntity>>` (both roll over at midnight), `undo(id)`. Available as `container.waterRepository`.
- `data/Settings.kt`: `goalMl`, `quickAmountsMl: Flow<List<Int>>`, `windowStart`/`windowEnd: Flow<LocalTime>`, `waterPlaceIds: Flow<Set<Long>>`, and their setters.
- `water/WaterReminders.kt`: `fireNow(context)` (debug helper) and `scheduleNext(context)`.
- The places list comes from the place DAO (see `ui/places/PlacesScreen.kt` for how it's read).
- `MainActivity` currently shows `PlacesScreen` directly (navigation arrives in Task 10).

## Controller rulings for this task
- **Temporary navigation (R18):** until Task 10, `MainActivity` shows `WaterScreen` as the start screen. A top-bar action opens Places and a settings icon opens Water settings. Use a simple `rememberSaveable` screen enum, not a navigation library; Task 10 replaces it with a bottom nav.
- **R15:** the settings window start/end pickers allow **whole hours only** (09:00, 10:00, …). End must be after start. Show an inline error and don't save otherwise.
- **Debug button:** the "Fire reminder now" button appears only when `BuildConfig.DEBUG`. It calls `WaterReminders.fireNow(context)`.
- After changing the window or the water places, call `WaterReminders.scheduleNext(context)`, so the next alarm respects the new settings.
- **Goal input:** whole ml, 500–6000. **Quick amounts:** 50–2000 ml each, 1–6 amounts, no duplicates, kept sorted.
- **Bottle:** draw it with Compose `Canvas`: an outline, then a clipped fill whose level animates (`animateFloatAsState`), plus a subtle animated sine-wave surface (`rememberInfiniteTransition`). Use theme colours (`MaterialTheme.colorScheme.primary` for the water). Keep `BottleView(fraction, modifier)` free of app state so Task 9 and screenshots can reuse it. Respect the system's reduced-motion setting by skipping the wave when animations are disabled (check `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
- **Swipe-to-undo:** use `SwipeToDismissBox` on each log row, and call `undo(id)`.
- A `WaterViewModel` exposes one `StateFlow<WaterUiState>` (total, goal, quick amounts, drinks), built with `combine`. Use a simple `ViewModelProvider.Factory` from the container; no DI library.
- The pure helpers `fillFraction` and `formatLitres` live in `ui/water/WaterProgress.kt` (no Compose imports), so the brief's JVM tests are plain unit tests. Add one test case beyond the brief: `formatLitres(2500) == "2.5 L"`.
- No device install this task (R2). List visual checks for the device session in your report.
