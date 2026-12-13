> **From the plan header.** Its Global Constraints bind this task. The
> rest is context for the whole plan, not work for this task: your
> requirements are the Task 1 section after the line of dashes.

# v0.1.0 Water Reminder Notification Implementation Plan

**Goal:** The water reminder pops up with an always-visible full-width "Drank 250 ml" button (an optional Maps-style live card when the phone allows it), and reminders fire on the minute.

**Architecture:**
- A pure `notificationMode` decides between our own big-button layout (default) and an opt-in promoted Live Update.
- `WaterNotifications.show` builds one or the other on a new high-importance channel.
- A shared `ExactAlarms.schedule` uses `setAlarmClock` when exact alarms are allowed, for both the water reminder and time triggers.

**Tech Stack:** Kotlin, Android framework `Notification`/`RemoteViews`/`AlarmManager`, DataStore, Compose (settings + setup screens), JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-13-v0.1-notification-design.md`

## Global Constraints
- **Package and SDKs:** package `dev.lilrajoo.routines`; minSdk 34, target/compileSdk 36.
- **ASCII-only Kotlin/XML sources:** use `\uXXXX` escapes or `strings.xml` for any non-ASCII text.
- **Button text:** exactly `Drank 250 ml`. The button logs 250 ml through the existing `DrankReceiver` (`EXTRA_ML`), with no change to its logic.
- **Notification:** title `Drink water`. Body `<total> of <goal> today`, using the existing `WaterNotifications.litres` formatting (e.g. `1.0 L of 2.5 L today`). No progress bar.
- **Channel:** new id `water_alerts`, name `Water reminders`, `IMPORTANCE_HIGH`. Delete the old channel id `water`.
- **Lock screen:** both modes use `VISIBILITY_PUBLIC`, `CATEGORY_REMINDER` and ongoing, with small icon `R.drawable.ic_stat_water` (vector water drop, white on transparent, 24dp).
- **Live card:** off by default. Setting key `live_card_enabled`, label `Maps-style live card`, note `Only works if your phone supports it`.
- **Exact alarms:** when `canScheduleExactAlarms()`, use `setAlarmClock(AlarmClockInfo(trigger, showIntent), pi)`. `showIntent` opens MainActivity with extra `tab=water`. Otherwise use `setAndAllowWhileIdle(RTC_WAKEUP, ...)`.
- **Commits:** every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus
1. **An existing ongoing reminder** from the old `water` channel when the update installs. Expected: it is cancelled or replaced, not left orphaned (Task 1, deleting the old channel cancels its notifications; verify on device).
2. **Live card switched on but the phone refuses promotion.** Expected: big-button mode is used (`notificationMode` test).
3. **Notifications permission revoked.** Expected: `show` stays a no-op, with no crash (unchanged guard; keep it first).
4. **Exact alarms revoked after an alarm-clock alarm is set.** Expected: the next schedule falls back to `setAndAllowWhileIdle`, with no SecurityException crash (Task 2 catches SecurityException and falls back).
5. **Tapping Drank twice quickly** (heads-up plus shade). Expected: a single 250 ml entry. The existing DrankReceiver cancels the notification first; confirm the RemoteViews button uses the same PendingIntent (request code 1).

---

### Task 1: Big-button notification, live card option, pop-up channel

**Files:**
- Create: `app/src/main/java/dev/lilrajoo/routines/water/NotificationMode.kt`
- Create: `app/src/main/res/layout/notification_water.xml`
- Create: `app/src/main/res/drawable/ic_stat_water.xml`
- Create: `app/src/main/res/drawable/notification_button_bg.xml` (rounded pill, 24dp radius)
- Modify: `app/src/main/java/dev/lilrajoo/routines/water/WaterNotifications.kt`
- Modify: `app/src/main/java/dev/lilrajoo/routines/notifications/AlertNotifier.kt` (`ensureWater`, `NotificationChannels.WATER` becomes `"water_alerts"`, and `LEGACY_WATER = "water"` is deleted in `ensureWater`)
- Modify: `app/src/main/java/dev/lilrajoo/routines/data/Settings.kt` (`liveCardEnabled: Flow<Boolean>`, `setLiveCardEnabled(Boolean)`)
- Modify: `app/src/main/java/dev/lilrajoo/routines/ui/water/WaterSettingsScreen.kt` (switch)
- Modify: `app/src/main/java/dev/lilrajoo/routines/ui/setup/HealthCheck.kt` + `SetupScreen.kt` (recommended item)
- Test: `app/src/test/java/dev/lilrajoo/routines/water/NotificationModeTest.kt`, `app/src/test/java/dev/lilrajoo/routines/ui/setup/HealthCheckTest.kt`

**Interfaces:**
- Produces:
  - `enum class NotificationMode { BIG_BUTTON, LIVE_CARD }`
  - `fun notificationMode(liveCardEnabled: Boolean, canPromote: Boolean): NotificationMode`
  - `fun canPostPromoted(context: Context): Boolean`. It reflectively calls `NotificationManager.canPostPromotedNotifications()` on SDK >= 36; any failure returns false.
- Health check: new id `HealthIds.POPUP = "popup"`, label `Pop-up notifications`, `required = false`, placed after notifications. Its `ok` value is `channelImportance >= IMPORTANCE_HIGH`, so add `popupAllowed: Boolean` to `PermissionSnapshot`. The fix opens `Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS` with `EXTRA_APP_PACKAGE` and `EXTRA_CHANNEL_ID = "water_alerts"`, through `startSafely`.

- [ ] **Step 1: Write failing tests**

```kotlin
@Test fun `big button by default`() = assertEquals(NotificationMode.BIG_BUTTON, notificationMode(false, true))
@Test fun `live card only when enabled and allowed`() = assertEquals(NotificationMode.LIVE_CARD, notificationMode(true, true))
@Test fun `enabled but refused falls back to big button`() = assertEquals(NotificationMode.BIG_BUTTON, notificationMode(true, false))
@Test fun `neither gives big button`() = assertEquals(NotificationMode.BIG_BUTTON, notificationMode(false, false))
```
In `HealthCheckTest`, update the expected order to include `popup` right after `notifications`, and add a test that popup is not required.

- [ ] **Step 2: Run them; expect a compile failure**

Run: `./gradlew.bat testDebugUnitTest --tests "*NotificationModeTest" --tests "*HealthCheckTest"`
Expected: FAIL (unresolved `notificationMode` / `POPUP`).

- [ ] **Step 3: Implement**

- **NotificationMode.kt:** `notificationMode` and `canPostPromoted`.
- **`ensureWater`:** create `water_alerts` with IMPORTANCE_HIGH, and `deleteNotificationChannel("water")`.
- **`WaterNotifications.show`:** keep the permission guard first. Pick the mode from `settings.liveCardEnabled.first()` and `canPostPromoted(context)`, then build one of these:
  - **BIG_BUTTON:** `Notification.Builder` + `DecoratedCustomViewStyle`. Use the same `RemoteViews(notification_water)` for `setCustomContentView`, `setCustomBigContentView` and `setCustomHeadsUpContentView`. The layout has a title row (`Drink water` + body text) and a full-width `Button` "Drank 250 ml" with `notification_button_bg`, min height 48dp. Wire `setOnClickPendingIntent(R.id.drank, drank)`. Keep `addAction` for "Drank 250 ml" too, so smartwatches and the accessibility action list still work.
  - **LIVE_CARD:** `BigTextStyle`, `addAction("Drank 250 ml")`, and the existing reflective `setRequestPromotedOngoing(true)`. Log `Log.i("WaterNotifications", "promotion requested=<ok>")` with the reflection result.
- **Both modes:** `setVisibility(VISIBILITY_PUBLIC)`, `setCategory(CATEGORY_REMINDER)`, `setSmallIcon(R.drawable.ic_stat_water)`, ongoing, and the existing content intent, which must now also carry `putExtra("tab", "water")`.
- **Settings:** add the switch row to WaterSettingsScreen. When `!canPostPromoted(context)`, the switch is disabled and shows the note.
- **Health check:** add the popup item.

- [ ] **Step 4: Run tests and build**

Run: `./gradlew.bat testDebugUnitTest assembleDebug`
Expected: BUILD SUCCESSFUL, all tests pass, no warnings. Byte-scan `app/src` for bytes > 127: none.

- [ ] **Step 5: Commit** (failing-test commit first, then the implementation commit), then push.

---

