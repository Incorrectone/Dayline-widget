# Dayline (package `dev.daybrief`): notes for the coding agent

Native Android home-screen widget (Kotlin, Jetpack Glance) branded **Dayline** (internal package `dev.daybrief` preserved for upgrade compatibility), with all options in an in-app Material 3 Expressive settings screen and a classic 2004-Firefox-inspired skeuomorphic globe/sunrise launcher icon (`@mipmap/ic_launcher`). Owner: one developer on Windows 11 with a Pixel 10 (Android 16) connected over wireless debugging. Repo: `Incorrectone/Dayline-widget` (`master`).

## Status (as of 2026-12-17: Brief modes, tap-to-calendar, layout spacing pass)

- Version 0.1 compiles cleanly (`:app:assembleDebug` and `:app:lintVitalRelease`), is MIT-licensed (`LICENSE`), and runs on the Pixel 10 with:
  - Live Open-Meteo weather (`°C`/`°F`/`K`), US AQI (color-coded), and wind speed + 8-point compass bearing.
  - USNO IERS `UT1 − UTC:` offset (`UT1 − UTC: −0.106 s`), pinned cleanly across all layouts.
  - Deduplicated calendar events, public holiday filter, Material You 30-day dot matrix with personal birthday cakes & flight planes.
  - On-device Gemini Nano brief summaries (ML Kit GenAI Prompt `1.0.0`) with offline range-summary fallback.
  - Responsive 5-mode widget layouts (`WideThin`, `WideMedium`, `Large`, `Tall`, `Small`/`Tiny`) with subtle scroll cues (`ic_chevron_down`) on compact layouts.
  - **Glossy Glass** curved specular bevel backdrop + outward-projected 3D glass dots, shadow-lifted icons, raised calendar tiles, flight capsules, and status/Now Playing pills (IOR slider removed; style accurately named **Glossy Glass**).
  - **Now Playing**: tracks active/paused `MediaSessionManager` playback + Pixel ambient Now Playing (`com.google.android.as` / `com.google.intelligence.sense` allowlist only). Alternates via `@RemoteView` `ViewFlipper` (15 s pill / 5 s busy count) on compact widgets & shorter Large (`h < 420 dp`), and renders a dedicated `NowPlayingCard` with **Play/Pause** & **Stop** (`MediaControlAction`) on tall Large (`h >= 420 dp`).
  - **Brief modes** (`Settings.briefMode`): `SCROLL` (default, scrollable `LazyColumn`), `SHORT` (non-scrolling `ShortBrief`: headline always, then as many outlook lines and whole event rows as fit the estimated height, never cut mid-row), `OFF` (no brief; `NoBriefWideLayout` on wide sizes, details/centered header on Tall/Small). With `OFF`, `dotsBeside` (default on) moves a `spacious` 30-day grid to the right side; spare height expands the Now Playing pill into the full `NowPlayingCard`.
  - **Tap / long-press**: tapping the widget opens Google Calendar at today (`calendarTodayIntent`; falls back to the app until calendar access is granted). Settings live in the launcher's long-press edit/pencil entry (`android:configure` + `widgetFeatures="reconfigurable|configuration_optional"`); the launcher icon still opens them too.
  - **Google AI Studio (BYOK) summaries** (`data/CloudBrief.kt`): `Settings.aiEngine` = `ON_DEVICE` (default) / `AUTO` (Nano, cloud fallback) / `CLOUD` (cloud, Nano fallback). Key in `SecretStore.KEY_GEMINI_API`, sent only as the `x-goog-api-key` header. No default model: the person picks `Settings.cloudModel` from the live `ListModels` list (`isUsableTextModel` filter; `-latest` aliases first, then stable, then preview). Yellow privacy note in settings whenever a cloud engine is selected.
  - Optional BYOK live flight status (Aviationstack, AeroDataBox via RapidAPI, AirLabs) stored in Android Keystore (`AES-256-GCM`) with stale-leg filtering.
  - Automated GitHub Actions APK builds & rolling `latest` + versioned `v*` GitHub Releases (`.github/workflows/build-apk.yml`).
- Gradle 8.11.1 is a **local installation** at `C:\gradle\gradle-8.11.1` (Settings > Build Tools > Gradle > Distribution: Local installation). There is no `gradlew` or `gradle-wrapper.jar` locally; GitHub Actions uses `gradle/actions/setup-gradle@v4` with `gradle-version: '8.11.1'`.
- Gradle JDK: JetBrains Runtime 21 (Java 17 bytecode target). JVM 25 is too new for this Gradle. Android Studio's bundled `jbr` is now JDK 25 (fails with an error that just prints `25.0.x`); CLI builds use the JBR 21 in `%USERPROFILE%\.jdks\jbr-21.0.13.1`:
  `JAVA_HOME=$HOME/.jdks/jbr-21.0.13.1 /c/gradle/gradle-8.11.1/bin/gradle :app:assembleDebug :app:lintVitalRelease`
- On-device check: `adb install -r app/build/outputs/apk/debug/app-debug.apk`, then `adb exec-out screencap -p` (widgets span two home pages). The Pixel can appear twice (USB + wireless TLS); pin one with `ANDROID_SERIAL=<serial from adb devices>`.

## Immediate Pending Task (Next Session)

- **Make README showcase renders 100% accurate and push** (`docs/images/hero-glossy-glass.png`, `docs/images/styles-and-layouts.png`, `docs/images/large-dashboard.png`):
  - The HTML/CSS mockup **sources are not in the repo** (only the PNGs are); rebuild the pages from scratch. The current PNGs have several visual/layout inaccuracies compared to the real Android widget:
    1. **Remove fake `backdrop-filter: blur(...)`**: Android AppWidgets cannot blur the live wallpaper behind them; the wallpaper must pass through sharp/unblurred behind the translucent glass.
    2. **Match `GlassBackdrop.kt` optics accurately**: Render the actual curved glass bevel, Gaussian-blurred inner meniscus shadow, corner-peaking `SweepGradient` (`createConicGradient`), subtle prismatic corner tint, unblurred specular ridge, and projected 3D dots/tiles/cards/pills (using exact SVG paths from `app/src/main/res/drawable/ic_*.xml`).
    3. **Match exact dot counts**: Ensure the number of colored busy/birthday/flight dots matches the `"7 busy days ahead"` text (previously 9 dots were lit for `"7 busy days ahead"`).
    4. **Remove fictional layouts**: Replace `"Dots Off · Clean Weather"` (a non-existent card in `styles-and-layouts.png`) with an actual app layout, e.g. the real `Wide Thin · Brief Off · Dots off` one-column layout (`WideThinOneColumn`) or `Small (2×2)`. Consider showcasing the Brief `Short` / `Off` modes and the `dotsBeside` grid.
    5. **Match exact proportions & phone narrow states**: `WideThin` `46%`/`54%` split with compact `19–20 dp` Now Playing pill, `WideMedium` `compactWidth` leaf, and `LargeLayout` phone `narrow = leftW < 185.dp` `FlightCard` (status pill stacked under `✈ LH 455`).
    6. **Keep dummy data & song**: Keep San Francisco / `LH 455` dummy events (zero personal data) and keep the song **`Sarà Perché Ti Amo`**.
  - After visually verifying all 3 updated PNGs, commit and push to `origin/master`.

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
| `data/Settings.kt` | `Settings` data class (incl. `briefMode`, `dotsBeside`), `Background`, `GlassStyle`, `ThemeTone`, `BirthdayStyle`, `FlightMarkerStyle`, `FlightProvider`, `TempUnit`, `BriefMode`, and `SummaryLength` enums, `SettingsStore` (DataStore) |
| `data/SecretStore.kt` | Hardware-backed Android Keystore (AES-256-GCM) encrypted storage for BYOK API keys and credentials |
| `data/Sources.kt` | `httpGet`; `WeatherSource` (Open-Meteo weather + wind + US AQI); `Ut1Source` (IERS finals2000A.daily); `CalendarSource` (deduplicated CalendarContract.Instances with holiday/birthday/flight metadata); `FlightStatusSource` (optional BYOK Aviationstack / AeroDataBox / AirLabs with stale-leg filtering) |
| `data/Snapshot.kt` | `Weather` (temp, sky, hi/lo, wind, AQI), `Ut1Point`, `Event`, `LiveFlightStatus`, `NowPlaying` (`isPlaying`, `isControllable`, `sourcePackage`), `Snapshot`; `SnapshotStore` JSON in SharedPreferences + `updateNowPlaying` |
| `data/Brief.kt` | `FlightDetector` + `Brief.build`: headline, AI or concise range outlook, rows, busy/birthday/flight day sets, flight card + live status matching |
| `data/AiBrief.kt` | On-device Gemini Nano summarizer via ML Kit GenAI Prompt API (`1.0.0`); shared `SYSTEM_RULES` / `buildPrompt` / `cleanOutput` / `upcomingEvents`; `inputKey(..., engineTag)` cache key (engine + model, so switching regenerates) |
| `data/CloudBrief.kt` | Google AI Studio REST client: `listModels` (filtered, sorted `CloudModel`s), `summarize` (thinking-off first, retry with thinking on + 2048 tokens on 400 or empty reply), `describe` (human error text), `CloudStatus` persisted in `cloud_ai_status` prefs |
| `data/NowPlayingListener.kt` | `NotificationListenerService` tracking active/paused `MediaSessionManager` playback + Pixel ambient Now Playing (`com.google.android.as` / `com.google.intelligence.sense` allowlist only), plus `dispatchMediaCommand` (Play/Pause/Stop with `AudioManager` fallback and `stoppedKey` dismissal) |
| `work/RefreshWorker.kt` | CoroutineWorker; keeps last good values (including AQI & fresh Now Playing); runs cached Gemini Nano & optional BYOK flight polling; schedules T−3h / 15 min flight wakeups |
| `widget/DayBriefReceiver.kt` | GlanceAppWidgetReceiver; `runNow` on first add |
| `widget/DayBriefWidget.kt` | Responsive Glance UI (`SizeMode.Exact`: WideThin, WideMedium, Large, Tall, Small); pre-reads `SettingsStore.read` in `provideGlance` to prevent transparent flashes; `BusyOrNowPlayingSlot` (fixed `SLOT_H` slot: text / pill / `ViewFlipper`), `NowPlayingCard` (+ `iconOnly` buttons < 170 dp) + `MediaControlAction`, `ShortBrief`, Brief-Off composables (`NoBriefWideLayout`, `WideThinOneColumn`, `WideThinWeather`, `DetailsPanel`, `DotsPanel`), `TinyHeader`, and subtle scroll cues |
| `widget/GlassBackdrop.kt` | Material You solid & dot color resolution, luminance-adaptive `WidgetPalette`, `renderGlossyGlass` curved glass backdrop, and outward-projected 3D element renderers (`renderProjectedDot`, `renderProjectedIcon`, `renderProjectedTile`, `renderProjectedCard`, `renderProjectedPill`, `renderFlatPill`) |
| `ui/MainActivity.kt` | Edge-to-edge host activity (`enableEdgeToEdge()`); `runNow` in `onResume`; also the widget's configure activity (answers `ACTION_APPWIDGET_CONFIGURE` with `RESULT_OK`) |
| `ui/SettingsScreen.kt` | Material 3 Expressive Android Settings UI (dynamic color, collapsing `LargeTopAppBar` titled "Dayline", grouped cards, dialogs, glass amount slider, Brief mode dialog + "Dots on the side" switch (Off only; Summary length hidden then), AQI/Wind & Now Playing toggles + Notification Access row, Gemini Nano download/status, BYOK flight key dialog) |
| `ui/CloudAiDialogs.kt` | `GeminiKeyDialog` (add/replace/remove key) and `GeminiModelDialog` (live filtered model list, radio picker) |
| `ui/ColorPickerDialog.kt` | Faithful Wide Thin (`4×1`) live widget preview card (shown for all background modes), Android theme tone picker, and custom HSV/Hex color picker with Material You option and curated presets |

Resources: `res/xml/day_brief_widget_info.xml` (target 4x1, min 250x60 dp, resizable, `updatePeriodMillis` 0, `configure` = `MainActivity`, `reconfigurable|configuration_optional`), `res/layout/view_now_playing_flipper.xml` (`@RemoteView` `ViewFlipper` filling the `20 dp` slot, with `20 dp` `RelativeLayout` pill frames; content padding set at runtime), `mipmap-*` + `mipmap-anydpi-v26/ic_launcher*.xml` + `drawable-nodpi/ic_launcher_foreground.png` + `values/colors.xml` (`#0C1429` classic globe/sunrise icon), and vector drawables `ic_sky_*`, `ic_dot_today`, `ic_dot_cake`, `ic_dot_plane`, `ic_chevron_down`, `ic_music_note`, `ic_media_play`, `ic_media_pause`, `ic_media_stop`, `ic_setting_*`, `ic_mail`, `ic_event`, `ic_plane`.

## Widget layouts

Responsive across five size classes via `LocalSize.current` (`24 dp` outer corner radius). Every layout receives `contentH` (needed by Short/Off height budgeting).

- **Busy / Now Playing slot (all layouts)**: always a fixed `SLOT_H = 20 dp` row with `SLOT_GAP_TOP = 6 dp` above and `SLOT_GAP_BOTTOM = 4 dp` before the dots, so text, pill and flipper never shift neighbours. Pill bitmaps are rendered at `20 dp`; projected (Glossy) pills lift content `2 dp` off the baked shadow.

- **Wide Thin (`w >= 300 dp`, `h < 170 dp` — main hero 4×1 / 5×1)**:
  - Padding: `18 dp` horizontal, `8 dp` vertical (`< 140 dp`) or `12 dp`.
  - Left column (`46%` inner width, clamped `146–220 dp`, anchored regardless of dots toggle):
    - Date leaf (`46 dp`, Android `ZoneId.systemDefault()`), weather icon (`19 dp`) + temp (`18 sp` bold, `°C`/`°F`/`K`) + weekday (`13 sp`), `2×15` dots (or full weekday + sky condition & daily high/low when dots are off), `13 sp` bold busy line (alternating with compact `20 dp`-capped Now Playing bubble when playing: 15 s / 5 s), and bottom footer row with `UT1 − UTC: −0.106 s` left + color-coded `AQI` & compact wind right (both `9 sp`, both **regular** weight when sharing the row: bold glyphs sit ~1 px lower and look misaligned).
  - Right column: Scrollable `LazyColumn` with vertically centered `FlightCard` + subtle `⌄ N upcoming` scroll hint on top when active, followed by outlook, headline, and compact event rows.
- **Wide Medium (`w >= 300 dp`, `170 dp <= h < 270 dp` — 4×2 / 5×2)**:
  - Padding: `18 dp` horizontal, `12 dp` vertical (`< 215 dp`) or `15 dp`.
  - Left column (`42%`): compact Leaf (`40 dp`) + weekday/temp, sky/high-low, `AQI · wind`, place name, `13 sp` busy/Now Playing slot, `3×10` dots, pinned `UT1 − UTC:` footer.
  - Right column: Scrollable `LazyColumn` with `FlightCard`, outlook, headline, and agenda rows with `28–33 dp` rounded calendar icon tiles.
- **Large (`w >= 300 dp`, `h >= 270 dp` — 4×3+ dashboard)**:
  - Padding: `18 dp` horizontal, `13 dp` vertical (`< 340 dp`) or `16 dp`.
  - Left column (`44%`, grouped into sub-columns under Glance's 10-child cap):
    - Leaf + full weekday, temp, sky/high-low, `AQI · wind`, place name.
    - When `h < 420 dp` (shorter `4×3`): `BusyOrNowPlayingSlot` alternates the compact Now Playing pill with `13 sp` busy count above `3×10` dots so `FlightCard` gets full lower-left space.
    - When `h >= 420 dp` (tall `4×4`/`4×5+`): `13 sp` busy count stays permanently above `3×10` dots, and a dedicated `NowPlayingCard` (with **Play/Pause** and **Stop** controls) renders below `FlightCard`.
    - Weighted scrollable `LazyColumn` prioritizes `FlightCard` first then `NowPlayingCard`, above a permanently pinned `UT1 − UTC:` footer.
  - Right column: Full-height scrollable schedule (`outlook` moves to the top of the right column whenever a flight or dedicated Now Playing card uses the left space; otherwise stays on the left under the dots) + `headline` + icon-badged event rows.
- **Tall (`w < 300 dp`, `h >= 220 dp`)**:
  - Static header: Leaf + temp/weekday (with `AQI / wind` top-right when `innerW >= 165 dp`, or on its own compact line below the header when narrow), `13 sp` busy/Now Playing slot, `2×15` or `3×10` dots, and `UT1 − UTC:` above the scrollable `LazyColumn`. Short budgets against `headerEstH`.
- **Small (`w < 300 dp`, `h < 220 dp`)**:
  - Tiny (`h < 140 dp`) via `TinyHeader`: narrowest (`innerW < 165 dp`) shows only Leaf + temp/`Thu` + an `AQI · wind` line (no brief; an active flight swaps in `CompactFlightStrip`). Wider tiny: AQI (`11 sp` bold) + wind stacked at the right edge of the header, then the scrollable brief (Short: one headline line; Off: header only, centered).
  - Square (`2×2` / `3×2`): Leaf + temp/weekday + `3×10` dots on top, scrollable brief (`FlightCard` + `⌄ N upcoming` hint) in middle, `UT1 − UTC:` + `AQI · wind` footer.
- **30-day dots**: Every day gets an equal-width cell (`cellW = room / cols`) so the grid spreads edge to edge and columns stay aligned even under the larger cake/plane icons; dot `maxDot` `6.8 dp` (10-col) / `6.2 dp` (15-col) plus Glossy shadow margin. `spacious = true` (Brief Off side panel / Tall Off) uses `dot = 0.6 × cellW` (≤ `13 dp`) with row gaps equal to column gaps. Defaults use Material You dynamic colors (`primary` busy dots, `tertiary` personal birthdays excluding holiday calendars, `secondary` flight markers, hollow ring for today).
- **Brief Off layouts**:
  - Wide sizes, `dotsBeside`: left = `DayHead` without dots + `DetailsPanel` (sky + range, AQI/wind, place; flight card or, in short panels, `CompactFlightStrip`; UT1 pinned bottom; centered on 4×2+). Right = `DotsPanel` (busy/Now Playing slot over a 3×10 or 2×15 spacious grid, plus `NowPlayingCard` when it fits).
  - Wide sizes, dots not beside: dots stay under the date; `DetailsPanel` (large) takes the right. 4×1 special cases: dots on → left `DayHead` + slot + UT1, right `WideThinWeather`; dots off → `WideThinOneColumn` (one centered group: leaf beside `☁ temp  hi/lo` · `Weekday · Sky · Place` · `AQI · wind · UT1` · pill/flight), each fact shown once.
  - Tall: header + details float as one vertically centered group; `NowPlayingCard` (icon-only buttons when narrow) replaces the pill when it fits. Small square: centered `DetailsPanel` between header and footer.
- **Backgrounds**: Transparent, Solid color (Material You theme tone or custom color), or Tinted glass (Classic flat tint or **Glossy Glass** curved bevel backdrop with outward-projected 3D dots, shadow-lifted icons, raised glass calendar tiles, raised flight capsules, and raised status/Now Playing pills). Palette adapts ink automatically for light vs dark surfaces.
- **Flight context card**: Context-aware `FlightDetector` (inspects title, location, and description without persisting raw descriptions; supports space/hyphen flight numbers like `6E 850` / `FZ-442`; excludes courses/meetings/all-day events). Active from `T−3h` until landing with targeted WorkManager wakeups and semantic status badges (`SOON`, `ON TIME`, `+Nm LATE`, `CANCELLED`, `IN AIR`, `LANDED`).

## Glance / Android notes

- Always pre-read `SettingsStore.read(context)` inside `suspend fun provideGlance` before `provideContent` so `collectAsState(initial = initialSettings)` never renders frame 0 with default `Background.TRANSPARENT`.
- Glance caps direct children per `Row` / `Column` at 10 (group dots in 5-item `Row` chunks and group left-column sections in `LargeLayout` / `WideMediumLayout` into sub-columns).
- Glance 1.1.1 maps `FontWeight.Medium` to `bold` on `Text`.
- Glance cannot measure text: Short/Off fitting uses height/width estimates scaled by `fontScale` (`ceil(chars × charWidth / width)` lines, ~16 dp per 12 sp line). Keep estimates conservative so nothing is cut mid-row.
- Glance `Text` keeps font padding while the flipper's TextViews use `includeFontPadding=false`; wrapping both in the fixed `SLOT_H` box keeps them visually centered alike.
- `RemoteViews.setRemoteAdapter` only works on the top-level AppWidget `RemoteViews`, so never nest a `ListView` inside `AndroidRemoteViews`. Pure `@RemoteView` layouts like `ViewFlipper` + `RelativeLayout` work cleanly inside `AndroidRemoteViews`.
- Inside `wrap_content` `FrameLayout`, Android skips re-measuring a single `match_parent` background `ImageView`; use `RelativeLayout` with `layout_alignStart/Top/End/Bottom` on the background `ImageView` instead.
- Glance `ActionCallback` classes (`MediaControlAction`) must be top-level `public` with a public no-arg constructor to avoid `NoSuchMethodException`.
- Do not override library-private Glance styles (e.g. `Glance.AppWidget.VerticalGrid`) to work around Glance limitations.

## Gemini API (AI Studio) findings — probed live 2026-12-17

- `ListModels` is **not** a list of usable models. With a newer key: `gemini-2.5-*` and `gemini-4-argon` return 404 "no longer available to new users"; Pro models, `gemini-4-carbon`, `gemini-4-neon` and `gemini-omni-*` return 429 `RESOURCE_EXHAUSTED` (no free-tier quota); `*-transcribe*` rejects system instructions (400); `gemini-4-hydrogen` intermittently returns 200 with empty text or 503 "high demand". `describe()` turns each into a row message; the worker falls back (Nano / deterministic outlook).
- Fast and reliable for the one-line outlook: `gemini-flash-lite-latest`, `gemini-3.1-flash-lite`, `gemini-3-flash-preview`, `gemini-3.5-flash-lite` (~1–6 s). Larger Flash models (3.5–3.8, `gemini-flash-latest`) think for 30–75 s even with `thinkingBudget: 0`: generation uses a 150 s read timeout (it runs in the worker); listing uses 20 s.
- Some models reject `thinkingBudget: 0` (400) or accept it and still spend the whole token cap (empty text): both trigger the single retry. A Google AI Pro subscription does not include Gemini API quota; the key uses AI Studio's own free tier.
- For local testing the key lives in a gitignored `.env` (`GEMINI_API_KEY=`); never print or commit it.

## Data sources

- Weather & Wind: Open-Meteo (`temperature_2m`, `weather_code`, `is_day`, `wind_speed_10m`, `wind_direction_10m`, daily `max`/`min`, `timezone=auto`).
- Air Quality: Open-Meteo Air Quality (`us_aqi`, `timezone=auto`, free, no key).
- UT1 − UTC: USNO IERS `finals2000A.daily` (MJD cols 8–15, flag col 58, value cols 59–68; today −2..+10 linearly interpolated).
- Calendar: `CalendarContract.Instances` (`VISIBLE = 1`, next 31 days, `READ_CALENDAR`), deduplicated across synced accounts, tagging holiday/birthday calendars and flights.
- Now Playing: Android `MediaSessionManager` (`STATE_PLAYING` / `STATE_BUFFERING` / `STATE_PAUSED`) + Pixel Android System Intelligence (`com.google.android.as` / `com.google.intelligence.sense`).
- Brief summaries (optional BYOK cloud): Google AI Studio `generativelanguage.googleapis.com/v1beta` `models` (list) and `models/{id}:generateContent`, only when `aiEngine` is `AUTO`/`CLOUD`, regenerated only when the event fingerprint, engine or model changes.
- Live flight status (optional BYOK, HTTPS only): Aviationstack (`limit=10`), AeroDataBox (RapidAPI, date-scoped), or AirLabs—only polled during active `T−3h..landing` window (12 min TTL), matching scheduled departure within ±12 h and rejecting pre-departure `landed` legs.

## Roadmap (later rounds, not now)

1. Gmail & airline notification parsing (investigate access method first):
   - `play` flavour: Google Sign-In with `gmail.readonly` (restricted scope; test mode for personal use).
   - `fdroid` flavour: IMAP with an app password.
   - Parse airline delay / gate-change emails & notifications to update the flight card with zero external flight APIs.
2. AI summary fallbacks (Gemini Nano on-device is live):
   1. ~~Gemini Nano through ML Kit GenAI Prompt API (on-device; Pixel 10 supported).~~ (Done)
   2. ~~Optional BYOK Google AI Studio Gemini key.~~ (Done: `CloudBrief`, live model picker)
   3. Optional BYOK Claude or OpenAI key.
3. Store keys and passwords in encrypted storage only (`SecretStore` via Android Keystore AES-256-GCM).
4. More context cards.
5. `play` and `fdroid` product flavours. The F-Droid build has no Play Services and no ML Kit.

## Rules

- Never hard-code or commit API keys, passwords or tokens.
- `local.properties`, `.idea/`, `.kotlin/`, and keystores stay out of git.
- Prefer small, verifiable changes and avoid brittle anti-patterns or private library overrides. Build after each fix.
