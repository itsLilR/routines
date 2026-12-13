Review Task 7: Water reminders and live notification (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-07/dispatch.md
- Implementer report: {REPORT}
- Diff (base f590f39, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Notification **Drank** always logs **250 ml**. Notification channel `water`, notification id `1001`.
- Water defaults: goal 2500 ml, window 09:00–22:00, min gap 25 min. One reminder per hour at a random minute; ignored reminder → next hour.
- Reminders only run inside chosen places (empty set = everywhere).
- No network use. Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- Review Focus 5: DrankReceiver cancels notification 1001 **before** writing, so one tap never logs twice; two separate logs in the same minute both count.
- Review Focus 2: alarm re-armed on boot and package replace; rescheduling replaces (not duplicates) the alarm.
- Review Focus 1: today's total resets at local midnight.
- After a reminder fires (posted or gated out), `lastWaterEventMillis` = now and the next alarm is scheduled — so a reminder never re-fires in the same hour.
- Receivers never crash (goAsync finished in finally; scheduler exceptions caught); debug FIRE_REMINDER receiver exists only in the debug manifest.
- The reflective `setRequestPromotedOngoing` call: is it safely guarded (no crash on any API level, no exception escaping)?
- The implementer notes no JVM tests for receivers/alarm logic. Judge whether any non-Android decision logic in them (gating, "today" boundaries, what time to schedule) is untested and should be extracted and tested.
