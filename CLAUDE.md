# Day Brief: notes for the coding agent

Native Android home-screen widget (Kotlin, Jetpack Glance) that rebuilds the "Day Brief" Claude widget, with its options moved into an in-app settings screen. Owner: one developer on Windows 11 with a Pixel 10 (Android 16) connected over wireless debugging.

## Status

- Version 0.1 is written but **has never been compiled**. It was drafted without Maven access, so library versions and some Glance/Compose API calls are unverified. Expect compile errors. Fix them with minimal edits that keep the behaviour described below.
- Gradle 8.11.1 is a **local installation** at `C:\gradle\gradle-8.11.1` (Settings > Build Tools > Gradle > Distribution: Local installation). There is no `gradlew` or `gradle-wrapper.jar`. Don't add the wrapper unless asked: services.gradle.org timed out on this network.
- Gradle JDK: JetBrains Runtime 21. JVM 25 is too new for this Gradle.
- Immediate goal: sync, build, run on the Pixel, grant calendar access, add the widget.

## Stack

| Part | Version |
| --- | --- |
| Android Gradle Plugin | 8.7.3 |
| Kotlin (+ compose plugin) | 2.1.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 31 |
| Java / jvmTarget | 17 |
| Glance appwidget + material3 | 1.1.1 |
| WorkManager | 2.10.0 |
| DataStore Preferences | 1.1.1 |
| Compose BOM | 2024.12.01 |
| core-ktx / activity-compose / lifecycle-runtime-compose | 1.15.0 / 1.9.3 / 2.8.7 |

Versions are pinned in `gradle/libs.versions.toml`. Upgrading is fine if a sync or compile error calls for it. Keep AGP compatible with Gradle 8.11.1.

## Files (`app/src/main/java/dev/daybrief/`)

| File | Role |
| --- | --- |
| `DayBriefApp.kt` | Application; schedules `RefreshWorker` with the saved refresh interval |
| `data/Settings.kt` | `Settings` data class, `Background` and `SummaryLength` enums, `SettingsStore` (DataStore) |
| `data/Sources.kt` | `httpGet`; `WeatherSource` (Open-Meteo); `Ut1Source` (IERS finals2000A.daily, MJD interpolation); `CalendarSource` (CalendarContract.Instances) |
| `data/Snapshot.kt` | `Weather`, `Ut1Point`, `Event`, `Snapshot`; `SnapshotStore` saves JSON in SharedPreferences |
| `data/Brief.kt` | Builds `BriefView`: headline, outlook (deduplicated series), rows, busy-day set, flight card |
| `work/RefreshWorker.kt` | CoroutineWorker; keeps the last good values; `schedule(hours)` periodic, `runNow` one-off |
| `widget/DayBriefReceiver.kt` | GlanceAppWidgetReceiver; `runNow` on first add |
| `widget/DayBriefWidget.kt` | Glance UI, `SizeMode.Exact`; a STAMP pref key forces recomposition |
| `ui/MainActivity.kt` | Compose settings screen; `runNow` in `onResume` |

Resources: `res/xml/day_brief_widget_info.xml` (target 4x1, min 250x60 dp, resizable, `updatePeriodMillis` 0) and vector drawables `ic_sky_*`, `ic_mail`, `ic_event`, `ic_plane`, `ic_app`.

## Widget layout

- At 300 dp wide or more: two columns. Narrower: stacked.
- Left column (46% of width, clamped to 150–230 dp):
  - A date leaf (44 dp).
  - A row with the weather icon, temperature (17 sp bold) and weekday (13 sp).
  - 30 day dots in 2 rows of 15: today white, busy days mint.
  - A mint line "N busy days ahead".
  - UT1 − UTC pinned at the bottom.
- Right column: a `LazyColumn` with the outlook (12 sp, soft), then today's headline (13 sp bold), then later events. Each row opens its event.
- Colours: ground `#000000`, ink white, soft `#D6DADF`, accent `#A9F0D0`.
- Flight context card takes over from 3 h before departure until the event ends. Detection: the word "flight", or a flight number like `AI 101`.

## Settings (DataStore)

- Background: Transparent, Black or Glass.
- Refresh: 1, 3, 6 or 24 h. Default 3.
- Summary length: Off, One line, Compact (3 items) or Full (6 items). Default Compact.
- On/off switches:
  - show weather, show UT1, show dots
  - tappable dots (default off; mistaps)
  - tappable rows (default on)
  - context cards
  - Fahrenheit
- Place: default "Madanpur Khadar", 28.53, 77.30.

## Data sources

- Weather: `https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto`
- UT1 − UTC: `https://maia.usno.navy.mil/ser7/finals2000A.daily`. Fixed-width lines:
  - MJD in columns 8–15.
  - Flag in column 58.
  - UT1−UTC in columns 59–68.
  - MJD of the Unix epoch is 40587.
  - Keep today −2 to today +10 and interpolate linearly.
- Calendar: `CalendarContract.Instances` with VISIBLE=1, next 31 days, READ_CALENDAR permission. No sign-in.

## Roadmap (later rounds, not now)

1. Gmail, two accounts:
   - `play` flavour: Google Sign-In with `gmail.readonly` (restricted scope; test mode for personal use).
   - `fdroid` flavour: IMAP with an app password.
2. AI summary, tried in this order:
   1. Gemini Nano through ML Kit GenAI Summarization (on-device; Pixel 10 supported).
   2. A free Google AI Studio Gemini key.
   3. The user's own Claude or OpenAI key.
3. Store keys and passwords in encrypted storage only.
4. A NotificationListener that refreshes the widget when a Gmail notification arrives.
5. More context cards.
6. `play` and `fdroid` product flavours. The F-Droid build has no Play Services and no ML Kit.

## Rules

- Never hard-code or commit API keys, passwords or tokens.
- `local.properties` and `.idea/` stay out of git.
- Prefer small, verifiable changes. Build after each fix.
