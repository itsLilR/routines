Review Task 8: Water screen (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-08/dispatch.md
- Implementer report: {REPORT}
- Diff (base 6ff7b4b, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Header format `"1.2 L / 2.5 L"`; `formatLitres`: 1250 → "1.25 L", 1200 → "1.2 L", 0 → "0 L", 2500 → "2.5 L".
- Defaults: goal 2.5 L, quick amounts 250 ml and 500 ml, window 09:00–22:00 (whole hours only, end after start).
- The debug "Fire reminder now" button appears only in debug builds.
- Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- Swipe-to-undo via LaunchedEffect on dismiss state: can it undo the wrong row (list keys / recomposition after the list shrinks), or undo twice?
- Do settings changes to window / water places reschedule the alarm?
- Validators: are inputs that fail validation really not saved?
- The report mentions a deprecation warning from `confirmValueChange`: is the build output pristine now?
- Is `BottleView` free of app state and is the wave skipped when animator scale is 0?
