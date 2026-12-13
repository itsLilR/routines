Review Task 9: Resizable widget (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-09/dispatch.md
- Implementer report: {REPORT}
- Diff (base 70ee835, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Sizes: small = progress + `+250`; medium = small bottle + progress + `+250` `+500`; large = bigger bottle + progress + all quick amounts + "last HH:mm".
- `SizeMode.Responsive` with SMALL 57×57dp, MEDIUM 130×130dp, LARGE 250×130dp; widget info `resizeMode="horizontal|vertical"`, min 57dp, target cells 2.
- A widget tap logs through `WaterRepository.logDrink`, so it resets the 25-minute rule; tapping the background opens the app.
- Defaults: goal 2.5 L, quick amounts 250 / 500 ml. Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- `LogDrinkAction`: missing/invalid `ml` parameter, exceptions → logged, never crash.
- The onChanged hook: reschedule and widget refresh independent; no cancellation swallowed.
- Generated drawables: is the generator script deterministic and does the output match what's committed? Are the 11 levels visually monotonic (fill height increases with index)?
- Any blocking work on the main thread in `provideGlance`?
