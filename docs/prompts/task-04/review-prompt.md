Review Task 4: Places and geofencing (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings R6, R9, R10, R2 are part of the requirements): docs/prompts/task-04/dispatch.md
- Additional rulings after the first report: R11 ACCESS_NETWORK_STATE allowed for osmdroid; R12 `GeofenceManager(context, placeDao, settings)` prunes stale inside-state in `registerAll()` via pure `pruneInside(inside, existing)` (no events emitted).
- Implementer report: {REPORT}
- Diff (base a61e0cb, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Package `dev.lilrajoo.routines`; minSdk 34, targetSdk/compileSdk 36.
- Network: only osmdroid OpenStreetMap tiles (INTERNET + ACCESS_NETWORK_STATE). No other network use.
- Geofence request ids `"$placeId:$areaId"`; radius slider 100–1000 m, default 150 m.
- Block ids `trigger.arrive_place`, `trigger.leave_place`, `condition.in_place` (param `placeId`).
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Names/signatures match the brief's Interfaces block (Tasks 5, 7, 10 use them).

## Task-specific risks to judge
- Review Focus 3 (from the plan): moving between two areas of one place must not fire Leave+Arrive; only first entry and last exit count. Check both the pure tracker and how the receiver applies it (state read → update → save → dispatch) — is there a race if two transitions arrive together?
- Review Focus 2: geofences re-registered on BOOT_COMPLETED and MY_PACKAGE_REPLACED, and after every place edit.
- `goAsync()` always finished; receiver never crashes on malformed request ids or missing permission.
