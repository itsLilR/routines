You are implementing Task 5: Tailscale action — for "Routines", a personal Android automation app (Kotlin). This is the user's headline use case: "Tailscale on when I arrive home, off when I leave". The action is a rule-engine block that sends Tailscale's connect/disconnect broadcast, and it must fail safely.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–4, merged)
- `engine/Blocks.kt`: `Action { val id: String; val config: Map<String,String>; suspend fun run(ctx: BlockContext): ActionResult }`, `ActionResult(ok, message)`, `BlockContext.android: Context?`.
- `engine/BlockRegistry.kt`: `BlockSpec(id, kind, label, params)`, `ParamSpec(key, label, type)`, `ParamType.CHOICE`, `ParamType.TEXT`.
- `AppContainer` registers blocks (see how Task 4 registered the place blocks and follow the same pattern).
- `engine/AndroidBlockContext` is the real context used by receivers.

## Controller rulings for this task
- **R3 / R2:** Step 1 (verifying the action names on the phone) is pending. Use `CONNECT = "com.tailscale.ipn.CONNECT_VPN"` and `DISCONNECT = "com.tailscale.ipn.DISCONNECT_VPN"` as `const val`s (not `var`). They will be verified in the device session. Step 6 is pending too. List both in your report with the exact adb commands from the brief.
- `TailscaleController` is an interface, so the tests use a fake. `AndroidTailscaleController(context)` checks `isInstalled()` with `packageManager.getPackageInfo(PACKAGE, 0)` (catch `NameNotFoundException`). It sends an explicit broadcast with `setClassName(PACKAGE, RECEIVER)`.
- The failure notification ("Tailscale couldn't be switched — tap to open") needs a notification channel. Create channel id `alerts` ("Alerts") in one small helper that Task 7 can reuse; Task 7 will add its own `water` channel. If `POST_NOTIFICATIONS` isn't granted, skip posting silently; the Log entry still records the failure. If Tailscale isn't installed, the notification's tap opens the Play Store page `market://details?id=com.tailscale.ipn`. Otherwise the tap uses `getLaunchIntentForPackage`.
- Notification posting must go through an interface (e.g. `FailureNotifier`) so `TailscaleActionTest` can assert "notifier called on failure, not on success" without Android.
- `action.notify` (NotifyAction) posts a plain notification on the `alerts` channel with the rule's `title`/`text`. Give it one JVM test through the same notifier interface.
- Param specs: `action.tailscale` has `ParamSpec("state", "Tailscale", ParamType.CHOICE)` with values `on`/`off`. Encode the choices however `ParamSpec` allows. If it can't carry choices, add an optional `choices: List<String> = emptyList()` field to `ParamSpec`. Defaulting it keeps the existing callers compiling.
