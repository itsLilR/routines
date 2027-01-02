<div align="center">

# 💧 Routines

**A modular automation app for Android: modes, one-tap macros, location-aware automations, Tailscale switching, and a smart water tracker.**

![Platform](https://img.shields.io/badge/platform-Android%2014%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Status](https://img.shields.io/badge/status-v1.0.1%20stable-brightgreen)
![Tested on](https://img.shields.io/badge/tested%20on-OPPO%20Find%20X9%20Pro-1BA784)

</div>

---

## ✨ What it does

Routines is built around three ideas: **modes** you switch on and off, **macros** you run with one tap, and **automations** that run by themselves. An automation reads like a sentence: **When** something happens, **Do** these actions, **Only if** some conditions hold. Every piece is a small plug-in block, so new abilities are added without touching the rest of the app.

| | Feature | Example |
|---|---|---|
| 🌙 | **Modes** | **Sleep** goes silent and dims the screen. Switch it off and everything it changed is put back as it was. Modes can also switch on and off by themselves at set times |
| ▶️ | **Macros** | A coloured tile on Home that runs a list of actions with one tap: *Tailscale on*, *Silent*. A macro that opens an app wears that app's icon on the home screen |
| 🤖 | **Automations: When → Do → Only if** | *Arrive home → Tailscale on*. Several triggers can start one automation, actions run in order, and conditions are optional |
| ▶️ | **Run now and skip reasons** | Run an automation's actions from its editor (it asks first if an *Only if* isn't met), and the Log says why an automation was skipped |
| 🏠 | **Home dashboard** | A live "Right now" view: active mode, battery, Wi-Fi, place, location, VPN, ringer, and today's water |
| 📍 | **Places with multiple areas** | "Work" can cover three office sites; "Home" has its own area. Pick areas on a map |
| 💧 | **Water tracker** | A bottle that fills through the day, quick-add buttons (250 / 500 ml, or your own sizes), swipe to undo |
| 🔔 | **Live notification** | Tap **Drank** from the notification; it logs the amount and the bar updates. Optional lock-screen live card |
| 🧱 | **Resizable widget** | A home-screen widget that grows from a one-tap button to a full bottle view |
| 💾 | **Auto-backup file** | Pick a folder and Routines keeps `routines-backup.json` up to date after every change. It survives uninstalling, so a reinstall can restore everything. The file is locked with a password you set once, which your password manager (such as Google's) can save |
| ⬆️ | **In-app updater** | Check for new releases and install them from About |
| 🎨 | **Expressive theme** | Google Sans Flex type, rounder shapes and a tinted accent colour per category (water, place, network, mode, battery, sound). Pick a **colour theme** in Settings: Routines (default), Green Apple, Lavender, Nord, Strawberry, Tidal Wave or Monochrome, each with a light and a dark version. **Follow phone** uses your wallpaper colours (Material You); **Light** (*Sunset*, burnt orange on warm cream) and **Dark** (*Midnight*, soft periwinkle on deep navy) use our own palettes |
| ✨ | **Smooth animations** | A filling bottle, growing chart bars, pressed tiles and screen transitions. They snap instead when the system "Remove animations" setting is on |
| 🧩 | **Modular blocks** | Triggers, conditions and actions are plug-ins; adding one is a single new file |

## 📱 Screens

<table>
  <tr>
    <td align="center"><img src="docs/readme/home.png" width="240" alt="Home dashboard"><br><sub><b>Home</b><br>Right now, macros, automations</sub></td>
    <td align="center"><img src="docs/readme/routines.png" width="240" alt="Automate tab with Modes, Automations and Macros views"><br><sub><b>Automate</b><br>Modes · Automations · Macros, each with its own + and Templates</sub></td>
    <td align="center"><img src="docs/readme/automation-editor.png" width="240" alt="Automation editor"><br><sub><b>Automation editor</b><br>① When · ② Do · ③ Only if</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/readme/picker.png" width="240" alt="Action picker"><br><sub><b>Block picker</b><br>Searchable, grouped actions</sub></td>
    <td align="center"><img src="docs/readme/water.png" width="240" alt="Water screen with bottle"><br><sub><b>Water</b><br>Filling bottle and today's log</sub></td>
    <td align="center"><img src="docs/readme/settings.png" width="240" alt="Settings"><br><sub><b>Settings</b><br>Backup, theme, permissions</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/readme/water-history.png" width="240" alt="Water history charts"><br><sub><b>Water history</b><br>Last 7 days · weekly average by month</sub></td>
  </tr>
</table>

> The images above are **rendered replicas** of the app's screens, built as HTML from the real Compose layouts with sample data (see [`docs/readme/screens`](docs/readme/screens)). They are not device screenshots. They show the Light (*Sunset*) theme. With the theme set to **Follow phone**, the app takes its colours from your wallpaper (Material You) instead.

## 🎨 Colour themes

<img src="docs/readme/themes.png" width="760" alt="Colour themes in light and dark">

> Rendered replicas of the Home screen. The default *Routines* theme is Sunset (light) and Midnight (dark); on **Follow phone** it uses your wallpaper colours instead.

**Pure black (AMOLED):** turn it on in Settings → Theme and every dark theme switches to a true-black page (pixels off on OLED screens), with cards in very dark greys so they still stand apart. Accent colours stay the same.

<img src="docs/readme/amoled.png" width="480" alt="Dark theme next to pure black">

## 🧩 Blocks

Everything an automation, macro or mode does is a block. The lists below are what the current version ships with.

### Triggers (When)

| Trigger | Starts when |
|---|---|
| **Arrive at place** | You arrive at one of your places (noticed within about 2 minutes, to save battery). If Android misses it, for example because location was off, a check about every 15 minutes and each time you open the app catches it |
| **Leave place** | You leave a place (missed ones are caught the same way) |
| **At time** | A set time of day is reached |
| **Sunrise / sunset** | The sun rises or sets at one of your places, on time or up to an hour before or after. Worked out on the phone (no internet), and it moves with the seasons. Works for modes too |
| **Battery drops below / rises to** | The battery crosses a level. Checked about every 15 minutes, since Android doesn't wake a stopped app for battery changes |
| **Bluetooth connected / disconnected** | A Bluetooth device (any, or one you name) connects or disconnects |

<img src="docs/readme/sun-trigger.png" width="240" alt="Sunrise / sunset trigger in the editor">

### Conditions (Only if)

| Condition | Passes while |
|---|---|
| **Is at place** | You are at a place |
| **Between times** | It is between two times of day |
| **Day of week** | It is a weekday, a weekend or a chosen day |
| **Battery level** | The battery is below or above a percentage |
| **Charging** | The phone is (or is not) charging |
| **Wi-Fi** | You are (or are not) on Wi-Fi, optionally a named network |
| **VPN** | A VPN is on or off |
| **Ringer mode** | The ringer is ring, vibrate or silent |

### Actions (Do)

| Group | Actions |
|---|---|
| **Connectivity** | Switch Tailscale on, off or toggle |
| **Sound** | Set ringer mode (ring, vibrate, silent) · Do Not Disturb on/off · Set volume (media, ring, alarm, notification) · Media control (play/pause, next, previous) · Play a sound (notification, alarm, ringtone) |
| **Screen** | Set brightness (auto or a level) · Auto-rotate on/off · Screen timeout · Flashlight on/off/toggle |
| **Apps & info** | Send notification · Open an app · Open a link · Speak text · Copy to clipboard · Vibrate · Show a message · Send a web request (https, GET or POST, for smart-home or webhook links) · Log water |
| **Flow** | Wait · Run a macro · Start or end a mode |

**Tailscale is checked, not just switched.** After asking Tailscale to turn on or off, Routines looks at whether the VPN really changed and tries again if it didn't, up to 3 times, then tells you. While you're at a place with an *Arrive → Tailscale* automation, it also puts Tailscale back if it drops or you switch it yourself. To keep it the other way for that visit, use a Routines macro (such as *VPN off*). Android only shows that *a* VPN is on, so another VPN app counts as Tailscale here.

Actions that change a setting (ringer, Do Not Disturb, volume, brightness, rotation, timeout, flashlight) are undone automatically when a **mode** switches off.

## 📊 Water history

On the Water screen, under the bottle:

- **Last 7 days**: a bar per day with the daily goal as a dashed line, and the 7-day average
- **Weekly average**: the average a day for each Monday-to-Sunday week of the month; arrows step back through earlier months
- **Tap a bar** to see that day's drinks (tap one to edit it, or add one to that day); tap a week to list its days

Forgot to log one? Tap **Add earlier drink** to log it at any time in the last 7 days. Tap a drink in today's list to change its amount or time, or delete it.

## 🔥 Streaks

Every day you log a drink, however small, adds to your **streak**: a small flame and the day count in the top bar of Home and Water. Before your first drink it shows a grey 0; tap it to see what starts a streak. The flame is grey until you drink something today (the streak is safe until midnight) and lights up with the day's first drink. You don't need to reach your daily goal. The first time you open the app each day, and again on that first drink, the flame flares up with sparks and the number rolls up, right in the top bar.

Drinks logged from the widget or the reminder's **Drank** button count too; you never need to open the app to keep a streak going.

Tap the flame to see your **best streak** ever (with a "New record!" note while you're on it). Changing your daily goal never affects it.

<img src="docs/readme/streak.png" width="240" alt="Streak chip and celebration">

**Streak restores:** miss a single day and you can save the streak. A small ↺ appears next to the flame; tap it and choose **Restore streak**. You get 3 restores each month, and a restore can also join two runs separated by one missed day in the last week.

<img src="docs/readme/streak-restore.png" width="240" alt="Streak restore menu">

## 💧 Water reminders

- Never sooner than a **minimum gap** after your last drink or reminder (default 45 minutes)
- Plus a **random extra** on top (default up to 30 minutes), so it is hard to predict. Both are sliders under Water settings → Reminder timing
- Missed one? The next one simply comes one gap later, without nagging
- Only active where and when you choose (for example at Work or School)
- The notification's **Drank** button logs the amount in one tap
- Falling behind late in the day? In the second half of your window, if you're more than a glass behind an even pace, the reminder says what's left and by when, e.g. *750 ml to go by 22:00*
- In the app and widget, choose from your quick amounts (default **250 ml** and **500 ml**); add your own in Water settings
- Defaults: **2.5 L** goal and a **09:00–22:00** window, all editable
- Water settings also has a test notification and a reset for today

### 🧱 Home-screen widget

Resize it on your home screen; the layout adapts:

```
 Small (1x1–2x1)     Medium (2x2–3x2)        Large (4x2+)
 ┌────────────┐      ┌────────────────┐      ┌──────────────────────────────┐
 │ 1.2/2.5 L  │      │  ▆  1.2 / 2.5 L│      │  █   1.2 / 2.5 L   last 10:42│
 │  [+250]    │      │ [+250] [+500]  │      │  █  [+250] [+500] [+750] ... │
 └────────────┘      └────────────────┘      └──────────────────────────────┘
```

Tap an amount to log it instantly. Tap anywhere else to open the water screen. When the widget has room, it also shows your streak (🔥 and the day count) next to the goal, and it updates as soon as you log a drink, so the streak keeps going without opening the app.

<img src="docs/readme/water-widget.png" width="320" alt="Water widget with streak">

### ⚡ Macros outside the app

- **Pinned shortcut:** long-press a macro in Automate, Macros and choose **Add to home screen**. Tapping the shortcut runs the macro and shows a short message.
- **App-icon shortcuts:** long-press the app icon to run your first four macros.
- **Macros widget:** add it from the widget picker; up to four macros as chips, tap one to run it.

### 🆕 What's new after an update

The first time you open the app after updating, a popup in the middle of the screen shows that version's release notes, with a link to the full changelog. Tap **OK** to close it. It shows once per version.

<img src="docs/readme/whats-new.png" width="240" alt="What's new popup">

## 📲 Install / update

1. Open the [**latest release**](../../releases/latest) on your phone
2. Download the `.apk` and open it
3. Allow installs from your browser if Android asks
4. To update, use **Settings → About → Check for updates** (with *Check automatically* on, the app also looks each time you open it and offers the update in a bar at the bottom) and tap **Download & install**. The update notification and dialog have a **See changelog** link to that version's release notes. You can also repeat the steps above. Your data is kept either way, because every release is signed with the same key

Because the auto-backup file lives in a folder you choose, a fresh install can offer to **restore from it** on first launch. The file holds your automations, macros, modes, places, water settings (goal and its history, quick amounts, reminder window and timing, streak restores used) and theme. Drink history and the Log are not included.

The backup is encrypted (AES-256) with a password you choose. The phone remembers the key, so you only need the password to restore after a reinstall or on another phone. Routines offers to save it in your password manager, such as Google Password Manager, and asks there first when restoring. **There is no way to open the backup without the password.** Until you set one, the backup uses a key built into the app, which won't stop someone determined because this source code is public. Backups from older versions still restore, and the one in your backup folder is converted when you set the password. Copies you made elsewhere are not. Versions before this one can't open a password-protected backup.

> **OPPO / ColorOS users:** ColorOS stops background apps aggressively. On first launch, Routines walks you through location *Allow all the time*, exact alarms, notifications, and battery/auto-start exemptions. Without them, reminders and location rules can stop silently.

## 🔒 Permissions

| Permission | Why | Where to grant it |
|---|---|---|
| Location (all the time) | Arrive/leave triggers for your places | First-run setup |
| Notifications | Water reminders and alerts | First-run setup |
| Exact alarms | Reminders and time triggers fire at the chosen minute | First-run setup |
| Battery optimisation exemption | Keeps ColorOS from killing the app | First-run setup |
| **Do Not Disturb access** | Silent ringer, Do Not Disturb, ring and notification volume | **Settings → Permissions → Grant** on the phone |
| **Modify system settings** | Brightness, auto-rotate, screen timeout | **Settings → Permissions → Grant** on the phone |

Blocks that need the last two show a **Grant** chip right in the editor until access is given. Everything stays on the phone. There are no accounts, no cloud and no tracking.

## 🗺️ Roadmap

- [x] **v1.0:** modes, macros, When → Do → Only if automations, Home dashboard, places with multiple areas, water tracker with bottle, widget and live notification, auto-backup, in-app updater
- [x] **v1.0.1:** expressive theme: new font, shapes and category accents; Light is Sunset, Dark is Midnight, Follow phone uses Material You
- [x] **v1.1:** Bluetooth-device triggers and one-tap automation templates. Anything that needs an `adb` grant (turning location on/off) or that Android can't deliver reliably to a background app (Wi-Fi and charger triggers) is left out on purpose
- [x] **v1.1.2:** more *Only if* conditions: day of week, battery level, charging, Wi-Fi, VPN and ringer mode (checked when the automation runs, which Android allows reliably)
- [x] **v1.1.3:** new actions (play a sound, show a message, send a web request) and 13 ready-made automation templates
- [x] **v1.1.4:** battery-level triggers and a low-battery power-saving template pair (VPN off, dimmer screen, back to normal once recharged). Turning location or Battery Saver on and off needs an `adb` grant, so those are not included
- [x] **v1.2.0:** more *Only if* conditions, new actions, battery-level triggers and 16 automation templates
- [x] **v1.2.1:** 6 ready-made **mode** templates (Focus, Night, Cinema, Driving, Power saver, Work)
- [x] **v1.2.3:** Home now only shows your macros and automations. Creating and templates moved to the new **Automate** tab, which switches between Modes, Automations and Macros
- [x] **v1.3.0:** templates are a full, searchable page; a **Quick Settings tile** (tap steps through your modes, then off) and a **Modes widget** (up to four modes, tap to switch). Add the tile from the Quick Settings edit screen
- [x] **v1.3.3:** preview images for the Water and Modes widgets in the widget picker
- [x] **v1.3.4:** new app icon (three linked nodes, matching When → Do → Only if)
- [x] **v1.3.5:** water reminder timing is a setting: minimum gap plus a random extra
- [x] **v1.3.6:** water history charts: last 7 days and weekly average for each month
- [x] **v1.3.7:** add a drink you forgot (any time in the last 7 days) and edit or delete a logged drink
- [x] **v1.3.8:** tap a chart bar to see, edit or add that day's drinks; tap a week to list its days
- [x] **v1.3.9:** water streaks with an animated flame and a celebration when you hit your goal
- [x] **v1.3.10:** streak moved to a small flame and count in the top bar, with an inline flare animation on the first open of each day (no pop-up)
- [x] **v1.3.11:** run macros from the home screen: pinned shortcuts, app-icon shortcuts and a Macros widget
- [x] **v1.3.12:** Run now in the automation editor, and the Log says why an automation was skipped
- [x] **v1.3.13:** animations: bottle and totals, growing chart bars, list changes, pressed tiles, screen transitions
- [x] **v1.3.14:** See changelog link in the update notification and update dialog
- [x] **v1.3.15:** changing the water goal no longer rewrites past days, so the streak stays put
- [x] **v1.4.0:** best-streak record: tap the flame to see your current and best streak
- [x] **v1.4.1:** going back from templates (or an editor) returns to Modes or Macros, whichever you came from
- [x] **v1.4.2:** opening the app checks for an update (at most every 10 minutes) and offers it in a bar at the bottom
- [x] **v1.5.0:** What's new sheet after each update, with the release notes and a changelog link
- [x] **v1.5.1:** What's new is now a centred popup with OK
- [x] **v1.6.0:** streak restores: save a streak after one missed day, 3 per month
- [x] **v1.6.1:** battery: place arrive/leave checks are batched (up to 2 min late), and the battery-level check skips writing when nothing changed
- [x] **v1.6.2:** the streak flame moves to the new day at midnight even if the app stays open
- [x] **v1.6.3:** backups now include reminder timing, goal history and used streak restores
- [x] **v1.7.0:** water widget shows your streak next to the goal
- [x] **v1.7.1:** reminders say how much is left (and by when) when you fall behind late in the day
- [x] **v1.8.0:** sunrise / sunset trigger with an offset, worked out offline from your places
- [x] **v2.0.0:** pure black (AMOLED) dark theme. Rounds off the 2.0 line: goal history, best streak, streak restores, What's new popup, update check on open, widget streak, smarter reminders, sunrise / sunset trigger, battery savings and fuller backups
- [x] **v2.0.1:** the streak flame shows a grey 0 before your first goal day instead of staying hidden

## 🛠️ Building from source

Requirements: JDK 17 and the Android SDK (compile SDK 36, minimum Android 14 / API 34).

```
git clone https://github.com/itsLilR/routines.git
cd routines
./gradlew assembleDebug        # use gradlew.bat on Windows
```

The debug APK lands in `app/build/outputs/apk/debug/`. Release builds are signed with a key kept outside the repository (`%USERPROFILE%\.routines\keystore.properties`); without it the build falls back to debug signing. Helper scripts live in [`scripts`](scripts), and design notes and specs in [`docs`](docs).

## 🧰 Built with

Kotlin · Jetpack Compose · Material 3 · Jetpack Glance · Room · DataStore · Google Play Services Location · AlarmManager · WorkManager

---

<div align="center"><sub>Personal project. Not affiliated with Tailscale or OPPO.</sub></div>

## Credits

App icon glyph: [Material Symbols](https://fonts.google.com/icons) "stacks" by Google, Apache License 2.0.
