You are implementing Task 9: Resizable widget — for "Routines", a personal Android app (Kotlin, Jetpack Glance). The user asked for a home-screen widget they can resize on their OPPO (ColorOS) launcher and log water from directly: small = progress + one button, bigger = a filling bottle and more buttons.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–8, merged) — read the files for exact names
- `water/WaterRepository.kt`: `logDrink(ml)`, `todayTotalMl()`, `todayDrinks()`. Its constructor has a single `onChanged: suspend () -> Unit` hook that `AppContainer` wires to `WaterReminders.scheduleNext(context)`. Extend that same hook to also run `WaterWidget().updateAll(context)`. Keep reschedule first, and make sure a widget-update failure can't stop the reschedule (or the reverse).
- `ui/water/WaterProgress.kt`: `fillFraction(totalMl, goalMl)`, `formatLitres(ml)`.
- `data/Settings.kt`: `goalMl`, `quickAmountsMl`.
- `MainActivity` opens on the Water screen (temporary navigation until Task 10). Task 10 will add the bottom nav. For now, the widget's tap opens `MainActivity` with extra `"tab" = "water"`. MainActivity can ignore it until Task 10 reads it.

## Controller rulings for this task
- If Glance isn't in the version catalog, add `androidx.glance:glance-appwidget` (latest stable that works with compileSdk 36) and `glance-material3`.
- **Bottle images (R19):** Glance can't draw a Canvas. Generate 11 vector drawables `res/drawable/widget_bottle_0.xml` … `widget_bottle_10.xml` (0%, 10%, …, 100% fill) with the same bottle outline shape. Write a small Kotlin or PowerShell generator in `scripts/` and commit it with the output, so the shapes are reproducible. `bottleLevel(fraction): Int` = `round(fraction * 10)` clamped to 0..10, as a pure function with a JVM test (0f→0, 0.48f→5, 0.04f→0, 1.2f→10).
- **Last drink time (large size):** "last 10:42" uses the latest drink's time from `todayDrinks()`, formatted HH:mm. If there are no drinks today, show "no drinks yet".
- `LogDrinkAction` is an `ActionCallback` reading `ActionParameters.Key<Int>("ml")`. It calls `container.waterRepository.logDrink(ml)`, which already triggers reschedule and widget refresh through the hook. Catch and log exceptions. Never crash.
- Widget state is read from the repository and settings at `provideGlance` time (`.first()` on the flows). No separate widget state store.
- Name the receiver `WaterWidgetReceiver`, register it in the manifest with `water_widget_info.xml`, and give the widget the label "Water".
- Step 2 (device check on the ColorOS launcher) is pending (R2). List it in your report.
- Add one more JVM test: the size bucket chosen for a given `DpSize` (extract `fun sizeBucket(size: DpSize): Bucket` → SMALL / MEDIUM / LARGE using the brief's breakpoints).
