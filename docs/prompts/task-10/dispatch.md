You are implementing Task 10: Rule editor, log, navigation — for "Routines", a personal Android app (Kotlin, Jetpack Compose, Material 3). This is where the app becomes "modular/expandable" in the user's words: they build their own rules (e.g. "Arrive Home → Tailscale on") by picking a trigger, optional conditions and actions from whatever blocks are registered, without code changes.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules (note the new "Source files" section): {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–9, merged) — read the files for exact names
- `engine/`: `Blocks.kt` (`Event.TimeTick(time: LocalTime)`, blocks with `id`/`config`), `BlockRegistry.kt` (`specs(kind)`, `create`, `BlockSpec`, `ParamSpec(key, label, type, choices)`, `ParamType { PLACE, TIME, TEXT, CHOICE }`), `RuleEngine.dispatch(event, ctx)`, `AndroidBlockContext(context, settings)`.
- Registered blocks: `trigger.arrive_place`, `trigger.leave_place`, `condition.in_place`, `action.tailscale`, `action.notify`. Find where `AppContainer` registers them and register the time blocks the same way.
- `data/`: `RuleEntity`, `ruleToEntity`/`toRule`, rule DAO, `LogEntity` + log DAO (check for a Flow query; add `observeRecent(limit)` if missing).
- `MainActivity` has a temporary `rememberSaveable` screen switch (Water start; Places + Water settings via the top bar), per ruling R18. **Replace it** with a bottom nav: **Routines | Water | Log**. Places opens from the Routines tab's top bar, and Water settings from the Water tab's top bar. Handle system back properly: from a sub-screen back to its tab; from a non-start tab back to Routines; otherwise exit. Honour the widget's launch extra `"tab" = "water"`.
- `places/BootReceiver.kt` already re-arms geofences, water and the widget midnight refresh. Re-arm time triggers there too, and from `RoutinesApp.onCreate`, guarded in the same style.

## Controller rulings for this task
- **Navigation:** use Navigation Compose (`androidx.navigation:navigation-compose`, add it to the catalog) with a sealed route set. A plain state switch is also fine if back handling is correct. Your call; say which in the report.
- **TimeTriggerScheduler:** one alarm per enabled rule whose trigger is `trigger.time`. PendingIntent request code = `10_000 + ruleId.toInt()`, with the rule id in an extra. On fire, dispatch `Event.TimeTick(configured time)` to the engine with `AndroidBlockContext`, then re-arm that rule for the next day. Use exact alarms when `canScheduleExactAlarms()`, otherwise `setAndAllowWhileIdle`. Re-arm all after every rule save, delete or enable toggle, and cancel the alarms of deleted or disabled rules. Put "next occurrence of HH:mm after now" in a pure function with a JVM test (before today's time → today; equal or after → tomorrow).
- **TimeTrigger matching:** `matches(TimeTick(t))` is true when `t` has the same hour and minute as the config. Store the config `time` as `"HH:mm"`.
- **TimeWindowCondition:** `start`/`end` as `"HH:mm"`, inclusive start and exclusive end. Overnight windows wrap (the brief's test). `start == end` means always.
- **Editor validation:** a rule needs a name, exactly one trigger, at least one action, and every required param filled (PLACE needs a place selected; TIME a time; CHOICE one of its choices; TEXT non-blank). Disable Save and show what's missing. Extract this into a pure `validateRule(draft): List<String>` with JVM tests.
- **Log screen:** newest first, the 200 most recent, each row with a green or red dot, the title, the message and a relative time. Add a "Clear log" action behind a confirm dialog.
- **Routines list:** rule name, a one-line summary (e.g. "Arrive Home → Tailscale on"), an enable switch, and delete by swipe or menu with a confirm dialog.
- **Icons:** add `androidx.compose.material:material-icons-core` (not extended) for the nav bar and top-bar icons, replacing the text buttons from Task 8.
- No device install this task (R2). List the UI checks for the device session.
