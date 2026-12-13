# Task 5 report: Tailscale action

## Implemented
- tailscale/TailscaleController.kt: TailscaleController interface, TailscaleIntents (const CONNECT/DISCONNECT per R3), AndroidTailscaleController (getPackageInfo check; explicit broadcast via setClassName).
- notifications/AlertNotifier.kt: AlertNotifier interface (notify, tailscaleFailed), NotificationChannels.ensureAlerts (channel `alerts`, reusable by Task 7), AndroidAlertNotifier (skips silently without POST_NOTIFICATIONS; tap = launch intent, or market://details?id=com.tailscale.ipn if not installed).
- engine/blocks/TailscaleAction.kt (+ registerTailscaleBlocks), engine/blocks/NotifyAction.kt (+ registerNotifyBlock).
- ParamSpec gained `choices: List<String> = emptyList()`; action.tailscale uses ["on","off"].
- Manifest: <queries> for com.tailscale.ipn, POST_NOTIFICATIONS permission. AppContainer registers both blocks.
- Failure paths (not installed, isInstalled/setConnected throws) return ok=false, call notifier, never crash; CancellationException rethrown.

## TDD
RED: `.\gradlew.bat testDebugUnitTest --tests "*TailscaleActionTest*"` -> compileDebugUnitTestKotlin FAILED, Unresolved reference 'TailscaleController', 'AlertNotifier', 'registerTailscaleBlocks', 'registerNotifyBlock' (expected: production code absent). Committed separately.
GREEN: TailscaleActionTest 5 tests, 0 failures.
Full: `.\gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, no warnings.

## Pending device checks
- Step 1: `adb shell dumpsys package com.tailscale.ipn | findstr /i "IPNReceiver CONNECT"`; confirm CONNECT/DISCONNECT strings (currently com.tailscale.ipn.CONNECT_VPN / DISCONNECT_VPN). Then `adb shell am broadcast -n com.tailscale.ipn/.IPNReceiver -a <CONNECT action>`, verify Tailscale connects; same for disconnect.
- Step 6: create rules "Arrive Home -> Tailscale on", "Leave Home -> Tailscale off"; trigger by editing the area onto/off your position; Tailscale toggles and Log shows both entries.

## Notes
- POST_NOTIFICATIONS runtime request is not implemented here (no UI scope); notification is skipped silently until granted.
- Failure notification text lives in the title; body empty.

## Fix round 1
- TailscaleAction no longer throws on construction; missing/invalid `state` -> run returns ok=false "Invalid Tailscale state: <value>", no controller call, no notification. Tests added: missing, invalid (and NotifyAction SecurityException).
- NotifyAction.run catches SecurityException -> ok=false.
- Line endings: `git add --renormalize` on AndroidManifest.xml and AppContainer.kt (HEAD blobs were CRLF).
Commands/output:
- `.\gradlew.bat testDebugUnitTest --tests "*TailscaleActionTest*"` -> BUILD SUCCESSFUL
- `.\gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL; TailscaleActionTest tests="8" failures="0"
- `git ls-files --eol | grep -c "i/crlf"` -> 0
- `git diff --stat c7a1fb9 HEAD -- <two files>` -> see below
 app/src/main/AndroidManifest.xml                        |  5 +++++
 app/src/main/java/dev/lilrajoo/routines/AppContainer.kt | 12 +++++++++++-
 2 files changed, 16 insertions(+), 1 deletion(-)
