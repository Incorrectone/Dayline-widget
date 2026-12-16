# Dayline (package `dev.daybrief`): notes for the coding agent

Native Android home-screen widget (Kotlin, Jetpack Glance) branded **Dayline** (internal package `dev.daybrief` preserved for upgrade compatibility), with all options in an in-app Material 3 Expressive settings screen and a classic 2004-Firefox-inspired skeuomorphic globe/sunrise launcher icon (`@mipmap/ic_launcher`). Owner: one developer on Windows 11 with a Pixel 10 (Android 16) connected over wireless debugging.

## Status

- Version 0.1 compiles cleanly (`:app:assembleDebug` and `:app:lintVitalRelease`) and runs on the Pixel 10 with live weather, Open-Meteo US AQI, wind speed & compass direction, UT1 − UTC, deduplicated calendar events, holiday filtering, birthday & flight dot markers, on-device Gemini Nano summaries, responsive multi-size widget layouts, Glossy Glass with outward-projected 3D elements, active media & Pixel Now Playing alternating bubble, optional BYOK live flight status, and GitHub Actions APK builds (`.github/workflows/build-apk.yml`).
- Gradle 8.11.1 is a **local installation** at `C:\gradle\gradle-8.11.1` (Settings > Build Tools > Gradle > Distribution: Local installation). There is no `gradlew` or `gradle-wrapper.jar` locally; GitHub Actions uses `gradle/actions/setup-gradle@v4` with `gradle-version: '8.11.1'`.
- Gradle JDK: JetBrains Runtime 21 (Java 17 bytecode target). JVM 25 is too new for this Gradle.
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
| `data/Sources.kt` | `httpGet`; `WeatherSource` (Open-Meteo weather + wind + US AQI); `Ut1Source` (IERS finals2000A.daily); `CalendarSource` (deduplicated CalendarContract.Instances with holiday/birthday/flight metadata); `FlightStatusSource` (optional BYOK Aviationstack / AeroDataBox / AirLabs with stale-leg filtering) |
| `data/Snapshot.kt` | `Weather` (temp, sky, hi/lo, wind, AQI), `Ut1Point`, `Event`, `LiveFlightStatus`, `NowPlaying`, `Snapshot`; `SnapshotStore` JSON in SharedPreferences + `updateNowPlaying` |
| `data/Brief.kt` | `FlightDetector` + `Brief.build`: headline, AI or concise range outlook, rows, busy/birthday/flight day sets, flight card + live status matching |
| `data/AiBrief.kt` | On-device Gemini Nano summarizer via ML Kit GenAI Prompt API (`1.0.0`) with input fingerprinting and fallback |
| `data/NowPlayingListener.kt` | `NotificationListenerService` tracking active `MediaSessionManager` playback (`STATE_PLAYING`) + Pixel ambient Now Playing (`com.google.android.as` / `com.google.intelligence.sense` allowlist only) |
| `work/RefreshWorker.kt` | CoroutineWorker; keeps last good values (including AQI & fresh Now Playing); runs cached Gemini Nano & optional BYOK flight polling; schedules T−3h / 15 min flight wakeups |
| `widget/DayBriefReceiver.kt` | GlanceAppWidgetReceiver; `runNow` on first add |
| `widget/DayBriefWidget.kt` | Responsive Glance UI (`SizeMode.Exact`: WideThin, WideMedium, Large, Tall, Small); pre-reads `SettingsStore.read` in `provideGlance` to prevent transparent flashes; `BusyOrNowPlayingSlot` (`ViewFlipper`) and subtle scroll cues |
| `widget/GlassBackdrop.kt` | Material You solid & dot color resolution, luminance-adaptive `WidgetPalette`, `renderGlossyGlass` curved glass backdrop, and outward-projected 3D element renderers (`renderProjectedDot`, `renderProjectedIcon`, `renderProjectedTile`, `renderProjectedCard`, `renderProjectedPill`, `renderFlatPill`) |
| `ui/MainActivity.kt` | Edge-to-edge host activity (`enableEdgeToEdge()`); `runNow` in `onResume` |
| `ui/SettingsScreen.kt` | Material 3 Expressive Android Settings UI (dynamic color, collapsing `LargeTopAppBar`, grouped cards, dialogs, glass amount slider, AQI/Wind & Now Playing toggles, Gemini Nano download/status, BYOK flight key dialog) |
| `ui/ColorPickerDialog.kt` | Faithful Wide Thin (`4×1`) live widget preview card, Android theme tone picker, and custom HSV/Hex color picker with Material You option and curated presets |

Resources: `res/xml/day_brief_widget_info.xml` (target 4x1, min 250x60 dp, resizable, `updatePeriodMillis` 0), `res/layout/view_now_playing_flipper.xml` (`@RemoteView` `ViewFlipper` with `RelativeLayout` pill frames), and vector drawables `ic_sky_*`, `ic_dot_today`, `ic_dot_cake`, `ic_dot_plane`, `ic_chevron_down`, `ic_music_note`, `ic_setting_*`, `ic_mail`, `ic_event`, `ic_plane`, `ic_app`.

## Widget layouts

Responsive across five size classes via `LocalSize.current` (`24 dp` outer corner radius):

- **Wide Thin (`w >= 300 dp`, `h < 170 dp` — main hero 4×1 / 5×1)**:
  - Padding: `18 dp` horizontal, `10 dp` vertical (`< 140 dp`) or `14 dp`.
  - Left column (`46%` inner width, clamped `146–220 dp`, anchored regardless of dots toggle):
    - Date leaf (`46 dp`, Android `ZoneId.systemDefault()`), weather icon (`19 dp`) + temp (`18 sp` bold, `°C`/`°F`/`K`) + weekday (`13 sp`), `2×15` dots (or full weekday + sky condition & daily high/low when dots are off), `13 sp` bold busy line (alternating with the Now Playing bubble when active: 15 s / 5 s), and bottom footer row with `UT1 − UTC: −0.106 s` left + color-coded `AQI` & compact wind right.
  - Right column: Scrollable `LazyColumn` with vertically centered `FlightCard` + subtle `⌄ N upcoming` scroll hint on top when active, followed by outlook, headline, and compact event rows.
- **Wide Medium (`w >= 300 dp`, `170 dp <= h < 270 dp` — 4×2 / 5×2)**:
  - Left column (`42%`): Leaf + weekday/temp, sky/high-low, `AQI · wind`, place name, `13 sp` busy/Now Playing slot, `3×10` dots, `UT1 − UTC:` footer.
  - Right column: Scrollable `LazyColumn` with `FlightCard`, outlook, headline, and agenda rows with `28–33 dp` rounded calendar icon tiles.
- **Large (`w >= 300 dp`, `h >= 270 dp` — 4×3+ dashboard)**:
  - Left column (`44%`, grouped into sub-columns under Glance's 10-child cap): Leaf + full weekday, temp, sky/high-low, `AQI · wind`, place name, `13 sp` busy line + `3×10` dots, weighted scrollable `LazyColumn` prioritizing `FlightCard` first then dedicated `NowPlayingCard` (with Play/Pause and Stop `MediaControlAction` buttons), and permanently pinned `UT1 − UTC:` footer.
  - Right column: Full-height scrollable schedule (`outlook` moves to the top of the right column whenever a flight or Now Playing card uses the left space; otherwise stays on the left under the dots) + `headline` + icon-badged event rows.
- **Tall (`w < 300 dp`, `h >= 220 dp`)**:
  - Static header: Leaf + temp/weekday (with `AQI / wind` top-right when `innerW >= 165 dp`, or on its own compact line below the header when narrow), `13 sp` busy/Now Playing slot, `2×15` or `3×10` dots, and `UT1 − UTC:` above the scrollable `LazyColumn`.
- **Small (`w < 300 dp`, `h < 220 dp`)**:
  - Tiny (`h < 140 dp`, 2×1): Leaf + temp + `Thu` + color-coded `AQI` on top; scrollable `LazyColumn` below with `CompactFlightStrip` (with `⌄` cue), headline, and events.
  - Square (`2×2` / `3×2`): Leaf + temp/weekday + `3×10` dots on top, scrollable brief (`FlightCard` + `⌄ N upcoming` hint) in middle, `UT1 − UTC:` + `AQI · wind` footer.
- **30-day dots**: Sized smoothly (`maxDot` `6.8 dp` for 10-col, `6.2 dp` for 15-col, plus shadow margin in Glossy Glass). Defaults use Material You dynamic colors (`primary` busy dots, `tertiary` personal birthdays excluding holiday calendars, `secondary` flight markers, hollow ring for today).
- **Backgrounds**: Transparent, Solid color (Material You theme tone or custom color), or Tinted glass (Classic flat tint or **Glossy Glass** curved bevel backdrop with outward-projected 3D dots, shadow-lifted icons, raised glass calendar tiles, raised flight capsules, and raised status/Now Playing pills). Palette adapts ink automatically for light vs dark surfaces.
- **Now Playing**: `ViewFlipper` (3 identical Now Playing frames + 1 busy-count frame at `5000 ms` = **15 s / 5 s** ratio) inside `RelativeLayout` so the pill background stretches strictly to `np_content` bounds. Tapping opens the active media app or Pixel Now Playing history.
- **Flight context card**: Context-aware `FlightDetector` (inspects title, location, and description without persisting raw descriptions; supports space/hyphen flight numbers like `6E 850` / `FZ-442`; excludes courses/meetings/all-day events). Active from `T−3h` until landing with targeted WorkManager wakeups and semantic status badges (`SOON`, `ON TIME`, `+Nm LATE`, `CANCELLED`, `IN AIR`, `LANDED`).

## Glance / Android notes

- Always pre-read `SettingsStore.read(context)` inside `suspend fun provideGlance` before `provideContent` so `collectAsState(initial = initialSettings)` never renders frame 0 with default `Background.TRANSPARENT`.
- Glance caps direct children per `Row` / `Column` at 10 (group dots in 5-item `Row` chunks and group left-column sections in `LargeLayout` / `WideMediumLayout` into sub-columns).
- Glance 1.1.1 maps `FontWeight.Medium` to `bold` on `Text`.
- `RemoteViews.setRemoteAdapter` only works on the top-level AppWidget `RemoteViews`, so never nest a `ListView` inside `AndroidRemoteViews`. Pure `@RemoteView` layouts like `ViewFlipper` + `RelativeLayout` work cleanly inside `AndroidRemoteViews`.
- Inside `wrap_content` `FrameLayout`, Android skips re-measuring a single `match_parent` background `ImageView`; use `RelativeLayout` with `layout_alignStart/Top/End/Bottom` on the background `ImageView` instead.
- Do not override library-private Glance styles (e.g. `Glance.AppWidget.VerticalGrid`) to work around Glance limitations.

## Data sources

- Weather & Wind: Open-Meteo (`temperature_2m`, `weather_code`, `is_day`, `wind_speed_10m`, `wind_direction_10m`, daily `max`/`min`, `timezone=auto`).
- Air Quality: Open-Meteo Air Quality (`us_aqi`, `timezone=auto`, free, no key).
- UT1 − UTC: USNO IERS `finals2000A.daily` (MJD cols 8–15, flag col 58, value cols 59–68; today −2..+10 linearly interpolated).
- Calendar: `CalendarContract.Instances` (`VISIBLE = 1`, next 31 days, `READ_CALENDAR`), deduplicated across synced accounts, tagging holiday/birthday calendars and flights.
- Now Playing: Android `MediaSessionManager` (`STATE_PLAYING` / `STATE_BUFFERING`) + Pixel Android System Intelligence (`com.google.android.as` / `com.google.intelligence.sense`).
- Live flight status (optional BYOK, HTTPS only): Aviationstack (`limit=10`), AeroDataBox (RapidAPI, date-scoped), or AirLabs—only polled during active `T−3h..landing` window (12 min TTL), matching scheduled departure within ±12 h and rejecting pre-departure `landed` legs.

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
4. More context cards.
5. `play` and `fdroid` product flavours. The F-Droid build has no Play Services and no ML Kit.

## Rules

- Never hard-code or commit API keys, passwords or tokens.
- `local.properties`, `.idea/`, `.kotlin/`, and keystores stay out of git.
- Prefer small, verifiable changes and avoid brittle anti-patterns or private library overrides. Build after each fix.
