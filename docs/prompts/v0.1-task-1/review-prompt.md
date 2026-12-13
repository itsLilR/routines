Review v0.1 Task 1: big-button water notification, live card option, pop-up channel (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are requirements): docs/prompts/v0.1-task-1/dispatch.md
- Implementer report: {REPORT}
- Diff (base ed67500): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Button text exactly `Drank 250 ml`; it logs 250 ml via the existing DrankReceiver (same PendingIntent, request code 1).
- Title `Drink water`; body `<total> of <goal> today`; no progress bar.
- Channel `water_alerts`, "Water reminders", IMPORTANCE_HIGH; old `water` channel deleted.
- Both modes: VISIBILITY_PUBLIC, CATEGORY_REMINDER, ongoing, small icon `ic_stat_water`.
- Live card off by default; LIVE_CARD only when enabled AND canPostPromoted; any reflection failure means false.
- ASCII-only sources; commit trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- RemoteViews: only RemoteViews-supported views and attributes; will it inflate at runtime (a bad layout crashes in the system UI, not in tests)?
- Is the button visible in the collapsed view on the lock screen, not only when expanded?
- Light/dark readability of the custom layout.
- Does `readSnapshot` calling `ensureWater` (and deleting the old channel) have side effects at a bad time?
- The settings text duplication noted in the report.
