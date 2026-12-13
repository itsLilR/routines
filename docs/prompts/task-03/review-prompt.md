Review Task 3: Storage (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-03/dispatch.md
- Implementer report: {REPORT}
- Diff (base 4c80753, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Package `dev.lilrajoo.routines`; minSdk 34, targetSdk/compileSdk 36.
- Water defaults: goal 2500 ml, quick amounts 250 ml and 500 ml, window 09:00–22:00.
- No network use; all data on device.
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Names and signatures must match the brief's Interfaces block exactly (Tasks 4–10 use them).

## Task-specific risks to judge
- Does `AppContainer`'s rule loader really skip (and log) a rule whose blocks can't be created, including a ClassCastException from a wrong factory type, without failing other rules?
- Are DataStore reads robust to a missing or corrupt JSON value (defaults returned, no crash)?
