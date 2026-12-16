# Day Brief: notes for the coding agent

Native Android home-screen widget (Kotlin, Jetpack Glance) that rebuilds the "Day Brief" Claude widget, with its options moved into an in-app settings screen. Owner: one developer on Windows 11 with a Pixel 10 (Android 16) connected over wireless debugging.

## Status

- Version 0.1 compiles cleanly (`:app:assembleDebug` and `:app:lintVitalRelease`) and runs on the Pixel 10 with live weather, UT1 − UTC, deduplicated calendar events, holiday filtering, birthday & flight dot markers, on-device Gemini Nano summaries, responsive multi-size widget layouts, Liquid Glass with IOR, and optional BYOK live flight status.
- Gradle 8.11.1 is a **local installation** at `C:\gradle\gradle-8.11.1` (Settings > Build Tools > Gradle > Distribution: Local installation). There is no `gradlew` or `gradle-wrapper.jar`. Don't add the wrapper unless asked: services.gradle.org timed out on this network.
- Gradle JDK: JetBrains Runtime 21. JVM 25 is too new for this Gradle.
- Next focus: roadmap items below (Gmail/airline notification parsing, cloud AI fallbacks, play/fdroid flavours).

## Stack

| Part | Version |
| --- | --- |
| Android Gradle Plugin | 8.7.3 |
| Kotlin (+ compose plugin) | 2.1.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 31 |
| Java / jvmTarget | 17 |
| Glance appwidget + material3 | 1.1.1 |
| ML Kit GenAI Prompt (Gemini Nano) | 1.0.0 |
| WorkManager | 2.10.0 |
| DataStore Preferences | 1.1.1 |
| Compose BOM | 2024.12.01 |
| core-ktx / activity-compose / lifecycle-runtime-compose | 1.15.0 / 1.9.3 / 2.8.7 |

Versions are pinned in `gradle/libs.versions.toml`. Keep AGP compatible with Gradle 8.11.1.

## Files (`app/src/main/java/dev/daybrief/`)

| File | Role |
| --- | --- |
| `DayBriefApp.kt` | Application; schedules `RefreshWorker` with the saved refresh interval |
| `data/Settings.kt` | `Settings` data class, `Background`, `GlassStyle`, `ThemeTone`, `BirthdayStyle`, `FlightMarkerStyle`, `FlightProvider`, `TempUnit`, and `SummaryLength` enums, `SettingsStore` (DataStore) |
| `data/SecretStore.kt` | Hardware-backed Android Keystore (AES-256-GCM) encrypted storage for BYOK API keys and credentials |
| `data/Sources.kt` | `httpGet`; `WeatherSource` (Open-Meteo); `Ut1Source` (IERS finals2000A.daily); `CalendarSource` (deduplicated CalendarContract.Instances with holiday/birthday/flight metadata); `FlightStatusSource` (optional BYOK Aviationstack / AeroDataBox / AirLabs with stale-leg filtering) |
| `data/Snapshot.kt` | `Weather`, `Ut1Point`, `Event`, `LiveFlightStatus`, `Snapshot`; `SnapshotStore` saves JSON in SharedPreferences |
| `data/Brief.kt` | `FlightDetector` + `Brief.build`: headline, AI or concise range outlook, rows, busy/birthday/flight day sets, flight card + live status matching |
| `data/AiBrief.kt` | On-device Gemini Nano summarizer via ML Kit GenAI Prompt API (`1.0.0`) with input fingerprinting and fallback |
| `work/RefreshWorker.kt` | CoroutineWorker; keeps last good values; runs cached Gemini Nano & optional BYOK flight polling; schedules T−3h / 15 min flight wakeups |
| `widget/DayBriefReceiver.kt` | GlanceAppWidgetReceiver; `runNow` on first add |
| `widget/DayBriefWidget.kt` | Responsive Glance UI (`SizeMode.Exact`: WideThin, WideMedium, Large, Tall, Small); STAMP pref key forces recomposition |
| `widget/GlassBackdrop.kt` | Material You solid & dot color resolution, luminance-adaptive `WidgetPalette`, and Liquid Glass optical backdrop bitmap renderer driven by IOR |
| `ui/MainActivity.kt` | Edge-to-edge host activity (`enableEdgeToEdge()`); `runNow` in `onResume` |
| `ui/SettingsScreen.kt` | Material 3 Expressive Android Settings UI (dynamic color, collapsing `LargeTopAppBar`, grouped cards, dialogs, glass amount/IOR sliders, Gemini Nano download/status, BYOK flight key dialog) |
| `ui/ColorPickerDialog.kt` | Live background & marker preview card, Android theme tone picker, and custom HSV/Hex color picker with Material You option and curated presets |

Resources: `res/xml/day_brief_widget_info.xml` (target 4x1, min 250x60 dp, resizable, `updatePeriodMillis` 0) and vector drawables `ic_sky_*`, `ic_dot_today`, `ic_dot_cake`, `ic_dot_plane`, `ic_setting_*`, `ic_mail`, `ic_event`, `ic_plane`, `ic_app`.

## Widget layouts

Responsive across five size classes via `LocalSize.current` (`24 dp` outer corner radius):

- **Wide Thin (`w >= 300 dp`, `h < 170 dp` — main hero 4×1 / 5×1)**:
  - Padding: `18 dp` horizontal, `10 dp` vertical (`< 140 dp`) or `14 dp`.
  - Left column (`46%` inner width, clamped `146–220 dp`, anchored regardless of dots toggle):
    - Date leaf (`46 dp`, Android `ZoneId.systemDefault()`), weather icon (`19 dp`) + temp (`18 sp` bold, `°C`/`°F`/`K`) + weekday (`13 sp`), `2×15` dots (or full weekday + sky condition & daily high/low when dots are off), bold accent busy line, and `UT1 − UTC` (`10 sp`, soft) pinned at bottom.
  - Right column: Scrollable `LazyColumn` with vertically centered `FlightCard` (when active, full compact viewport height) followed by outlook (`12 sp`, soft), bold headline (`13 sp`), and upcoming event rows (`12 sp` normal title, `11 sp` soft meta).
- **Wide Medium (`w >= 300 dp`, `h 170–269 dp` — 4×2)**: Left column has leaf + weekday/temp, condition + high/low + place, busy count + `3×10` dots, and `UT1 − UTC`; right column has flight card, outlook, headline, and event rows with rounded icon badges.
- **Large (`w >= 300 dp`, `h >= 270 dp` — 4×3+)**: Left column holds leaf + full weekday, large weather + condition + place, busy count + `3×10` dots, AI/outlook summary, active `FlightCard`, and `UT1 − UTC`; right column is a full-height schedule list with rounded icon badges.
- **Tall (`w < 300 dp`, `h >= 220 dp`)**: Stacked top header (leaf + temp/weekday, busy count + full-width dots, and `UT1 − UTC` placed above the list so it never collides with scrolling rows) over a full-bleed scrollable brief.
- **Small (`w < 300 dp`, `h < 220 dp`)**: `2×2`/`3×2` square uses leaf + weather & `3×10` dots on top with scrollable brief below; tiny `2×1` shows compact `40 dp` leaf + temp/weekday and a single-strip flight alert or headline.
- **Dots & Markers**: 30 days (`2×15` or `3×10`, nested in 5-item `Row` chunks), Material You `primary` busy dots, `tertiary` personal birthday cakes/dots (excluding holiday calendars), `secondary` flight planes/dots, and hollow white ring for today.
- **Backgrounds**: Transparent, Solid color (Material You theme tone or custom color), or Tinted glass (Classic native tint or Liquid Glass optical bitmap with Fresnel specular rim, chromatic bezel dispersion, and IOR `1.00–2.42`, capped at `720 px` longest edge). Palette adapts ink automatically for light vs dark surfaces.
- **Flight context card**: Context-aware `FlightDetector` (inspects title, location, and description without persisting raw descriptions; supports space/hyphen flight numbers like `6E 850` / `FZ-442`; excludes courses/meetings/all-day events). Active from `T−3h` until landing with targeted WorkManager wakeups and semantic status badges (`SOON`, `ON TIME`, `+Nm LATE`, `CANCELLED`, `IN AIR`, `LANDED`).

## Settings (DataStore + Keystore)

Official Android 16 / Pixel Settings Material 3 Expressive screen using `dynamicDarkColorScheme` / `dynamicLightColorScheme`:

- **Background** (with live preview card when Solid or Tinted glass is active):
  - Transparent
  - Solid color (stored as `BLACK` for backwards compatibility): Use Android theme toggle + 4 live Material You tones (Surface, Primary, Secondary, Tertiary), or custom color picker.
  - Tinted glass: Classic vs Liquid Glass style, color picker, amount slider (`15%–90%`, default `55%`), and Refraction IOR slider (`1.00–2.42`, default `1.50` when Liquid Glass is active).
- **Display**:
  - Weather, Temperature unit (`Celsius °C`, `Fahrenheit °F`, `Kelvin K`), 30-day dot grid, Busy dot color, Birthday marker (`Cake icon` / `Simple dot`) + color, Flight marker (`Plane icon` / `Simple dot`) + color, UT1 − UTC offset.
- **Brief & sync**:
  - On-device AI summary (Gemini Nano) toggle + live status/download/regenerate row.
  - Summary length: Off, One line, Compact (3 items) or Full (6 items). Default Compact.
  - Refresh interval: 1, 3, 6 or 24 h. Default 3.
  - Include public holidays filter toggle.
  - Flight context card toggle + optional BYOK **Live flight status** provider/key dialog (Aviationstack, AeroDataBox via RapidAPI, or AirLabs; key stored encrypted in `SecretStore`).
- **Interactions**: Tap events to open (default on), Tap dots to open day (default off).
- **Weather location**: default "Madanpur Khadar", 28.53, 77.30 (edited in a validated dialog).

## Glance / Android notes

- Glance caps direct children per `Row` / `Column` at 10 (group dots in 5-item `Row` chunks and group left-column sections in `LargeLayout` / `WideMediumLayout` into sub-columns).
- Glance 1.1.1 maps `FontWeight.Medium` to `bold` on `Text`.
- `RemoteViews.setRemoteAdapter` only works on the top-level AppWidget `RemoteViews`, so do not nest a `ListView` inside `AndroidRemoteViews`.
- Do not override library-private Glance styles (e.g. `Glance.AppWidget.VerticalGrid`) to work around Glance limitations.

## Data sources

- Weather: Open-Meteo (`temperature_2m`, `weather_code`, `is_day`, daily `max`/`min`, `timezone=auto`).
- UT1 − UTC: USNO IERS `finals2000A.daily` (MJD cols 8–15, flag col 58, value cols 59–68; today −2..+10 linearly interpolated).
- Calendar: `CalendarContract.Instances` (`VISIBLE = 1`, next 31 days, `READ_CALENDAR`), deduplicated across synced accounts, tagging holiday/birthday calendars and flights.
- Live flight status (optional BYOK, HTTPS only): Aviationstack (`limit=10`), AeroDataBox (RapidAPI, date-scoped), or AirLabs—only polled during active `T−3h..landing` window (12 min TTL), matching scheduled departure within ±12 h and rejecting pre-departure `landed` legs so stale historical flights never override the calendar countdown.

## Roadmap (later rounds, not now)

1. Gmail & airline notification parsing (investigate access method first):
   - `play` flavour: Google Sign-In with `gmail.readonly` (restricted scope; test mode for personal use).
   - `fdroid` flavour: IMAP with an app password.
   - Parse airline delay / gate-change emails & notifications to update the flight card with zero external flight APIs.
2. AI summary fallbacks (Gemini Nano on-device is live):
   1. ~~Gemini Nano through ML Kit GenAI Prompt API (on-device; Pixel 10 supported).~~ (Done)
   2. Optional BYOK Google AI Studio Gemini key.
   3. Optional BYOK Claude or OpenAI key.
3. Store keys and passwords in encrypted storage only (`SecretStore` via Android Keystore AES-256-GCM).
4. A NotificationListener that refreshes the widget when a Gmail or airline notification arrives.
5. More context cards.
6. `play` and `fdroid` product flavours. The F-Droid build has no Play Services and no ML Kit.

## Rules

- Never hard-code or commit API keys, passwords or tokens.
- `local.properties`, `.idea/`, `.kotlin/`, and keystores stay out of git.
- Prefer small, verifiable changes and avoid brittle anti-patterns or private library overrides. Build after each fix.
