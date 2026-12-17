package dev.daybrief.widget

import android.content.Context
import android.content.pm.ApplicationInfo
import dev.daybrief.data.AiBrief
import dev.daybrief.data.Background
import dev.daybrief.data.BriefMode
import dev.daybrief.data.Event
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.LiveFlightStatus
import dev.daybrief.data.NowPlaying
import dev.daybrief.data.Settings
import dev.daybrief.data.Snapshot
import dev.daybrief.data.SummaryLength
import dev.daybrief.data.TempUnit
import dev.daybrief.data.ThemeTone
import dev.daybrief.data.Ut1Point
import dev.daybrief.data.Weather
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Properties

/**
 * Screenshot mode for README images and widget-picker previews: renders made-up data (San Francisco,
 * LH 455, a sample song) instead of the person's calendar, weather and media, with optional settings
 * overrides. Only in debuggable builds, and only while `files/demo.properties` exists in the app's private
 * storage, which only `adb shell run-as` (or the app itself) can create:
 *
 *   adb push demo.properties /data/local/tmp/ && adb shell run-as dayline.widget.debug cp /data/local/tmp/demo.properties files/
 *   adb shell run-as dayline.widget.debug rm files/demo.properties      # back to real data
 *
 * Keys (all optional): background=TRANSPARENT|BLACK|GLASS, glassStyle=CLASSIC|LIQUID, glassAmount=0.55,
 * glassColor=#101418, solidTone=SURFACE|PRIMARY|SECONDARY|TERTIARY, briefMode=AUTO|SCROLL|SHORT|OFF, language=SYSTEM|ENGLISH|GERMAN, addEvent=true|false, alarm=07:00,
 * dotsBeside, showDots, nowPlaying (true = sample song playing), flight (true = LH 455 departs in ~1h40),
 * summary=OFF|ONE|COMPACT|FULL, tempUnit=CELSIUS|FAHRENHEIT|KELVIN.
 */
object DemoMode {
    private const val FILE = "demo.properties"

    private fun props(context: Context): Properties? {
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return null
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return runCatching { Properties().apply { f.inputStream().use { load(it) } } }.getOrNull()
    }

    fun active(context: Context): Boolean = props(context) != null

    /** Demo alarm ("alarm=07:00"): the next time it rings. Null without the key, so screenshots show no alarm. */
    fun alarmAt(context: Context, now: Long, zone: ZoneId): Long? {
        val raw = props(context)?.getProperty("alarm")?.trim() ?: return null
        val t = runCatching { LocalTime.parse(raw) }.getOrNull() ?: return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val at = today.atTime(t).atZone(zone).toInstant().toEpochMilli()
        return if (at > now) at else today.plusDays(1).atTime(t).atZone(zone).toInstant().toEpochMilli()
    }

    /** The person's settings with any demo overrides applied (unchanged when demo mode is off). */
    fun settings(context: Context, real: Settings): Settings {
        val p = props(context) ?: return real
        fun str(k: String) = p.getProperty(k)?.trim()?.takeIf { it.isNotEmpty() }
        fun bool(k: String, d: Boolean) = str(k)?.toBooleanStrictOrNull() ?: d
        fun color(k: String, d: Int) = str(k)?.removePrefix("#")?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() } ?: d
        return real.copy(
            background = str("background")?.let { runCatching { Background.valueOf(it) }.getOrNull() } ?: Background.GLASS,
            glassStyle = str("glassStyle")?.let { runCatching { GlassStyle.valueOf(it) }.getOrNull() } ?: GlassStyle.LIQUID,
            glassAmount = str("glassAmount")?.toFloatOrNull() ?: 0.55f,
            glassColor = color("glassColor", 0xFF101418.toInt()),
            solidUseTheme = true,
            solidThemeTone = str("solidTone")?.let { runCatching { ThemeTone.valueOf(it) }.getOrNull() } ?: ThemeTone.SURFACE,
            briefMode = str("briefMode")?.let { runCatching { BriefMode.valueOf(it) }.getOrNull() } ?: BriefMode.SCROLL,
            summary = str("summary")?.let { runCatching { SummaryLength.valueOf(it) }.getOrNull() } ?: SummaryLength.COMPACT,
            tempUnit = str("tempUnit")?.let { runCatching { TempUnit.valueOf(it) }.getOrNull() } ?: TempUnit.CELSIUS,
            dotsBeside = bool("dotsBeside", true),
            showDots = bool("showDots", true),
            showNowPlaying = true,
            showWeather = true,
            showAqi = true,
            showWind = true,
            showUt1 = true,
            showHolidays = true,
            contextCards = true,
            dotUseTheme = true,
            birthdayUseTheme = true,
            flightUseTheme = true,
            placeName = "San Francisco",
            locationMode = dev.daybrief.data.LocationMode.MANUAL,
            addEventButton = bool("addEvent", real.addEventButton),
            language = str("language")?.let { runCatching { dev.daybrief.data.AppLanguage.valueOf(it) }.getOrNull() } ?: real.language,
        )
    }

    /** Made-up snapshot relative to [now], or null when demo mode is off. */
    fun snapshot(context: Context, st: Settings, now: Long, zone: ZoneId): Snapshot? {
        val p = props(context) ?: return null
        val nowPlaying = p.getProperty("nowPlaying")?.trim()?.toBooleanStrictOrNull() ?: true
        val flightSoon = p.getProperty("flight")?.trim()?.toBooleanStrictOrNull() ?: false
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun at(day: Long, h: Int, m: Int = 0): Long =
            today.plusDays(day).atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
        fun allDay(day: Long): Pair<Long, Long> {
            val d: LocalDate = today.plusDays(day)
            return d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to
                d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }

        val events = mutableListOf<Event>()
        var id = 9000L
        fun add(title: String, begin: Long, end: Long, allDayEvent: Boolean = false, holiday: Boolean = false,
                birthday: Boolean = false, flightNo: String? = null) {
            events += Event(id++, title, begin, end, allDayEvent, holiday, birthday, flightNo != null, flightNo)
        }
        // Something still to come today, on a round half hour, so the headline reads "<title> at <time>".
        val halfHour = 30 * 60_000L
        val soon = ((now + 45 * 60_000L) / halfHour + 1) * halfHour
        add("Call with Tokyo team", soon, soon + 45 * 60_000L)
        // Both variants cover today + tomorrow, so the busy count is identical with or without the flight card.
        if (flightSoon) {
            add("Flight LH 455 SFO → FRA", now + 100 * 60_000L, at(1, 10), flightNo = "LH 455")
        } else {
            add("Flight LH 455 SFO → FRA", at(1, 8), at(1, 19), flightNo = "LH 455")
        }
        add("Dentist", at(2, 10), at(2, 11))
        listOf(5L, 6L, 7L).forEachIndexed { i, d -> add("Berlin offsite - Day ${i + 1}", at(d, 9), at(d, 17)) }
        allDay(9).let { (b, e) -> add("Sam's birthday", b, e, allDayEvent = true, birthday = true) }
        allDay(11).let { (b, e) -> add("Public holiday", b, e, allDayEvent = true, holiday = true) }
        add("Product launch", at(13, 11), at(13, 12))
        add("Team dinner", at(16, 19), at(16, 21))
        add("Quarterly planning", at(20, 14), at(20, 16))
        events.sortBy { it.begin }

        val mjdToday = (now / 86_400_000L + 40_587L).toInt()
        val ut1 = (-2..10).map { Ut1Point(mjdToday + it, -0.1062 + it * 0.0002) }

        // A polished outlook stored with the matching cache key, so Brief shows it like a real AI summary.
        val outlook = "Dentist ${today.plusDays(2).dayOfMonth}, Berlin offsite " +
            "${today.plusDays(5).dayOfMonth}-${today.plusDays(7).dayOfMonth} ${month(today.plusDays(5))}, " +
            "Sam's birthday ${today.plusDays(9).dayOfMonth} ${month(today.plusDays(9))}."
        val aiKey = AiBrief.inputKey(events, st.summary, st.showHolidays, now, zone, AiBrief.engineTag(st))

        return Snapshot(
            at = now,
            weather = Weather(tempC = 17.0, code = 2, isDay = true, hiC = 19.0, loC = 11.0, windKmh = 14.0, windDirDeg = 270, aqi = 42),
            weatherAt = now,
            ut1 = ut1,
            events = events,
            aiOutlook = outlook,
            aiKey = aiKey,
            flightStatus = if (flightSoon) LiveFlightStatus(
                flightIata = "LH455", status = "scheduled", delayMinutes = 0,
                depIata = "SFO", arrIata = "FRA", depTerminal = "I", depGate = "G94", fetchedAt = now,
            ) else null,
            nowPlaying = if (nowPlaying) NowPlaying(
                title = "Sarà Perché Ti Amo", artist = "Ricchi e Poveri", detectedAt = now,
                sourcePackage = "com.google.android.apps.youtube.music", isPlaying = true,
            ) else null,
        )
    }

    private fun month(d: LocalDate) = d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
}
