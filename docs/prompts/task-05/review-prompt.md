Review Task 5: Tailscale action (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-05/dispatch.md
- Implementer report: {REPORT}
- Diff (base c7a1fb9, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Tailscale package `com.tailscale.ipn`; receiver component `com.tailscale.ipn/.IPNReceiver` (class `com.tailscale.ipn.IPNReceiver`).
- Block ids `action.tailscale` (param `state` = `on`|`off`), `action.notify` (params `title`, `text`).
- Manifest `<queries><package android:name="com.tailscale.ipn"/></queries>`.
- No network use beyond osmdroid tiles. Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- Review Focus 4: Tailscale missing or broadcast throwing → `ok=false`, never a crash, failure notification posted (when permitted). Is an unknown/missing `state` value handled?
- Is the broadcast explicit (component set), so it reaches Tailscale's non-exported-to-implicit receiver on Android 14+?
- PendingIntents use FLAG_IMMUTABLE; notification posting is guarded for missing POST_NOTIFICATIONS.
