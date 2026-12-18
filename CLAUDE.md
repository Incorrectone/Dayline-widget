# Dayline (app ID `dayline.widget`, code package `dev.daybrief`): notes for the coding agent

Native Android home-screen widget (Kotlin, Jetpack Glance) branded **Dayline**, with all options in an in-app Material 3 Expressive settings screen and a classic 2004-Firefox-inspired skeuomorphic globe/sunrise launcher icon (`@mipmap/ic_launcher`). Owner: one developer on Windows 11 with a Pixel 10 (Android 16), connected over USB or wireless debugging. Repo: `Incorrectone/Dayline-widget` (`master`).

- **App IDs**: release `applicationId = "dayline.widget"` (since 2026-12-18, with the switch to signed releases); debug builds add `applicationIdSuffix = ".debug"` and the label "Dayline Debug" (`src/debug/res`), so both install side by side. The Kotlin package / `namespace` stays `dev.daybrief`. adb: `dayline.widget.debug/dev.daybrief.ui.MainActivity`, `run-as dayline.widget.debug` (demo mode and `run-as` need the debuggable build).
- **On the owner's phone**: the signed **Dayline** comes from Obtainium; the home-screen widgets are deliberately from **Dayline Debug**, so every `adb install` shows up on them. Don't suggest moving them to the release app.

## Status (as of 2026-12-18: v0.2.4 released: README sizes relabelled for 5 columns + four-columns image, "one-row widgets" Auto label; v0.2.3: short row dates on narrow schedules, full weekday on Medium; v0.2.2: 4-column widgets get the wide layouts; v0.2.1: row icons with cake / plane, next alarm, add-event button, flight-detector fix)

- **v0.2.0** is the first signed, versioned release (Obtainium-ready). The code compiles cleanly (`:app:assembleDebug`, `:app:assembleRelease`, `:app:lintVitalRelease`), is MIT-licensed (`LICENSE`), and runs on the Pixel 10 with:
  - Live Open-Meteo weather (`°C`/`°F`/`K`), US AQI (color-coded), and wind speed + 8-point compass bearing.
  - USNO IERS `UT1 − UTC:` offset (`UT1 − UTC: −0.106 s`), pinned cleanly across all layouts.
  - Deduplicated calendar events, public holiday filter, Material You 30-day dot matrix with personal birthday cakes & flight planes.
  - On-device Gemini Nano brief summaries (ML Kit GenAI Prompt `1.0.0`) with offline range-summary fallback.
  - Responsive 5-mode widget layouts (`WideThin`, `WideMedium`, `Large`, `Tall`, `Small`/`Tiny`) with subtle scroll cues (`ic_chevron_down`) on compact layouts.
  - **Glossy Glass** curved specular bevel backdrop + outward-projected 3D glass dots, shadow-lifted icons, flight capsules, and status/Now Playing pills (IOR slider removed; style accurately named **Glossy Glass**).
  - **Now Playing**: tracks active/paused `MediaSessionManager` playback + Pixel ambient Now Playing (`com.google.android.as` / `com.google.intelligence.sense` allowlist only). Alternates via `@RemoteView` `ViewFlipper` (15 s pill / 5 s busy count) on compact widgets & shorter Large (`h < 420 dp`), and renders a dedicated `NowPlayingCard` with **Play/Pause** & **Stop** (`MediaControlAction`) on tall Large (`h >= 420 dp`).
  - **Brief modes** (`Settings.briefMode`): `AUTO` is the default since 2026-12-18: `Content` resolves it per widget to `OFF` on `WIDE_THIN` (dots beside the date) and `SCROLL` on every other size; settings shows both "Dots on the side" and "Summary length" for it. Also the default background is Solid (`Background.BLACK`, Material You surface) so a first-time widget is visible on any wallpaper. `SCROLL` (scrollable `LazyColumn`), `SHORT` (non-scrolling `ShortBrief`: headline always, then as many outlook lines and whole event rows as fit the estimated height, never cut mid-row), and `OFF` (no brief; `NoBriefWideLayout` on wide sizes, details/centered header on Tall/Small). With `OFF`, `dotsBeside` (default on) moves a `spacious` 30-day grid to the right side; spare height expands the Now Playing pill into the full `NowPlayingCard`.
  - **Tap / long-press**: tapping the widget opens Google Calendar at today (`calendarTodayIntent`; falls back to the app until calendar access is granted). Settings live in the launcher's long-press edit/pencil entry (`android:configure` + `widgetFeatures="reconfigurable|configuration_optional"`); the launcher icon still opens them too.
  - **Google AI Studio (BYOK) summaries** (`data/CloudBrief.kt`): `Settings.aiEngine` = `ON_DEVICE` (default) / `AUTO` (Nano, cloud fallback) / `CLOUD` (cloud, Nano fallback). Key in `SecretStore.KEY_GEMINI_API`, sent only as the `x-goog-api-key` header. No default model: the person picks `Settings.cloudModel` from the live `ListModels` list (`isUsableTextModel` filter; `-latest` aliases first, then stable, then preview). Yellow privacy note in settings whenever a cloud engine is selected.
  - Optional BYOK live flight status (Aviationstack, AeroDataBox via RapidAPI, AirLabs) stored in Android Keystore (`AES-256-GCM`) with stale-leg filtering.
  - Event row icons (calendar tile with a cake / plane inside for birthdays / flights), the next alarm on the AQI/wind line, and an optional add-event "+" on Large (details under Widget layouts).
  - Automated GitHub Actions builds of a **signed release APK** (`.github/workflows/build-apk.yml`): rolling `latest` prerelease (`Dayline-latest.apk`) on every push to `master`, and a versioned release (`Dayline-vX.Y.Z.apk`) for each pushed `v*` tag (what Obtainium follows). Signing comes from repo secrets `DAYLINE_KEYSTORE_BASE64`, `DAYLINE_KEYSTORE_PASSWORD`, `DAYLINE_KEY_ALIAS`, `DAYLINE_KEY_PASSWORD` (locally: env vars or `dayline.keystore` / `dayline.keystorePassword` / `dayline.keyAlias` / `dayline.keyPassword` in `local.properties`). `versionCode` = run number + 100, `versionName` = tag without `v` (or `dev-<run>-<sha>`). Releases fail rather than ship unsigned. Never commit the keystore or its passwords. To release: bump nothing in code, just `git tag v0.2.0 && git push origin v0.2.0`.
- Gradle 8.11.1 is a **local installation** at `C:\gradle\gradle-8.11.1` (Settings > Build Tools > Gradle > Distribution: Local installation). There is no `gradlew` or `gradle-wrapper.jar` locally; GitHub Actions uses `gradle/actions/setup-gradle@v4` with `gradle-version: '8.11.1'`.
- Gradle JDK: JetBrains Runtime 21 (Java 17 bytecode target). JVM 25 is too new for this Gradle. Android Studio's bundled `jbr` is now JDK 25 (fails with an error that just prints `25.0.x`); CLI builds use the JBR 21 in `%USERPROFILE%\.jdks\jbr-21.0.13.1`:
  `JAVA_HOME=$HOME/.jdks/jbr-21.0.13.1 /c/gradle/gradle-8.11.1/bin/gradle :app:assembleDebug :app:lintVitalRelease`
- **Unit tests** (JUnit 4, plain JVM, `app/src/test/java/dev/daybrief/data/`): `FlightDetectorTest`, `BriefTest`, `Ut1SourceTest`, `FlightStatusParsingTest`, `AiTextTest` (36 tests). Run `:app:testDebugUnitTest` (same JBR 21 command as below); CI runs them in `.github/workflows/tests.yml` (the README "Tests" badge). `unitTests.isReturnDefaultValues = true` silences `android.util.Log`; `org.json:json` is a test dependency because `android.jar` only has stubs. Network code keeps parsing in testable `internal fun parse…(body, …)` (`Ut1Source.parseUsno` / `parseIersCsv`, `FlightStatusSource.parseAviationstack` / `parseAeroDataBox` / `parseAirLabs`): keep it that way, and add a test with each detector or parser fix.
- On-device check: `adb install -r app/build/outputs/apk/debug/app-debug.apk` (updates Dayline Debug), then `adb exec-out screencap -p`. The Pixel can appear over USB and/or wireless TLS (the TLS serial changes); pin one with `ANDROID_SERIAL=<serial from adb devices>`. The owner uses the phone during sessions: check which app is in front before scripted taps.

## Language & location (added 2026-12-18)

- **Language** (`Settings.language`: `SYSTEM` default / `ENGLISH` / `GERMAN`; `data/Language.kt`). All visible text lives in `res/values/strings.xml` + `res/values-de/strings.xml` (lint fails on a missing translation). Add a language = new `AppLanguage` entry + `values-xx/strings.xml`.
  - Only Dayline's own words are translated (labels, weather, flight status, busy count, headline connectors, dates). **Calendar event titles, locations and calendar names are the person's text: never translate or rewrite them.** The AI prompt says to keep event titles as written when writing in another language.
  - Settings UI: `MainActivity.attachBaseContext` wraps resources in the chosen locale (sync DataStore read), so dialogs follow too; changing language calls `recreate()`. Widget/brief/worker use `L10n.of(context, settings)` (widget: `LocalL10n` + `tr()`; `busyWords`/`skyWord`/`windText`/`buildFlightDisplay` are `@Composable`). Date patterns are translatable resources (`pattern_row_date`, `pattern_day_month`; `LLL`/`LLLL` for the standalone month).
  - Phone language Dayline lacks: yellow note under Language with a "Write AI summaries in <language>" switch (`aiInPhoneLanguage`) and a language picker; `Lang.aiLocale` decides the AI language and is part of `AiBrief.engineTag` (cache key).
- Default manual place is Times Square (40.76, −73.99); never commit a personal location as a default.
- **Location** (`Settings.locationMode`: `MANUAL` default / `LIVE`; `data/DeviceLocation.kt`). Live = `ACCESS_COARSE_LOCATION` via platform `LocationManager` (no Play Services), rounded to 2 decimals, reverse-geocoded (`Geocoder`, app language) and stored in `liveLat`/`liveLon`/`livePlace`, separate from the manual place; use `weatherLat`/`weatherLon`/`weatherPlace`. The worker refreshes it before fetching weather; without the optional `ACCESS_BACKGROUND_LOCATION` it only updates while the app is open. Background location needs a Play declaration if this ever ships there.

## README images & picker previews (last refreshed 2026-12-18)

- All README images (`docs/images/hero-glossy-glass.png`, `styles-and-layouts.png`, `brief-modes.png`, `four-columns.png`) and the picker previews (`res/drawable-nodpi/preview_{wide,medium,large}.png`) are **real device screenshots in demo mode** (`widget/DemoMode.kt`): made-up San Francisco / LH 455 / "Sarà Perché Ti Amo" data, settings overridden per shot. Demo mode only works in debuggable builds while `files/demo.properties` exists (create with `adb push` + `run-as … cp`; delete with `run-as dayline.widget.debug rm files/demo.properties`). Keys are documented in `DemoMode.kt`.
- All images were refreshed for v0.2.1 (row tiles with cake / plane, next alarm `07:00`). Hero = Wide (Solid, Auto) + Medium (Glossy, Scroll) + Wide with flight + Large (Glossy, flight); `large-dashboard.png` was dropped (the hero has the Large). Previews use the defaults (Solid, Auto) at 2/3 scale with transparent corners. The owner mostly uses the 5-column grid: hero / styles / brief-modes show 5-wide widgets captioned with their real sizes (5×1, 5×2, 5×5, Tall 2×4, Small 3×1, Tiny 2×1; row pitch 271 px, 1 row = 229 px), and `four-columns.png` shows 4×1 / 4×2 / 4×3 / 4×5 from pages 4–5. The README is kept short on purpose: one-line feature table, details in `<details>` blocks.
- Demo keys include `language=SYSTEM|ENGLISH|GERMAN`, `briefMode=AUTO|SCROLL|SHORT|OFF`, `flight=true`, `nowPlaying=false`, `alarm=07:00`, `addEvent=true`. Widget content-desc is the localized picker label (`Wide/Medium/Large`, `Breit/Mittel/Groß`): match all of them when cropping.
- Capture flow: push properties → open the app (refresh) → HOME → per page, dump UI, **skip the page unless only the launcher (no `com.android.systemui` shade) is on screen**, crop each `AppWidgetHostView` by its localized picker label, mask 24 dp (≈63 px) rounded corners, compose with PIL. Never save a screenshot that could show notifications or personal data; always remove the demo file afterwards.
- Picker: three receivers share `DayBriefWidget` — `DayBriefReceiver` ("Wide", 4×1, name kept so placed widgets survive), `DayBriefMediumReceiver` ("Medium", 4×2), `DayBriefLargeReceiver` ("Large", 4×3), each with its own `xml/day_brief_widget*_info.xml`, label, description and `previewImage`. Lawnchair sizes entries from `minHeight` (+ padding), not `targetCellHeight`: Wide needs `minHeight="40dp"` to list as 4×1.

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
| JUnit / org.json (tests) | 4.13.2 / 20240303 |
| DataStore Preferences | 1.1.1 |
| Compose BOM | 2024.12.01 |
| core-ktx / activity-compose / lifecycle-runtime-compose | 1.15.0 / 1.9.3 / 2.8.7 |

Versions are pinned in `gradle/libs.versions.toml`. Keep AGP compatible with Gradle 8.11.1.

## Files (`app/src/main/java/dev/daybrief/`)

| File | Role |
| --- | --- |
| `DayBriefApp.kt` | Application; schedules `RefreshWorker` with the saved refresh interval |
| `data/Settings.kt` | `Settings` data class (incl. `briefMode` (default `AUTO`), `dotsBeside`, `language`, `aiInPhoneLanguage`, `locationMode` + `live*` fields, `showAlarm`, `addEventButton`; background default Solid), enums with `@StringRes` labels (`Background`, `GlassStyle`, `ThemeTone`, `BirthdayStyle`, `FlightMarkerStyle`, `FlightProvider`, `TempUnit`, `AiEngine`, `BriefMode`, `SummaryLength`, `LocationMode`), `SettingsStore` (DataStore) |
| `data/SecretStore.kt` | Hardware-backed Android Keystore (AES-256-GCM) encrypted storage for BYOK API keys and credentials |
| `data/Sources.kt` | `httpGet`; `WeatherSource` (Open-Meteo weather + wind + US AQI); `Ut1Source` (IERS finals2000A.daily); `CalendarSource` (deduplicated CalendarContract.Instances with holiday/birthday/flight metadata); `FlightStatusSource` (optional BYOK Aviationstack / AeroDataBox / AirLabs with stale-leg filtering) |
| `data/Snapshot.kt` | `Weather` (temp, sky, hi/lo, wind, AQI), `Ut1Point`, `Event`, `LiveFlightStatus`, `NowPlaying` (`isPlaying`, `isControllable`, `sourcePackage`), `Snapshot`; `SnapshotStore` JSON in SharedPreferences + `updateNowPlaying` |
| `data/Brief.kt` | `FlightDetector` (`ROUTE_ONLY`, year guard) + `Brief.build(…, L10n)`: headline, AI or concise range outlook, rows (capped, `upcomingCount`), busy/birthday/flight day sets, flight card + live status matching; `Brief.isBirthday` |
| `data/AiBrief.kt` | On-device Gemini Nano summarizer via ML Kit GenAI Prompt API (`1.0.0`); shared `SYSTEM_RULES` / `buildPrompt` / `cleanOutput` / `upcomingEvents`; `inputKey(..., engineTag)` cache key (engine + model + AI language, so switching any regenerates) |
| `data/Language.kt` | `AppLanguage`, `Lang` (`uiLocale`, `aiLocale`, `context`, `nativeName`), `L10n` (localized strings + locale for widget/brief/worker) |
| `data/DeviceLocation.kt` | Optional Live location: coarse `LocationManager` fix, rounded, reverse-geocoded, stored in `liveLat`/`liveLon`/`livePlace` |
| `data/CloudBrief.kt` | Google AI Studio REST client: `listModels` (filtered, sorted `CloudModel`s), `summarize` (thinking-off first, retry with thinking on + 2048 tokens on 400 or empty reply), `describe` (human error text), `CloudStatus` persisted in `cloud_ai_status` prefs |
| `data/NowPlayingListener.kt` | `NotificationListenerService` tracking active/paused `MediaSessionManager` playback + Pixel ambient Now Playing (`com.google.android.as` / `com.google.intelligence.sense` allowlist only), plus `dispatchMediaCommand` (Play/Pause/Stop with `AudioManager` fallback and `stoppedKey` dismissal) |
| `work/RefreshWorker.kt` | CoroutineWorker; Live location first, keeps last good values (weather tied to `weatherLoc`), cached AI (skipped when Brief is Off), optional BYOK flight polling; `saveRefresh` keeps the newest Now Playing; schedules the boundary wakeup (midnight / next event end) and T−3h / 15 min flight wakeups after redrawing |
| `widget/DayBriefReceiver.kt` | `open` GlanceAppWidgetReceiver (`runNow` on first add) + `DayBriefMediumReceiver` / `DayBriefLargeReceiver` picker entries |
| `widget/DemoMode.kt` | Debug-only screenshot mode: made-up snapshot + settings overrides from `files/demo.properties`; fake alarm (`alarmAt`) so screenshots never show the real one |
| `widget/SystemChangeReceiver.kt` | Redraws on `NEXT_ALARM_CLOCK_CHANGED`; full refresh on time / time-zone changes |
| `widget/DayBriefWidget.kt` | Responsive Glance UI (`SizeMode.Exact`: WideThin, WideMedium, Large, Tall, Small); pre-reads `SettingsStore.read` in `provideGlance` to prevent transparent flashes; `BusyOrNowPlayingSlot` (fixed `SLOT_H` slot: text / pill / `ViewFlipper`), `NowPlayingCard` (+ `iconOnly` buttons < 170 dp) + `MediaControlAction`, `ShortBrief`, `EventRow` + `rowSymbol` / `rememberRowIcons` (row icons), `textW` / `fontScale` / `ut1TextW` (shared text-width estimates), `LocalL10n` / `LocalAlarm`, `AqiWindRow(roomDp)`, add-event "+" overlay, Brief-Off composables (`NoBriefWideLayout`, `WideThinOneColumn`, `WideThinWeather`, `DetailsPanel`, `DotsPanel`), `TinyHeader`, and subtle scroll cues |
| `widget/GlassBackdrop.kt` | Material You solid & dot color resolution, luminance-adaptive `WidgetPalette`, `renderGlossyGlass` curved glass backdrop, and outward-projected 3D element renderers (`renderProjectedDot`, `renderProjectedIcon`, `renderProjectedCard`, `renderProjectedPill`, `renderFlatPill`) |
| `ui/MainActivity.kt` | Edge-to-edge host activity (`enableEdgeToEdge()`); applies the language in `attachBaseContext`; `runNow` in `onResume`; also the widget's configure activity (answers `ACTION_APPWIDGET_CONFIGURE` with `RESULT_OK`) |
| `ui/SettingsScreen.kt` | Material 3 Expressive Android Settings UI (dynamic color, collapsing `LargeTopAppBar` titled "Dayline", grouped cards, dialogs, glass amount slider, Language section + unsupported-language note, Brief mode dialog + "Dots on the side" (Off/Auto) and "Summary length" (hidden only for Off), AQI/Wind, Next alarm & Now Playing toggles + Notification Access row, Gemini Nano download/status, BYOK flight key dialog, add-event button switch, Location source (Manual / Live + background step)) |
| `ui/CloudAiDialogs.kt` | `GeminiKeyDialog` (add/replace/remove key) and `GeminiModelDialog` (live filtered model list, radio picker) |
| `ui/ColorPickerDialog.kt` | Faithful Wide Thin (`4×1`) live widget preview card (shown for all background modes), Android theme tone picker, and custom HSV/Hex color picker with Material You option and curated presets |

Resources: `res/values/strings.xml` + `res/values-de/strings.xml` (all UI text; `src/debug/res/values/strings.xml` renames the debug app), `res/xml/day_brief_widget_info.xml` (target 4x1, min 250x60 dp, resizable, `updatePeriodMillis` 0, `configure` = `MainActivity`, `reconfigurable|configuration_optional`), `res/layout/view_now_playing_flipper.xml` (`@RemoteView` `ViewFlipper` filling the `20 dp` slot, with `20 dp` `RelativeLayout` pill frames; content padding set at runtime), `mipmap-*` + `mipmap-anydpi-v26/ic_launcher*.xml` + `drawable-nodpi/ic_launcher_foreground.png` + `values/colors.xml` (`#0C1429` classic globe/sunrise icon), and vector drawables `ic_sky_*`, `ic_dot_today`, `ic_dot_cake`, `ic_dot_plane`, `ic_chevron_down`, `ic_music_note`, `ic_media_play`, `ic_media_pause`, `ic_media_stop`, `ic_setting_*` (incl. `ic_setting_language`), `ic_alarm`, `ic_add`, `ic_mail`, `ic_event` (event rows, settings preview), `ic_plane`.

## Widget layouts

Responsive across five size classes via `LocalSize.current` (`24 dp` outer corner radius). Every layout receives `contentH` (needed by Short/Off height budgeting).

- **Width classes**: the wide layouts start at `WIDE_MIN_W = 250 dp` (the picker's `minWidth`). On the owner's 5-column Lawnchair grid a 4-wide widget is only **299.4 dp** (786 px), 5-wide 378 dp, 3-wide 220 dp; it used to be 300 dp, which sent every 4-wide widget to Tall/Small. The launcher has 5 home pages: 1 = Wide 4×1 (5-wide), 2 = 5-wide 4×1 + tall Large, 3 = 5-wide 4×2 + Tall / Small / Tiny, 4 = 4-wide Wide / Medium / Large (4×3, 294 dp tall), 5 = one tall 4-wide Large (603 dp). Check both widths after layout changes.
- **Narrow parts by measured width** (not by size class): `FLIGHT_CARD_MIN_W = 165 dp` (narrower cards put the badge on its own line; narrow + `compactLines` on the 4×1 also drops the title, which repeats the number), `ROW_TILE_MIN_W = 150 dp` (narrower schedules use the bare 14 dp row icon instead of the calendar tile), the Now Playing label shrinks 10 → 8 sp to fit, and row dates drop the weekday (`BriefRow.metaShort`, `pattern_row_date_short`: `Dec 19 · 08:00`) when `EventRow(widthDp)` estimates the full `Sat, Dec 19 · 08:00` won't fit, so the time is never cut. Wide Medium shows the full weekday (`Friday`) beside the leaf when it fits, else `Fri`. Large puts the flight card on the left only if it fits under the dots (`flightOnLeft`: `contentH − 214 dp ≥` card height); otherwise it goes on top of the schedule (short 4×3 at any width).

- **Busy / Now Playing slot (all layouts)**: always a fixed `SLOT_H = 20 dp` row with `SLOT_GAP_TOP = 6 dp` above and `SLOT_GAP_BOTTOM = 4 dp` before the dots, so text, pill and flipper never shift neighbours. Pill bitmaps are rendered at `20 dp`; projected (Glossy) pills lift content `2 dp` off the baked shadow.

- **Wide Thin (`w >= 250 dp`, `h < 170 dp` — main hero 4×1 / 5×1)**:
  - Padding: `18 dp` horizontal, `5 dp` vertical (`< 100 dp`, a one-row 4×1 is ~87 dp), `8 dp` (`< 140 dp`) or `12 dp`. When `contentH < 84 dp` the left column goes tight (40 dp leaf, 2 dp gap) and drops the busy text line if it still won't fit above the UT1/AQI footer (a playing song keeps its pill).
  - Left column (`46%` inner width, clamped `146–220 dp`, anchored regardless of dots toggle):
    - Date leaf (`46 dp`, Android `ZoneId.systemDefault()`), weather icon (`19 dp`) + temp (`18 sp` bold, `°C`/`°F`/`K`) + weekday (`13 sp`), `2×15` dots (or full weekday + sky condition & daily high/low when dots are off), `13 sp` bold busy line (alternating with compact `20 dp`-capped Now Playing bubble when playing: 15 s / 5 s), and bottom footer row with `UT1 − UTC: −0.106 s` left + color-coded `AQI` & compact wind right (both `9 sp`, both **regular** weight when sharing the row: bold glyphs sit ~1 px lower and look misaligned).
  - Right column: Scrollable `LazyColumn` with vertically centered `FlightCard` + subtle `⌄ N upcoming` scroll hint on top when active, followed by outlook, headline, and compact event rows.
- **Wide Medium (`w >= 250 dp`, `170 dp <= h < 270 dp` — 4×2 / 5×2)**:
  - Padding: `18 dp` horizontal, `12 dp` vertical (`< 215 dp`) or `15 dp`.
  - Left column (`42%`): compact Leaf (`40 dp`) + weekday/temp, sky/high-low, `AQI · wind`, place name, `13 sp` busy/Now Playing slot, `3×10` dots, pinned `UT1 − UTC:` footer.
  - Right column: Scrollable `LazyColumn` with `FlightCard`, outlook, headline, and agenda rows led by row icons (see Event row icons).
- **Large (`w >= 250 dp`, `h >= 270 dp` — 4×3+ dashboard)**:
  - Padding: `18 dp` horizontal, `13 dp` vertical (`< 340 dp`) or `16 dp`.
  - Left column (`44%`, grouped into sub-columns under Glance's 10-child cap):
    - Leaf + full weekday, temp, sky/high-low, `AQI · wind`, place name.
    - When `h < 420 dp` (shorter `4×3`): `BusyOrNowPlayingSlot` alternates the compact Now Playing pill with `13 sp` busy count above `3×10` dots so `FlightCard` gets full lower-left space.
    - When `h >= 420 dp` (tall `4×4`/`4×5+`): `13 sp` busy count stays permanently above `3×10` dots, and a dedicated `NowPlayingCard` (with **Play/Pause** and **Stop** controls) renders below `FlightCard`.
    - Weighted scrollable `LazyColumn` prioritizes `FlightCard` first then `NowPlayingCard`, above a permanently pinned `UT1 − UTC:` footer.
  - Right column: Full-height scrollable schedule (`outlook` moves to the top of the right column whenever a flight or dedicated Now Playing card uses the left space; otherwise stays on the left under the dots) + `headline` + event rows led by row icons.
- **Tall (`w < 250 dp`, `h >= 220 dp`)**:
  - Static header: Leaf + temp/weekday (with `AQI / wind` top-right when `innerW >= 165 dp`, or on its own compact line below the header when narrow), `13 sp` busy/Now Playing slot, `2×15` or `3×10` dots, and `UT1 − UTC:` above the scrollable `LazyColumn`. Short budgets against `headerEstH`.
- **Small (`w < 250 dp`, `h < 220 dp`)**:
  - Tiny (`h < 140 dp`) via `TinyHeader`: narrowest (`innerW < 165 dp`) shows only Leaf + temp/`Thu` + an `AQI · wind` line (no brief; an active flight swaps in `CompactFlightStrip`). Wider tiny: AQI (`11 sp` bold) + wind stacked at the right edge of the header, then the scrollable brief (Short: one headline line; Off: header only, centered).
  - Square (`2×2` / `3×2`): Leaf + temp/weekday + `3×10` dots on top, scrollable brief (`FlightCard` + `⌄ N upcoming` hint) in middle, `UT1 − UTC:` + `AQI · wind` footer.
- **30-day dots**: Every day gets an equal-width cell (`cellW = room / cols`) so the grid spreads edge to edge and columns stay aligned even under the larger cake/plane icons; dot `maxDot` `6.8 dp` (10-col) / `6.2 dp` (15-col) plus Glossy shadow margin. `spacious = true` (Brief Off side panel / Tall Off) uses `dot = 0.6 × cellW` (≤ `13 dp`) with row gaps equal to column gaps. Defaults use Material You dynamic colors (`primary` busy dots, `tertiary` personal birthdays excluding holiday calendars, `secondary` flight markers, hollow ring for today).
- **Brief Off layouts**:
  - Wide sizes, `dotsBeside`: left = `DayHead` without dots + `DetailsPanel` (sky + range, AQI/wind, place; flight card or, in short panels, `CompactFlightStrip`; UT1 pinned bottom; centered on 4×2+). Right = `DotsPanel` (busy/Now Playing slot over a 3×10 or 2×15 spacious grid, plus `NowPlayingCard` when it fits).
  - 4×1 with `dotsBeside`: left is leaf + `☁ 12°C Fri` over today's `19° / 10°` range (weekday stays beside the temperature, not on the busy line, which swaps with the pill), sized from text length; an active flight joins the footer as `✈ LH 455 · ON TIME · Gate G94` (status colour), shedding the wind unit, then UT1, then the gate when the row is too long (10 sp ≈ 4.8 dp a character regular, 6 dp bold); the grid starts right after it (`DotsPanel(flushEnd = true)` widens the grid by the dots' cell margin so the last dot ends exactly above the footer's right edge), and the UT1 · AQI/wind footer runs along the whole bottom.
  - Wide sizes, dots not beside: dots stay under the date; `DetailsPanel` (large) takes the right. 4×1 special cases: dots on → left `DayHead` + slot + UT1, right `WideThinWeather`; dots off → `WideThinOneColumn` (one centered group: leaf beside `☁ temp  hi/lo` · `Weekday · Sky · Place` · `AQI · wind · UT1` · pill/flight), each fact shown once.
  - Tall: header + details float as one vertically centered group; `NowPlayingCard` (icon-only buttons when narrow) replaces the pill when it fits. Small square: centered `DetailsPanel` between header and footer.
- **Backgrounds**: Transparent, Solid color (Material You theme tone or custom color), or Tinted glass (Classic flat tint or **Glossy Glass** curved bevel backdrop with outward-projected 3D dots, shadow-lifted icons, raised flight capsules, and raised status/Now Playing pills). Palette adapts ink automatically for light vs dark surfaces.
- **Event row icons**: Large/Medium rows keep the calendar tile (Glossy `renderProjectedTile` 33 dp + 8, or a flat 28 dp ink-10 % tile + 10); compact rows a bare 14 dp icon + 7. The symbol inside follows the dot grid (`rowSymbol`): `ic_dot_cake` in the birthday colour for personal birthdays, `ic_dot_plane` in the flight colour for flights, `ic_event` otherwise; when the grid uses plain dots for those, the calendar is tinted in that colour instead. `rememberRowIcons` builds the shared bitmaps once per list. The owner prefers the tiles: don't swap them for bare marks again.
- **Next alarm**: `AlarmManager.nextAlarmClock` (no permission, any clock app), shown on the AQI/wind line as `⏰ 07:00` when it rings within 24 h (`Settings.showAlarm`, default on; `LocalAlarm`), in the phone's 12/24-hour format (`DateFormat.is24HourFormat`). Each `AqiWindRow` gets a `roomDp` budget: it first shortens the wind to `W 14` (no unit), then drops the alarm rather than clipping (alone on the line it always shows, so a reserved line is never empty). The boundary wakeup also fires as the next alarm crosses the 24 h mark. `SystemChangeReceiver` redraws on `NEXT_ALARM_CLOCK_CHANGED`, restarts the refresh on a zone change, and on `TIME_SET` (sent on every network time sync on some carriers) uses `runNow(policy = KEEP)` so a running refresh isn't cancelled. Demo mode shows no real alarm (`alarm=07:00` key fakes one).
- **Add-event "+"**: Large only, `Settings.addEventButton` (default off, easy to mistap): bottom-right `ADD_BUTTON` (36 dp) circle opening `ACTION_INSERT` on `Events.CONTENT_URI`, prefilled with the next full hour (1 h long); the schedule gets `bottomClearance` (a trailing spacer, and less Short height) so the last row scrolls clear of it. Demo key `addEvent=true`.
- **Flight context card**: Context-aware `FlightDetector` (inspects title, location, and description without persisting raw descriptions; supports space/hyphen flight numbers like `6E 850` / `FZ-442`; excludes courses/meetings/all-day events). A bare route counts only when it is the whole title or location (`ROUTE_ONLY`), and a dashed one (`ENG - OPS`, `CEO – CFO`) only with a flight number; `→` / `->` / `to` count alone. Elsewhere a route only adds to other signs ("flight", an airline, a flight number), so "CEO - CFO lunch" isn't a flight. No airport list (it would miss real airports and still contain acronyms). A 4-digit year after an airline code ("UK 2026 offsite") isn't a flight number unless something else says flight ("flight", an aviation word, a route); next to a bare route it needs "flight" or an aviation word. Active from `T−3h` until landing with targeted WorkManager wakeups and semantic status badges (`SOON`, `ON TIME`, `+Nm LATE`, `CANCELLED`, `IN AIR`, `LANDED`).

## Glance / Android notes

- Always pre-read `SettingsStore.read(context)` inside `suspend fun provideGlance` before `provideContent` so `collectAsState(initial = initialSettings)` never renders frame 0 with default `Background.TRANSPARENT`.
- Glance caps direct children per `Row` / `Column` at 10 (group dots in 5-item `Row` chunks and group left-column sections in `LargeLayout` / `WideMediumLayout` into sub-columns).
- Glance 1.1.1 maps `FontWeight.Medium` to `bold` on `Text`.
- Glance cannot measure text: Short/Off fitting uses height/width estimates scaled by `fontScale` (`ceil(chars × charWidth / width)` lines, ~16 dp per 12 sp line). Keep estimates conservative so nothing is cut mid-row.
- Glance `Text` keeps font padding while the flipper's TextViews use `includeFontPadding=false`; wrapping both in the fixed `SLOT_H` box keeps them visually centered alike.
- `RemoteViews.setRemoteAdapter` only works on the top-level AppWidget `RemoteViews`, so never nest a `ListView` inside `AndroidRemoteViews`. Pure `@RemoteView` layouts like `ViewFlipper` + `RelativeLayout` work cleanly inside `AndroidRemoteViews`.
- Inside `wrap_content` `FrameLayout`, Android skips re-measuring a single `match_parent` background `ImageView`; use `RelativeLayout` with `layout_alignStart/Top/End/Bottom` on the background `ImageView` instead.
- Glance `ActionCallback` classes (`MediaControlAction`) must be top-level `public` with a public no-arg constructor to avoid `NoSuchMethodException`.
- Refresh rules (from the 2026-12-18 bug pass): `runCatching`/`catch (Throwable)` also catch cancellation, so the worker calls `currentCoroutineContext().ensureActive()` before saving and cloud failures rethrow `CancellationException` (not `coroutineContext`: `CoroutineWorker` has a deprecated property of that name). Re-enqueueing unique work with `REPLACE` cancels a running copy of itself, so `scheduleBoundaryWakeup` / `scheduleFlightWakeup` run after `refreshAll`. Saves go through `SnapshotStore.saveRefresh`, which keeps the Now Playing track stored *now*. The boundary wakeup redraws at local midnight or the end of today's next timed event.
- Calendar read: up to 250 instances, skipping `STATUS_CANCELED` and declined (`SELF_ATTENDEE_STATUS`); brief rows capped at 120 (`upcomingCount` keeps the real total). Timed event ends are exclusive. Weather/AQI carry the `weatherLoc` they were fetched for and never show for another place; AQI carries over for at most 6 h. Brief Off skips AI generation.
- Do not override library-private Glance styles (e.g. `Glance.AppWidget.VerticalGrid`) to work around Glance limitations.

## Gemini API (AI Studio) findings — probed live 2026-12-17

- `ListModels` is **not** a list of usable models. With a newer key: `gemini-2.5-*` and `gemini-4-argon` return 404 "no longer available to new users"; Pro models, `gemini-4-carbon`, `gemini-4-neon` and `gemini-omni-*` return 429 `RESOURCE_EXHAUSTED` (no free-tier quota); `*-transcribe*` rejects system instructions (400); `gemini-4-hydrogen` intermittently returns 200 with empty text or 503 "high demand". `describe()` turns each into a row message; the worker falls back (Nano / deterministic outlook).
- Fast and reliable for the one-line outlook: `gemini-flash-lite-latest`, `gemini-3.1-flash-lite`, `gemini-3-flash-preview`, `gemini-3.5-flash-lite` (~1–6 s). Larger Flash models (3.5–3.8, `gemini-flash-latest`) think for 30–75 s even with `thinkingBudget: 0`: generation uses a 150 s read timeout (it runs in the worker); listing uses 20 s.
- Some models reject `thinkingBudget: 0` (400) or accept it and still spend the whole token cap (empty text): both trigger the single retry. A Google AI Pro subscription does not include Gemini API quota; the key uses AI Studio's own free tier.
- For local testing the key lives in a gitignored `.env` (`GEMINI_API_KEY=`); never print or commit it.

## Data sources

- Weather & Wind: Open-Meteo (`temperature_2m`, `weather_code`, `is_day`, `wind_speed_10m`, `wind_direction_10m`, daily `max`/`min`, `timezone=auto`).
- Air Quality: Open-Meteo Air Quality (`us_aqi`, `timezone=auto`, free, no key).
- UT1 − UTC: USNO IERS `finals2000A.daily` (MJD cols 8–15, flag col 58, value cols 59–68; today −2..+10 linearly interpolated). Fallback when USNO is down: IERS data centre `datacenter.iers.org/data/csv/finals2000A.daily.csv` (same series; `;`-separated, column 14 `final`/`prediction`, column 15 UT1−UTC). IERS has no plain `.daily` file (404).
- Calendar: `CalendarContract.Instances` (`VISIBLE = 1`, next 31 days, `READ_CALENDAR`), deduplicated across synced accounts, tagging holiday/birthday calendars and flights.
- Now Playing: Android `MediaSessionManager` (`STATE_PLAYING` / `STATE_BUFFERING` / `STATE_PAUSED`) + Pixel Android System Intelligence (`com.google.android.as` / `com.google.intelligence.sense`).
- Brief summaries (optional BYOK cloud): Google AI Studio `generativelanguage.googleapis.com/v1beta` `models` (list) and `models/{id}:generateContent`, only when `aiEngine` is `AUTO`/`CLOUD`, regenerated only when the event fingerprint, engine or model changes.
- Live flight status (optional BYOK, HTTPS only): Aviationstack (`limit=10`), AeroDataBox (RapidAPI, date-scoped), or AirLabs—only polled during active `T−3h..landing` window (12 min TTL), matching scheduled departure within ±12 h and rejecting pre-departure `landed` legs.

## Roadmap (later rounds, not now)

Dropped: Gmail / airline-email parsing (2026-12-17). Calendar + optional BYOK flight status already cover flights; a restricted `gmail.readonly` scope (Google security assessment, whole-inbox access) is not worth it for a privacy-first widget. Don't re-propose it.

1. AI summary fallbacks (Gemini Nano on-device is live):
   1. ~~Gemini Nano through ML Kit GenAI Prompt API (on-device; Pixel 10 supported).~~ (Done)
   2. ~~Optional BYOK Google AI Studio Gemini key.~~ (Done: `CloudBrief`, live model picker)
   3. Optional BYOK Claude or OpenAI key.
2. Store keys and passwords in encrypted storage only (`SecretStore` via Android Keystore AES-256-GCM).
3. More context cards.
4. `play` and `fdroid` product flavours. The F-Droid build has no Play Services and no ML Kit.

## Rules

- Never hard-code or commit API keys, passwords or tokens.
- `local.properties`, `.idea/`, `.kotlin/`, and keystores stay out of git.
- Prefer small, verifiable changes and avoid brittle anti-patterns or private library overrides. Build after each fix.
