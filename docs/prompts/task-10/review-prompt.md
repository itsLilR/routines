Review Task 10: Rule editor, log, navigation (Routines Android app).

Follow the shared reviewer rules: {RULES}
- Brief: {BRIEF}
- Implementer dispatch (its controller rulings are part of the requirements): docs/prompts/task-10/dispatch.md
- Additional ruling after the report (R23): `RuleEngine.dispatch` gains optional `onlyRuleId: Long? = null`, so a time alarm runs only its own rule. Default behaviour is unchanged. A plain state switch instead of Navigation Compose is allowed by the dispatch.
- Implementer report: {REPORT}
- Diff (base a668c77, head {HEAD}): {DIFF}
- Write your review to: {REVIEW_OUT}

## Global constraints binding this task
- Bottom nav: Routines | Water | Log; Places reachable from Routines; widget extra `tab=water` honoured.
- Block ids `trigger.time` (param `time`, "HH:mm"), `condition.time_window` (params `start`, `end`); overnight windows wrap; start inclusive, end exclusive; start == end means always.
- Time alarms: request code `10_000 + ruleId`; exact when allowed, else `setAndAllowWhileIdle`; re-armed after save/delete/toggle, on boot and app start; deleted/disabled rules' alarms cancelled.
- Source files ASCII only. Every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task-specific risks to judge
- With `onlyRuleId`, are the existing callers (geofence receiver) unaffected, and does a time alarm for a now-disabled or deleted rule do nothing?
- Does saving an edited rule cancel the old alarm when its trigger changes from time to something else?
- System back behaviour as specified (sub-screen → tab; non-start tab → Routines; else exit).
- `validateRule` coverage vs the dispatch's list (name, one trigger, ≥1 action, every param type filled).
- Editor state: can an unsaved rule be lost on rotation, or a stale draft be saved over a newer one?
