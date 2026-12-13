You are implementing Task 2: Rule engine core — for "Routines", a personal Android automation app (Kotlin). This is the pure-Kotlin heart of the app: later tasks plug triggers, conditions and actions into it, so the names and signatures in the brief's Interfaces block must match exactly.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Task 1, merged)
- Single module `:app`, package `dev.lilrajoo.routines`, Compose app that shows "Routines". `app/src/test/java/dev/lilrajoo/routines/` exists (empty, `.gitkeep`).
- Dependencies come from `gradle/libs.versions.toml`. JUnit 4 and kotlinx-coroutines-test should already be in the catalog; if either is missing, add it there.

## Controller notes on the brief
- `BlockContext.android` is nullable so tests can pass `null`; keep `RuleEngine` free of Android imports apart from that type reference.
- `RuleEngine.dispatch` evaluates rules in list order; a rule runs when it is enabled, its trigger matches, and every condition is met; actions run sequentially in order; each action's result (or caught exception → `ActionResult(false, e.message ?: "error")`) is passed to `log(rule.name, result)`. Do not catch `CancellationException` — rethrow it.
- `BlockRegistry.create` with an unknown id throws `IllegalArgumentException("Unknown block: <id>")`. `register` with a duplicate id throws too. Add one test for each (they are cheap and later tasks rely on the behaviour).
- Put the Event/Trigger/Condition/Action/ActionResult/BlockContext/Rule types in `engine/Blocks.kt` as the plan's file structure says; `BlockSpec`, `Kind`, `ParamSpec`, `ParamType` go in `engine/BlockRegistry.kt`.

Use the `Kind`/`ParamType` enums exactly as named: `Kind { TRIGGER, CONDITION, ACTION }`, `ParamType { PLACE, TIME, TEXT, CHOICE }`.
