Review Task 11: First-run setup and health check (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-11/dispatch.md
- Implementer report: {REPORT}
- Diff (base 6a566f7, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Items in order: notifications, fine location, background location, exact alarms, battery (all required), ColorOS auto-start (recommended, manual tick).
- Background location can only be requested after fine location; user told to choose "Allow all the time".
- Re-arm geofences, water reminder, widget midnight refresh and time triggers when permissions become all-ok.
- Sources ASCII-only (controller verified no bytes > 127 in app/src). Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- Does the snapshot refresh on ON_RESUME, and does the all-ok transition re-arm exactly once per transition (not on every recomposition / resume)?
- Every startActivity guarded with an app-details fallback; no crash if a Settings screen is missing on ColorOS.
- Can the user get stuck (e.g. background-location button never enabled, setup shown forever)?
- `setupComplete`/`colorOsAutostartConfirmed` persisted; health card appears only while a required item is missing.
