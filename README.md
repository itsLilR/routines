<div align="center">

# 💧 Routines

**A modular automation app for Android: location-aware rules, Tailscale switching, and a smart water tracker.**

![Platform](https://img.shields.io/badge/platform-Android%2014%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Status](https://img.shields.io/badge/status-in%20design-orange)
![Tested on](https://img.shields.io/badge/tested%20on-OPPO%20Find%20X9%20Pro-1BA784)

</div>

---

## ✨ What it does

Routines works like this: **when** something happens, **if** conditions hold, **do** actions. Each piece is a small plug-in block, so new abilities are added without touching the rest of the app.

| | Feature | Example |
|---|---|---|
| 📍 | **Places with multiple areas** | "Work" covers three office sites; "School" and "Home" each have their own area |
| 🔐 | **Tailscale automation** | Turn Tailscale **on** when arriving home, **off** when leaving |
| 💧 | **Smart water reminders** | One reminder per hour at a random minute, at least 25 min after your last drink |
| 🔔 | **Live notification** | Tap **Drank** right from the notification; it logs 250 ml and disappears |
| 🥤 | **Pick your amount** | Log **250 ml** or **500 ml** (or your own sizes) in the app or widget |
| 🍶 | **Filling bottle** | See `1.2 L / 2.5 L` with a bottle that fills up through the day |
| 🧱 | **Resizable widget** | Home-screen widget that grows from a one-tap button to a full bottle view |
| 🧩 | **Modular blocks** | Triggers, conditions and actions are plug-ins; adding one is a single new file |

## 🧩 How rules are built

```
 TRIGGER              CONDITIONS (optional)       ACTIONS
 ───────              ─────────────────────       ───────
 Arrive at Home   ─▶  —                       ─▶  Tailscale ON
 Leave Home       ─▶  —                       ─▶  Tailscale OFF
 Every hour       ─▶  At Work or School       ─▶  Water reminder
                      Between 09:00–22:00
```

| Block type | Available in v1 |
|---|---|
| **Triggers** | Arrive at place · Leave place · Time of day |
| **Conditions** | Inside place · Time window |
| **Actions** | Tailscale on/off · Notification · Water reminder |

## 💧 Water reminders

- One reminder per clock hour, at a **random minute**
- Never sooner than **25 minutes** after your last drink
- Missed one? It waits for the **next hour** without nagging
- Only active where and when you choose (e.g. at Work or School)
- Notification **Drank** button always logs **250 ml**
- In the app and widget, choose **250 ml** or **500 ml**; add your own sizes in settings
- Defaults: **2.5 L** goal · **09:00–22:00** window, all editable

### 🧱 Home-screen widget

Resize it on your home screen; the layout adapts:

```
 Small (1x1–2x1)     Medium (2x2–3x2)        Large (4x2+)
 ┌────────────┐      ┌────────────────┐      ┌──────────────────────────────┐
 │ 1.2/2.5 L  │      │  ▆  1.2 / 2.5 L│      │  █   1.2 / 2.5 L   last 10:42│
 │  [+250]    │      │ [+250] [+500]  │      │  █  [+250] [+500] [+750] ... │
 └────────────┘      └────────────────┘      └──────────────────────────────┘
```

Tap an amount to log it instantly. Tap anywhere else to open the water screen.

## 📲 Install / update

1. Open the [**latest release**](../../releases/latest) on your phone
2. Download the `.apk` and open it
3. Allow installs from your browser if Android asks
4. To update, repeat the steps. Your data is kept, because every release is signed with the same key

> **OPPO / ColorOS users:** ColorOS stops background apps aggressively. On first launch, Routines walks you through location *Allow all the time*, exact alarms, notifications, and battery/auto-start exemptions. Without them, reminders and location rules can stop silently.

## 🔒 Permissions

| Permission | Why |
|---|---|
| Location (all the time) | Arrive/leave triggers for your places |
| Notifications | Water reminders and alerts |
| Exact alarms | Reminders fire at the chosen minute |
| Battery optimisation exemption | Keeps ColorOS from killing the app |

Everything stays on the phone. There are no accounts, no cloud and no tracking.

## 🗺️ Roadmap

- [x] Design ([spec](docs/superpowers/specs/2026-12-13-automation-app-design.md))
- [ ] Rule engine and block registry
- [ ] Places and geofencing
- [ ] Tailscale action block
- [ ] Water tracker with live notification and bottle UI
- [ ] Resizable home-screen widget
- [ ] First-run permission and health check
- [ ] First release APK

## 🛠️ Built with

Kotlin · Jetpack Compose · Jetpack Glance · Room · Google Play Services Location · AlarmManager

---

<div align="center"><sub>Personal project. Not affiliated with Tailscale or OPPO.</sub></div>

## Credits

App icon glyph: [Material Symbols](https://fonts.google.com/icons) "stacks" by Google, Apache License 2.0.
