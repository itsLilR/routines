Review Task 6: Water scheduling algorithm (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its "Controller clarifications of the rule" are part of the requirements): docs/prompts/task-06/dispatch.md
- Implementer report: {REPORT}
- Diff (base 08e80de, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Water defaults: window 09:00–22:00, min gap 25 min.
- Spec (user's words): one reminder per clock hour at a random minute, at least 25 min after the last drink or reminder; a missed reminder waits for the next hour block.
- Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- Trace the algorithm by hand for each brief test case; do range-assertion tests actually prove the bound (e.g. do they check both ends)?
- Can it ever return a time before `now`, inside `[windowEnd, next windowStart)`, or loop forever?
- Is randomness only from the passed `Random` (deterministic in tests)?
