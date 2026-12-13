### Spec Compliance
- ❌ Issues found:
  - The "always visible button" goal is not met by construction (see Important 1). Every global constraint on strings, channel, flags, PendingIntent and settings is met.
  - Button label renders upper-case unless `textAllCaps` is turned off (Important 2).
- ⚠️ Cannot verify from diff:
  - Whether the 94dp+ custom layout is clipped in the collapsed and lock-screen view on ColorOS 16.
  - Light/dark colour of `TextAppearance.Material.Notification.Title/.Info` inside a decorated custom view.
  - That deleting `water` cancels the old ongoing notification on this OS build.
  - Heads-up appearance (new HIGH channel; the user may still need to set the channel to "Pop up on screen" on ColorOS).

Checked and compliant: button text `Drank 250 ml` (`WaterNotifications.kt` DRANK_LABEL, layout); same `drank` PendingIntent (request code 1, FLAG_IMMUTABLE) for the RemoteViews button and `addAction`; title `Drink water`; body `<total> of <goal> today`; no progress bar; channel `water_alerts` / "Water reminders" / HIGH; legacy `water` deleted; VISIBILITY_PUBLIC, CATEGORY_REMINDER, ongoing and `ic_stat_water` in both modes; permission guard first; content intent carries `tab=water`; live card default false, key `live_card_enabled`; `canPostPromoted` is SDK>=36 and reflective, with any Exception giving false; `notificationMode` as specified; POPUP health id, after notifications, not required, fix intent as specified; ASCII only (no non-ASCII bytes in the diff); trailer matches the brief. Names and signatures match the Interfaces block.

### Strengths
- Mode selection is a pure function with all four cases tested. Reflection failure falls back safely to BIG_BUTTON.
- The `show` guard order is preserved. The `DrankReceiver` is untouched, so the double-tap behaviour is preserved.
- `requestPromotedOngoing` now returns its result and it is logged, which makes device debugging possible.
- The layout uses only RemoteViews-safe widgets (LinearLayout, TextView, Button). The button background is a fixed colour shape, which avoids attr resolution inside RemoteViews. The vector drop path is valid.
- TDD sequence (RED commit, then GREEN) is followed. HealthCheck tests were updated for order and optional items, with a popup-specific test.
- The Ruling V1 UI is implemented, and the stored preference is preserved while unsupported.

### Issues
#### Critical (Must Fix)
None.

#### Important (Should Fix)
1. **Button likely clipped in the collapsed view (WaterNotifications.kt:72-74, notification_water.xml).** The same ~100dp layout (title, body, 8dp margin, 48dp button) is used as `setCustomContentView`. The collapsed notification is capped at roughly 64dp, and DecoratedCustomViewStyle also spends space on its header. So on the lock screen (collapsed by default) and in the collapsed shade the button is probably cut off. It is visible only when expanded or in heads-up. This defeats the user's main goal and is only partly plan-mandated: the brief says to reuse one RemoteViews, but also says the button must always be visible. Fix: build a compact collapsed RemoteViews (single row: title and body stacked on the left, a ~40dp "Drank 250 ml" pill on the right, total height <= 64dp). Keep the full-width layout for big and heads-up, or use the compact one for all three. Confirm on device at lock-screen collapsed state.
2. **Button text is shown in capitals (notification_water.xml:633-641).** The framework Button style has `textAllCaps=true`, so the label renders as "DRANK 250 ML", not the exact `Drank 250 ml`. Fix: add `android:textAllCaps="false"`. Also add `android:textSize`, `android:gravity="center"` and `android:textStyle` as desired, because the custom background replaces the default insets and padding.
3. **Settings screen never refreshes `canPostPromoted` (WaterSettingsScreen.kt `LiveCardSection`).** `supported` is computed during composition, so after the user enables Live updates in system settings and returns, the switch stays disabled and the V1 text stays until something else recomposes. It is also a binder and reflection call on every recomposition. This is the exact flow Ruling V1 sends the user through. Fix: `remember` the value and refresh it on lifecycle ON_RESUME (as HealthCheck already does with `tick`).

#### Minor (Nice to Have)
1. **Duplicated text (WaterSettingsScreen.kt:383-396).** When unsupported, "Only works if your phone supports it" appears twice (row note and V1 text). Show the V1 text with only the second sentence ("Turn on Live updates for Routines in your phone's notification settings.") when unsupported, and keep the row note otherwise.
2. **Side effects in a read (HealthCheck.kt:104).** `readSnapshot` creates and deletes channels on every composition tick, on the main thread. It is idempotent, so the effect is benign. The one real effect is that the first open of Setup after the update cancels the old ongoing reminder, and it is not re-posted until the next fire. Move `ensureWater` to `Application.onCreate` (or call it once), and let `readSnapshot` only read. At minimum, comment it.
3. **Legacy delete on every `ensureWater` call (AlertNotifier.kt:36).** This is a needless binder call per notification, so it would be cleaner to do it once at startup.
4. **Duplicate Drank controls when expanded (WaterNotifications.kt:70).** The system action row shows below the custom big view, so a second "Drank 250 ml" button appears. This is mandated by the brief (keep `addAction`), so it is plan-mandated and acceptable. Note it for the device check.
5. **Text appearance choice (notification_water.xml:626).** `TextAppearance.Material.Notification.Info` is the small (about 12sp) style meant for the info/time text. The `.Line2`/base notification appearance is the usual body style. Check legibility on device.
6. **Contrast (notification_button_bg.xml).** White on #1E88E5 is about 3.9:1, below AA for normal text. Use a darker blue (for example #1565C0) or bold text.
7. **Hardcoded `android:text` (notification_water.xml:640)** would trigger lint HardcodedText. Move it to `strings.xml` (ASCII) and set the text from code or the resource.
8. **Tests.** Nothing covers `canPostPromoted` fallback or layout inflation. Consider a Robolectric or instrumented inflate test of `notification_water`, because a bad RemoteViews layout fails in system UI, not in unit tests.

### Assessment
**Task quality:** Needs fixes
**Reasoning:** Logic, constants, channel migration and tests meet the brief. But the single tall layout probably hides the button in the collapsed lock-screen view, the label renders in capitals, and the settings capability check goes stale after the user changes the phone setting. Fix Important 1-3, then verify on device.
