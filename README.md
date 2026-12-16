# Day Brief

[![Build APK](https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml/badge.svg)](https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml)
![Android 12+](https://img.shields.io/badge/Android-12%2B%20(API%2031%E2%80%9335)-3DDC84?logo=android&logoColor=white)
![Jetpack Glance](https://img.shields.io/badge/Jetpack%20Glance-1.1.1-4285F4)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)

A clean, privacy-first Android home-screen widget built with **Jetpack Glance** and **Material 3 Expressive**. Your day at a glance: date leaf, live weather, US AQI, wind bearing, **UT1 − UTC**, a 30-day calendar dot matrix with birthday & flight icons, **Now Playing** alternating pill, on-device **Gemini Nano** brief, and flight status cards—in five responsive widget sizes.

<p align="center">
  <img src="docs/images/hero-glossy-glass.png" alt="Day Brief Glossy Glass widgets: Wide Thin, Wide Medium, and Tall" width="100%" />
</p>

---

## Highlights

- **Glossy Glass & Material You styling** — Choose between **Transparent**, **Solid color** (4 live Android Material You tones or custom HSV/Hex), **Classic tinted glass**, and **Glossy Glass** with curved specular bevels and outward-projected 3D glass beads, event tiles, flight cards, and status pills.
- **30-day dot matrix** — Hollow ring for today, Material You accented busy days, optional **cake** icons for personal birthdays (holiday calendars excluded automatically), and **plane** icons for detected flights.
- **Now Playing alternating bubble** — Shows currently playing media (`MediaSessionManager` — YouTube, Spotify, YouTube Music, podcasts) and Pixel's on-device ambient **Now Playing** recognition, alternating cleanly with your busy-day count (**15 s** song bubble / **5 s** busy count) using a zero-wakeup native Android `ViewFlipper`.
- **On-device Gemini Nano summaries** — Uses ML Kit's on-device GenAI Prompt API (when supported by AICore, e.g. Pixel 9/10) with an automatic offline range-summary fallback.
- **Weather, US AQI & Wind** — Powered by [Open-Meteo](https://open-meteo.com/) with zero API key required: temperature (`°C`, `°F`, or `K`), daily high/low, color-coded US AQI, and wind speed (`km/h` / `mph`) with 8-point compass bearing.
- **UT1 − UTC Earth-rotation offset** — Linearly interpolated daily from USNO IERS `finals2000A.daily`.
- **Smart flight context card** — Automatically detects flights from your calendar (title, location, and description without storing raw notes), wakes up at `T−3h`, and optionally polls **Aviationstack**, **AeroDataBox (RapidAPI)**, or **AirLabs** with your own key stored in hardware-backed Android Keystore (`AES-256-GCM`).
- **Five responsive layouts** — Automatically adapts to **Wide Thin (`4×1`)**, **Wide Medium (`4×2`)**, **Large Dashboard (`4×3+`)**, **Tall (`2×4` / `3×3`)**, and **Small / Tiny (`2×2` / `2×1`)**.

---

## Styles & Layouts

<p align="center">
  <img src="docs/images/styles-and-layouts.png" alt="Day Brief background styles: Solid Material You, Frosted Light Glossy Glass, Classic Tinted Glass, Tiny 2x1, and Dots Off" width="100%" />
</p>

<p align="center">
  <img src="docs/images/large-dashboard.png" alt="Day Brief Large 4x3+ Dashboard in Glossy Glass" width="68%" />
</p>

---

## Download & Install

### Option 1: Prebuilt APK from GitHub Actions / Releases
1. Open the [**Actions → Build APK**](https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml) tab (or [**Releases**](https://github.com/Incorrectone/Dayline-widget/releases) for tagged builds) and download **`DayBrief-debug.apk`**.
2. Install the APK on your Android 12+ phone.
3. Open **Day Brief**, grant **Calendar access** (and optionally **Notification access** for the Now Playing bubble).
   > **Note on Android 13–16 sideloaded APKs:** If Android grays out **Notification access** as a *"Restricted setting"*, open **App info → ⋮ (top right) → Allow restricted settings**, then return to enable Notification access.
4. Long-press your home screen → **Widgets** → **Day Brief** → drag and resize to your preferred layout.

### Option 2: Build locally in Android Studio
1. Clone this repository and open the `DayBrief` folder in **Android Studio**.
2. Sync Gradle (Gradle `8.11.1`, AGP `8.7.3`, JDK `17` or `21`, Android SDK `35`).
3. Run on a connected device or emulator (`:app:assembleDebug`).

---

## Privacy & Data Sources

All settings and snapshots stay on your device. No analytics, no telemetry, no third-party tracking.

| Source | Endpoint / API | Notes |
| --- | --- | --- |
| **Weather & Wind** | `api.open-meteo.com` | Free, no API key; sends only your configured lat/lon |
| **Air Quality (US AQI)** | `air-quality-api.open-meteo.com` | Free, no API key; sends only your configured lat/lon |
| **UT1 − UTC** | `maia.usno.navy.mil/ser7/finals2000A.daily` | Public USNO IERS Earth orientation bulletin |
| **Calendar** | Android `CalendarContract.Instances` | On-device read-only (`READ_CALENDAR`), deduplicated across accounts |
| **AI Brief** | ML Kit GenAI Prompt (`Gemini Nano`) | Runs 100% on-device via AICore; falls back to local summary |
| **Now Playing** | `MediaSessionManager` + Pixel ASI | Strictly allowlisted to active media sessions & `com.google.android.as` / `com.google.intelligence.sense`; ignores all other notifications |
| **Live Flight Status** *(optional)* | Aviationstack / AeroDataBox / AirLabs | BYOK over HTTPS only; key encrypted in Android Keystore (`AES-256-GCM`); polled only within `T−3h` to landing |

---

## Project Structure

```text
app/src/main/java/dev/daybrief/
├── DayBriefApp.kt              # Schedules periodic WorkManager refreshes
├── data/
│   ├── AiBrief.kt              # On-device Gemini Nano summarizer (ML Kit GenAI Prompt)
│   ├── Brief.kt                # FlightDetector, deduplicated brief builder, day dot sets
│   ├── NowPlayingListener.kt   # Active MediaSessions + Pixel Now Playing listener
│   ├── SecretStore.kt          # Hardware-backed Android Keystore (AES-256-GCM) storage
│   ├── Settings.kt             # DataStore Preferences model & defaults
│   ├── Snapshot.kt             # Cached widget snapshot (weather, AQI, wind, UT1, events, track)
│   └── Sources.kt              # Open-Meteo weather/AQI, USNO UT1, Calendar, BYOK Flight APIs
├── ui/
│   ├── ColorPickerDialog.kt    # Live Wide Thin preview card, Material You tones, HSV/Hex picker
│   ├── MainActivity.kt         # Edge-to-edge host activity
│   └── SettingsScreen.kt       # Material 3 Expressive Android Settings screen
├── widget/
│   ├── DayBriefReceiver.kt     # GlanceAppWidgetReceiver
│   ├── DayBriefWidget.kt       # Five responsive Glance layouts + ViewFlipper Now Playing slot
│   └── GlassBackdrop.kt        # Glossy Glass backdrop & outward-projected 3D glass elements
└── work/
    └── RefreshWorker.kt        # Background refresh + targeted T−3h / 15 min flight wakeups
```

---

## Roadmap

- Gmail & airline notification parsing for zero-API delay/gate updates (`play` & `fdroid` flavours)
- Optional BYOK cloud AI summary fallbacks (Gemini API, Claude, OpenAI)
- Additional context cards
