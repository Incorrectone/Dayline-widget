<p align="center">
  <img src="docs/images/dayline-logo.png" alt="Dayline logo" width="128" />
</p>

<h1 align="center">Dayline</h1>

<p align="center">
  <a href="https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml"><img src="https://github.com/Incorrectone/Dayline-widget/actions/workflows/build-apk.yml/badge.svg" alt="Build APK" /></a>
  <a href="https://github.com/Incorrectone/Dayline-widget/actions/workflows/tests.yml"><img src="https://github.com/Incorrectone/Dayline-widget/actions/workflows/tests.yml/badge.svg" alt="Tests" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="MIT License" /></a>
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white" alt="Android 12+" />
  <img src="https://img.shields.io/badge/Jetpack%20Glance-1.1.1-4285F4" alt="Jetpack Glance" />
</p>

<p align="center">
  A privacy-first Android home-screen widget: your day, weather and calendar at a glance.
</p>

<p align="center">
  <img src="docs/images/hero-glossy-glass.png" alt="Dayline on a 5-column home screen: Wide 5x1 (Solid, dots on the side), Medium 5x2 in Glossy Glass, Wide 5x1 with a live flight card, and Large 5x5 with a flight card and the full schedule" width="100%" />
</p>

## Features

|  |  |
| --- | --- |
| **Weather** | Temperature, high/low, color-coded US AQI and wind from [Open-Meteo](https://open-meteo.com/), no key needed |
| **30-day dots** | Busy days at a glance, with a cake for birthdays and a plane for flights |
| **Brief** | A one-line outlook by on-device **Gemini Nano** where supported (or a simple local summary), plus your upcoming events |
| **Flights** | Detected from your calendar; a live status card from 3 h before departure |
| **Now Playing** | The current song, with Play/Pause and Stop on bigger widgets |
| **Next alarm** | Shown when it rings within 24 h |
| **UT1 − UTC** | Earth's rotation offset, for the curious |
| **Styles** | Solid Material You, Transparent, Classic glass or Glossy Glass |
| **Sizes** | Wide, Medium and Large in the picker; resize freely down to 2×1 |
| **Languages** | English and Deutsch; your event titles are never changed |

<p align="center">
  <img src="docs/images/styles-and-layouts.png" alt="Dayline styles and sizes: Solid surface and primary, Classic tinted glass, Glossy Glass with Brief Off, two Tall layouts, Small and Tiny" width="100%" />
</p>

<p align="center">
  <img src="docs/images/brief-modes.png" alt="Brief modes on the Medium 5x2 widget: Off with dots on the side, Scrollable, and Short" width="100%" />
</p>

On a 4-column home screen the same widgets fit narrower: long dates drop the weekday and the flight card stacks its status.

<p align="center">
  <img src="docs/images/four-columns.png" alt="Dayline on a 4-column home screen: Medium 4x2 in Glossy Glass, Large 4x3 with a flight card, Wide 4x1 and Large 4x5 in Solid" width="100%" />
</p>

Tap the widget to open your calendar at today. Settings live in the launcher's long-press edit button.

## Install

**[Obtainium](https://github.com/ImranR98/Obtainium)** (automatic updates): **Add App** → paste `https://github.com/Incorrectone/Dayline-widget`.

**Or** download the newest `Dayline-v….apk` from [**Releases**](https://github.com/Incorrectone/Dayline-widget/releases), install it, open Dayline and allow calendar access. Then add the widget from your home screen's widget list.

<details>
<summary>Install notes</summary>

- Every release is signed with the same key, so updates install over the old version and keep your settings. A build from before the signed releases (`Dayline-debug.apk`) must be uninstalled once first.
- `Dayline-latest.apk` in the `latest` prerelease is rebuilt on every push to `master` (in Obtainium: turn on **Include prereleases**).
- **Notification access** (for Now Playing) grayed out as a *"Restricted setting"*? Open **App info → ⋮ → Allow restricted settings**, then turn it on.
- Build it yourself: open the project in Android Studio (Gradle 8.11.1, JDK 17 or 21, SDK 35) and run `:app:assembleDebug`; `:app:testDebugUnitTest` runs the unit tests.

</details>

## Privacy

Everything stays on your phone: no accounts, analytics or tracking. Dayline only goes online for the weather and the UT1 bulletin, plus any optional service you turn on yourself.

<details>
<summary>What is sent where</summary>

| Source | Sends |
| --- | --- |
| Weather & AQI (`open-meteo.com`) | The weather location's latitude/longitude |
| UT1 − UTC (USNO / IERS) | Nothing; a public bulletin |
| Calendar | Nothing; read on the phone only |
| Live location *(optional)* | Nothing; approximate (~1 km) and used only for the weather |
| Gemini Nano | Nothing; runs on the phone |
| Google AI Studio *(optional, your key)* | Upcoming event titles and dates |
| Flight status *(optional, your key)* | The flight number (and date), only from 3 h before departure until landing |
| Now Playing | Nothing; reads only media sessions and Pixel's Now Playing |

API keys are stored encrypted in the Android Keystore (AES-256-GCM).

</details>

<details>
<summary>Project structure</summary>

```text
app/src/main/java/dev/daybrief/
├── data/     Settings, weather / UT1 / calendar / flight sources, brief builder, Gemini Nano & AI Studio, Now Playing
├── ui/       Material 3 Expressive settings screen and dialogs
├── widget/   Responsive Glance layouts, Glossy Glass renderer, demo mode for screenshots
└── work/     Background refresh and flight wakeups
```

</details>

## Roadmap

- More languages: copy `res/values/strings.xml` to `res/values-xx/` and add the language to `AppLanguage`
- Optional Claude / OpenAI summaries
- More context cards

Built with help from **Claude** and **Gemini** coding agents. MIT licensed, see [LICENSE](LICENSE).
