<p align="center">
  <img src="docs/images/dayline-logo.png" alt="Dayline logo" width="128" />
</p>

<h1 align="center">Dayline</h1>

<p align="center">
  <a href="https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml"><img src="https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml/badge.svg" alt="Build APK" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="MIT License" /></a>
  <img src="https://img.shields.io/badge/Android-12%2B%20(API%2031%E2%80%9335)-3DDC84?logo=android&logoColor=white" alt="Android 12+" />
  <img src="https://img.shields.io/badge/Jetpack%20Glance-1.1.1-4285F4" alt="Jetpack Glance" />
  <img src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
</p>

<p align="center">
  A clean, privacy-first Android home-screen widget built with <strong>Jetpack Glance</strong> and <strong>Material 3 Expressive</strong>.<br />
  Date leaf, live weather, US AQI, wind bearing, <strong>UT1 − UTC</strong>, 30-day calendar dot matrix, <strong>Now Playing</strong> alternating pill, on-device <strong>Gemini Nano</strong> brief, and live flight cards—in five responsive sizes.
</p>

<p align="center">
  <img src="docs/images/hero-glossy-glass.png" alt="Dayline: the default Wide 4x1 (Solid, Brief Off, 30-day dots beside the date), Medium 4x2 in Glossy Glass with the default scrollable brief, and Large 4x3+ with a flight card" width="100%" />
</p>

---

## Highlights

- **Glossy Glass & Material You styling** — Choose between **Solid color** (the default: 4 live Android Material You tones or custom HSV/Hex), **Transparent**, **Classic tinted glass**, and **Glossy Glass** with curved specular bevels and outward-projected 3D glass beads, event tiles, flight cards, and status pills.
- **30-day dot matrix** — Hollow ring for today, Material You accented busy days, optional **cake** icons for personal birthdays (holiday calendars excluded automatically), and **plane** icons for detected flights.
- **Now Playing alternating bubble & media card** — Shows currently playing media (`MediaSessionManager` — YouTube, Spotify, YouTube Music, podcasts) and Pixel's on-device ambient **Now Playing** recognition. On compact widgets, it alternates cleanly with your busy-day count (**15 s** song bubble / **5 s** busy count) using a zero-wakeup native `ViewFlipper`; on the **Large (`4×3+`)** dashboard, it gets its own dedicated card with **Play/Pause** and **Stop** controls.
- **On-device Gemini Nano summaries** — Uses ML Kit's on-device GenAI Prompt API (when supported by AICore, e.g. Pixel 9/10) with an automatic offline range-summary fallback. Optionally bring your own **Google AI Studio** key and pick any usable Gemini model from the live list (off by default; a privacy note explains what is sent).
- **Weather, US AQI & Wind** — Powered by [Open-Meteo](https://open-meteo.com/) with zero API key required: temperature (`°C`, `°F`, or `K`), daily high/low, color-coded US AQI, and wind speed (`km/h` / `mph`) with 8-point compass bearing.
- **UT1 − UTC Earth-rotation offset** — Linearly interpolated daily from USNO IERS `finals2000A.daily`.
- **Smart flight context card** — Automatically detects flights from your calendar (title, location, and description without storing raw notes), wakes up at `T−3h`, and optionally polls **Aviationstack**, **AeroDataBox (RapidAPI)**, or **AirLabs** with your own key stored in hardware-backed Android Keystore (`AES-256-GCM`).
- **Five responsive layouts** — Pick **Wide (`4×1`)**, **Medium (`4×2`)** or **Large (`4×3`)** in the widget picker, then resize freely: it adapts to **Wide Thin**, **Wide Medium**, **Large Dashboard (`4×3+`)**, **Tall (`2×4` / `3×3`)**, and **Small / Tiny (`2×2` / `2×1`)**.
- **Brief modes** — **Auto** (default) picks per size: **Off** on the slim 4×1 (date, weather and the 30-day grid right next to it) and **Scrollable** on bigger widgets (outlook, headline and every upcoming event). Or choose Off, Scrollable or **Short** (no scrolling: only what fits whole) for every size.
- **English & Deutsch** — The app and widget follow your phone's language, or pick one in settings. Only Dayline's own words are translated (weather, flight status, dates, labels); your calendar event titles are never changed. If your phone uses a language Dayline doesn't have yet, it shows English and can still write the AI summary in your language.
- **Manual or Live weather location** — Type a place, or let the weather follow your approximate location (about 2 km, no Play Services needed). Updating in the background is an optional "Allow all the time" step.
- **Tap & hold** — Tap opens your calendar at today; settings live in the launcher's long-press edit button.

---

## Styles & Layouts

<p align="center">
  <img src="docs/images/styles-and-layouts.png" alt="Dayline styles and sizes: Solid Material You surface and primary, Classic tinted glass, Glossy Glass with Brief Off, Tall, Small 2x1 and Tiny 2x1" width="100%" />
</p>

<p align="center">
  <img src="docs/images/brief-modes.png" alt="Brief modes on the Medium widget: Off with dots on the side, Scrollable (the default on bigger sizes), and Short" width="100%" />
</p>

<p align="center">
  <img src="docs/images/large-dashboard.png" alt="Dayline Large 4x3+ dashboard in Glossy Glass with a flight card and the full schedule" width="68%" />
</p>

---

## Download & Install

### Option 1: Obtainium (automatic updates)
1. In [Obtainium](https://github.com/ImranR98/Obtainium), tap **Add App** and paste `https://github.com/Incorrectone/Dayline-widget`.
2. Leave **Include prereleases** off to follow the versioned `v*` releases (turn it on to also get every `latest` build).
3. Add it; Obtainium installs Dayline and offers each new release as an update.

### Option 2: Prebuilt APK from GitHub Releases
1. Open [**Releases**](https://github.com/Incorrectone/Dayline-widget/releases) and download **`Dayline-v….apk`** from the newest versioned release, or **`Dayline-latest.apk`** from the **`latest`** prerelease (rebuilt on every push to `master`).
2. Install the APK on your Android 12+ phone. Every release is signed with the same key, so new versions install over the old one and keep your settings.
   > **Installed a build from before the signed releases (`Dayline-debug.apk`)?** Those were signed with a throwaway key, so uninstall it once before installing a signed release.
3. Open **Dayline**, grant **Calendar access** (and optionally **Notification access** for the Now Playing bubble).
   > **Note on Android 13–16 sideloaded APKs:** If Android grays out **Notification access** as a *"Restricted setting"*, open **App info → ⋮ (top right) → Allow restricted settings**, then return to enable Notification access.
4. Long-press your home screen → **Widgets** → **Dayline** → drag and resize to your preferred layout.

### Option 3: Build locally in Android Studio
1. Clone this repository and open the project folder in **Android Studio**.
2. Sync Gradle (Gradle `8.11.1`, AGP `8.7.3`, JDK `17` or `21`, Android SDK `35`).
3. Run on a connected device or emulator (`:app:assembleDebug`).

---

## Privacy & Data Sources

All settings and snapshots stay on your device. No analytics, no telemetry, no third-party tracking.

| Source | Endpoint / API | Notes |
| --- | --- | --- |
| **Weather & Wind** | `api.open-meteo.com` | Free, no API key; sends only the weather location's lat/lon |
| **Air Quality (US AQI)** | `air-quality-api.open-meteo.com` | Free, no API key; sends only the weather location's lat/lon |
| **Live location** *(optional)* | Android `LocationManager` (approximate) | Off by default; coarse location rounded to ~1 km, used only for the weather lookup; place name from the phone's geocoder |
| **UT1 − UTC** | `maia.usno.navy.mil/ser7/finals2000A.daily` | Public USNO IERS Earth orientation bulletin; falls back to `datacenter.iers.org` |
| **Calendar** | Android `CalendarContract.Instances` | On-device read-only (`READ_CALENDAR`), deduplicated across accounts |
| **AI Brief** | ML Kit GenAI Prompt (`Gemini Nano`) | Runs 100% on-device via AICore; falls back to local summary |
| **Cloud AI Brief** *(optional)* | Google AI Studio (`generativelanguage.googleapis.com`) | BYOK, off by default; sends upcoming event titles and dates; key encrypted in Android Keystore |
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
│   ├── CloudBrief.kt           # Optional Google AI Studio (BYOK) summaries + live model list
│   ├── DeviceLocation.kt       # Optional Live (approximate) weather location
│   ├── Language.kt             # App language (follow phone / English / Deutsch) and AI language
│   ├── NowPlayingListener.kt   # Active MediaSessions + Pixel Now Playing listener
│   ├── SecretStore.kt          # Hardware-backed Android Keystore (AES-256-GCM) storage
│   ├── Settings.kt             # DataStore Preferences model & defaults
│   ├── Snapshot.kt             # Cached widget snapshot (weather, AQI, wind, UT1, events, track)
│   └── Sources.kt              # Open-Meteo weather/AQI, USNO UT1, Calendar, BYOK Flight APIs
├── ui/
│   ├── CloudAiDialogs.kt       # AI Studio key and model picker dialogs
│   ├── ColorPickerDialog.kt    # Live Wide Thin preview card, Material You tones, HSV/Hex picker
│   ├── MainActivity.kt         # Edge-to-edge host activity
│   └── SettingsScreen.kt       # Material 3 Expressive Android Settings screen
├── widget/
│   ├── DayBriefReceiver.kt     # Wide / Medium / Large widget picker entries
│   ├── DemoMode.kt             # Debug-only demo data for README screenshots
│   ├── DayBriefWidget.kt       # Five responsive Glance layouts + ViewFlipper Now Playing slot
│   └── GlassBackdrop.kt        # Glossy Glass backdrop & outward-projected 3D glass elements
└── work/
    └── RefreshWorker.kt        # Background refresh + targeted T−3h / 15 min flight wakeups
```

---

## Roadmap

- More languages: translations welcome (copy `res/values/strings.xml` to `res/values-xx/` and add the language to `AppLanguage`)
- Optional BYOK Claude / OpenAI summary engines
- Additional context cards

---

## Acknowledgments

Built with AI assistance from **Claude** and **Gemini** coding agents.

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.
