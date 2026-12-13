# Personal automation app (working name "Routines") - design

Date: 2026-12-13. Status: awaiting approval.

## Intent
A personal Android app for an OPPO Find X9 Pro (ColorOS 16). It runs rules that react to location and time, and it includes a smart water-reminder tracker. Personal use only, sideloaded; not for the Play Store. The reason: one expandable app in place of a pile of single-purpose ones, with Tailscale switching at home as the first real use.

## Goals
- Rule engine of pluggable blocks: Trigger -> optional Conditions -> Actions. New capability = one new block, no engine changes.
- Named Places, each with one or more circular areas (e.g. Work = 3 sites, School, Home).
- Tailscale on when arriving Home, off when leaving.
- Water tracker with random hourly reminders, live notification with a Drank button (250 ml), selectable amounts (250 / 500 ml), a daily screen showing litres drunk / goal with a bottle that fills, and a resizable home-screen widget for quick logging.

## Non-goals
- No cloud, accounts, sync, or Play Store release.
- No scripting language (Lua/JS) in v1.
- No root, no changes to OPPO's installer or security components.

## Anti-goals
- Reminders or geofences silently dying because ColorOS killed the app.
- Reminders at hours when the user is not at a selected place or time window.

## Approaches considered
- **A. Plug-in blocks in the app (chosen).** Triggers, conditions, actions share small interfaces; rules are built by picking blocks. Moderate upfront work, cheap to extend.
- B. Scripting engine. Most flexible, harder to use on a phone and heavier to build. Rejected for v1.
- C. Hard-coded features. Fastest, but every new idea means editing app logic. Rejected.

## Design
**Stack (my call):** native Android, Kotlin, Jetpack Compose, Jetpack Glance for the widget, Room for storage, Google Play Services geofencing, AlarmManager exact alarms. Min SDK 34, target 36.

**Engine:** `Trigger` (arrive place, leave place, time of day), `Condition` (in place, time window), `Action` (Tailscale on/off, notify, water-reminder control). A rule stores block ids plus settings in Room. A block registry lists what is available to the editor UI.

**Places:** name + list of circles (lat, lng, radius). Place is "entered" if inside any circle. Arrive/leave fires on the first entry and the last exit. Picked on a map or with "use my current location".

**Tailscale (my call, to verify):** an Action block that sends Tailscale's connect/disconnect intent. I will check the current Tailscale Android app for what it supports before building. Fallback if unsupported: a notification that opens Tailscale in one tap.

**Water tracker:**
- Reminder = one per clock hour, at a random minute in that hour, at least 25 min after the last Drank tap (or last reminder). If a reminder is ignored, nothing more until the next hour block.
- Only runs inside a chosen place set and/or time window (e.g. Work, School), reusing Places and Conditions.
- Live notification with a **Drank** button: always logs **250 ml** and dismisses the notification. Uses Android 16 live-update style where available, otherwise an ordinary action notification.
- Selectable amounts: in the app and the widget, the user picks how much they drank. Quick buttons default to **250 ml** and **500 ml**; the list is editable in settings (add/remove amounts).
- Water screen: "1.2 L / 2.5 L" and a bottle graphic that fills with the day's total; amount buttons; today's log, with undo.
- **Home-screen widget (resizable, Jetpack Glance):** a standard Android app widget that ColorOS lets the user resize. Layout adapts to size:
  - Small (1x1-2x1): progress ("1.2 / 2.5 L") + a +250 ml button.
  - Medium (2x2-3x2): small bottle that fills, progress, +250 ml and +500 ml buttons.
  - Large (4x2 and up): bigger bottle, progress, all configured amount buttons, time of last drink.
  - Tapping an amount logs it immediately and refreshes the widget; tapping elsewhere opens the water screen. A widget tap counts as a drink for the 25-minute rule.
- Settings: daily goal (default 2.5 L, my call, editable), quick amounts (default 250 / 500 ml), waking window (default 9:00-22:00, my call).

**ColorOS survival:** first-run screen that requests "Allow all the time" location, exact alarms, notifications, and battery/auto-start exemptions, with a health check showing which are missing.

## Left to the builder
Names, theme, bottle artwork, exact map picker library, notification wording.

## Open items
- Tailscale intent support (verify before building that block).
- Whether live-update notifications render properly on ColorOS 16 (test on device).
- Widget resizing and refresh behaviour on the ColorOS launcher (test on device).
