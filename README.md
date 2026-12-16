# Day Brief

A home-screen widget: the date, weather, the next 30 days, UT1 − UTC and a brief of what's coming.
Version 0.1 works from the phone's calendar. Gmail and the AI summary come next.

## Open and run (Windows)

1. Unzip this folder somewhere simple, e.g. `C:\Users\<you>\AndroidStudioProjects\DayBrief`.
2. Android Studio → **File → Open** → pick the `DayBrief` folder → **Trust project**.
3. Let Gradle sync. If it asks, click the links it shows:
   - **Install missing SDK platform** (Android 15 / API 35), and/or
   - **Upgrade Android Gradle Plugin** (accept the assistant's suggestion).
4. Phone: Settings → Developer options → **Wireless debugging** → **Pair device with pairing code**.
   In Android Studio: device dropdown (top bar) → **Pair Devices Using Wi-Fi** → enter the code.
5. Pick your Pixel in the device dropdown and press **Run** (green ▶).
6. In the app, tap **Allow calendar access**.
7. On the home screen: long-press → **Widgets** → **Day Brief** → drag it out. Resize it to the thin strip.

## What's where

- `widget/DayBriefWidget.kt` — the widget (Jetpack Glance): left column, right column, flight card.
- `data/Brief.kt` — what the right side says (calendar-based for now; the AI summary will plug in here).
- `data/Sources.kt` — Open-Meteo weather, IERS UT1 − UTC, the phone's calendar.
- `work/RefreshWorker.kt` — background refresh (every 1, 3, 6 or 24 hours).
- `ui/MainActivity.kt` — the settings screen.

## Sources

- Weather: Open-Meteo (free, no key).
- UT1 − UTC: IERS finals2000A.daily via the US Naval Observatory.
- Calendar: Android's calendar provider (no sign-in).

## If Gradle sync complains about the wrapper

The zip has no `gradlew` scripts (Android Studio doesn't need them). If sync fails with a wrapper error:
**Settings → Build, Execution, Deployment → Build Tools → Gradle → Distribution of: "Wrapper"**, or run
**File → Sync Project with Gradle Files** once more. To add the scripts later, use the Terminal tab: `gradle wrapper`.
