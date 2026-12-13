# Task 1 report

## Implemented
- NotificationMode.kt: `NotificationMode`, `notificationMode`, reflective `canPostPromoted` (SDK>=36, any failure false).
- Channel `water_alerts` (IMPORTANCE_HIGH); `ensureWater` deletes legacy `water` (cancels its posted notification).
- WaterNotifications.show: permission guard first; BIG_BUTTON (DecoratedCustomViewStyle, same RemoteViews for content/big/heads-up, full-width Drank 250 ml button with the same PendingIntent request code 1, plus addAction) is the default; LIVE_CARD (BigTextStyle, action, reflective promotion, logs `promotion requested=<ok>`). Both: PUBLIC, REMINDER, ongoing, ic_stat_water, content intent with `tab=water`.
- Resources: layout/notification_water.xml (LinearLayout/TextView/Button, Material.Notification text appearances), drawable/notification_button_bg.xml (fixed #1E88E5, 24dp radius; avoids attr resolution risk in RemoteViews), drawable/ic_stat_water.xml.
- Settings: `liveCardEnabled`, `setLiveCardEnabled` (key `live_card_enabled`).
- WaterSettingsScreen: "Maps-style live card" switch; disabled with Ruling V1 text and "Open notification settings" button (ACTION_APP_NOTIFICATION_SETTINGS + EXTRA_APP_PACKAGE via startSafely) when !canPostPromoted.
- HealthCheck: `HealthIds.POPUP`, `PermissionSnapshot.popupAllowed` (channel importance >= HIGH), item after notifications, not required; fix opens ACTION_CHANNEL_NOTIFICATION_SETTINGS with package + channel id `water_alerts`. SetupScreen explanation added. readSnapshot calls ensureWater so the channel exists to read.

## TDD
- RED (commit 8260486): `.\gradlew.bat testDebugUnitTest --tests "*NotificationModeTest" --tests "*HealthCheckTest"` -> compileDebugUnitTestKotlin FAILED: Unresolved reference 'NotificationMode'/'notificationMode', 'POPUP', no parameter 'popupAllowed' (expected: not implemented yet).
- GREEN: `.\gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, 107 tests, 0 failures, no warnings. Byte scan of app/src: no bytes > 127.

## Concerns
- Commit trailer used is `Claude Opus 5.5` per rules/brief (the session's attribution reminder named a different model).
- Switch shows checked only when enabled && supported; stored preference is kept when unsupported.
- The row note and the V1 text both start with "Only works if your phone supports it" when unsupported (row note is the brief's label note).
- Layout button text is a hardcoded string in XML (ASCII, matches brief).

## Pending device checks
- Install; Settings > Water: with promotion refused, switch is disabled and note + "Open notification settings" shown.
- Fire reminder (debug "Fire reminder now"): pop-up banner appears (new HIGH channel), lock screen shows full-width "Drank 250 ml" button.
- Old `water` channel gone from app notification settings; no orphaned old ongoing notification after update.
- Tap Drank (heads-up and shade) logs exactly one 250 ml entry.
- Setup screen shows "Pop-up notifications (recommended)" item; Fix opens the Water reminders channel settings; item turns Done once importance is high.
- Light and dark mode readability of title/body text; button pill colour.
- Tap body opens app on the water tab.

## Fix round 1
Changes:
- V2: new layout/notification_water_compact.xml (title+body left, 40dp pill button right) used for setCustomContentView; full-width layout kept for big and heads-up views; same drank PendingIntent.
- textAllCaps=false on both buttons; button text moved to strings.xml (`drank_button`).
- canPostPromoted held in state and refreshed on ON_RESUME (WaterSettingsScreen).
- Unsupported note now shows only "Turn on Live updates for Routines in your phone's notification settings."
- readSnapshot no longer calls ensureWater; RoutinesApp.onCreate creates channels (guarded); missing channel reads as not ok.
- Legacy channel deleted only if it exists.
- V3: addAction removed in BIG_BUTTON mode; LIVE_CARD keeps it.
Command: `.\gradlew.bat testDebugUnitTest assembleDebug`
Output: BUILD SUCCESSFUL, no warnings or errors. Byte scan of app/src: no bytes > 127.
