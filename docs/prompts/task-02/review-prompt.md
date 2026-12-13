Review Task 2: Rule engine core (Routines Android app).

Follow the shared reviewer rules: {RULES}

- Brief: {BRIEF}
- Implementer report: {REPORT}
- Diff (base f10ec5e, head 547ed3c): {DIFF}
- Write your review to: {REVIEW_OUT}

## Controller notes given to the implementer (part of the requirements)
- `BlockContext.android` nullable; `RuleEngine` free of Android imports apart from that type.
- Rules evaluated in list order; a rule runs when enabled, trigger matches, all conditions met; actions sequential; each result or caught exception → `ActionResult(false, e.message ?: "error")` passed to `log(rule.name, result)`; `CancellationException` rethrown.
- `BlockRegistry.create` unknown id → `IllegalArgumentException("Unknown block: <id>")`; duplicate `register` throws; one test each.
- Types in `engine/Blocks.kt`; `BlockSpec`, `Kind`, `ParamSpec`, `ParamType` in `engine/BlockRegistry.kt`. Enums exactly `Kind { TRIGGER, CONDITION, ACTION }`, `ParamType { PLACE, TIME, TEXT, CHOICE }`.

## Global constraints binding this task
- Package `dev.lilrajoo.routines`.
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Names and signatures must match the brief's Interfaces block exactly.

## Task-specific risk to judge
The implementer notes that exceptions thrown by `Condition.isMet` are not caught. Decide whether that is a defect given how `RuleEngine.dispatch` will be called from Android broadcast receivers in later tasks (one throwing rule must not stop other rules being evaluated).
