You are implementing Task 6: Water scheduling algorithm — for "Routines", a personal Android app (Kotlin). This is one pure function that decides when the next "drink water" reminder fires. The user described the behaviour themselves, so the brief's test cases (including "drink at 09:50 → reminder in 10:15..10:59") are the user's own words turned into tests. Get them exactly right.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## Context
- The function is pure Kotlin (`java.time` + `kotlin.random.Random`), with no Android imports, in `app/src/main/java/dev/lilrajoo/routines/water/WaterScheduler.kt`. Task 7 calls it from an alarm receiver after every drink and every reminder.
- Nothing else in the app changes in this task.

## Controller clarifications of the rule (they resolve ambiguity in the brief; apply them)
- "Block" = one clock hour `[HH:00, HH+1:00)` in the given zone.
- If `lastEvent` is null, or falls before the start of the current hour, the target block is the current hour. Otherwise (it's in the current hour, or somehow in the future), the target block is the hour after `lastEvent`'s hour.
- earliest = max(block start, lastEvent + minGap, now); latest = block end (exclusive). Pick uniformly at second granularity in [earliest, latest) using the passed `random`, and return with seconds/nanos truncated to whole seconds.
- A block is allowed only if its start is ≥ `windowStart` and < `windowEnd` (on that date). The window never spans midnight (validate: if `windowStart >= windowEnd`, throw `IllegalArgumentException`).
- If the block isn't allowed, or earliest ≥ latest, move to the next block. If the next block would start at or after `windowEnd`, jump to `windowStart` on the next day. Bound the search (e.g. 48 blocks), so bad input can never loop forever.
- Daylight-saving transitions: work in `ZonedDateTime` in `now`'s zone. The tests use `Asia/Kolkata` (no DST), so don't over-engineer this. Just never return a time before `now`.
- Add one more test beyond the brief: `windowStart after windowEnd throws`.
