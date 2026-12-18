package dev.daybrief.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import dev.daybrief.R

/**
 * What the right side says, worked out from the calendar alone.
 * This is the stand-in until mail and the AI summary arrive: same shape, so the widget will not change.
 */
data class BriefView(
    val headline: String,
    val outlook: String?,
    val rows: List<BriefRow>,
    val busyDays: Set<Int>?,      // day offsets 0..29 with something on; null without calendar access
    val birthdayDays: Set<Int>,   // day offsets 0..29 containing a birthday event
    val flightDays: Set<Int>,     // day offsets 0..29 containing a detected flight
    val flight: Event?,           // a flight soon: it takes over the right side
    val flightStatus: LiveFlightStatus? = null,
    val upcomingCount: Int = rows.size,  // all upcoming events; [rows] is capped for the widget's list
)

/** [metaShort] drops the weekday ("Dec 19 · 08:00") for schedules too narrow for [meta] ("Sat, Dec 19 · 08:00"). */
data class BriefRow(val id: Long, val title: String, val meta: String, val event: Event, val metaShort: String = meta)

object FlightDetector {
    private val FLIGHT_WORD = Regex("""\bflight\b""", RegexOption.IGNORE_CASE)
    private val AVIATION_CUE = Regex(
        """\b(?:airline|airways|airport|boarding|pnr|terminal|departure|arrival|check-?in|gate\s+[a-z0-9]+|indigo|air\s*india|akasa|spicejet|vistara|airasia|lufthansa|emirates|qatar|etihad|singapore\s+airlines|british\s+airways|air\s+france|klm|delta|united|american\s+airlines|southwest|jetblue|ana|jal|cathay|turkish|swiss|virgin|qantas)\b|✈""",
        RegexOption.IGNORE_CASE,
    )
    private val AIRPORT_ROUTE = Regex("""\b[A-Z]{3}\s*(?:→|->|–|—|-|\bto\b)\s*[A-Z]{3}\b""")
    private val YEAR = 1900..2099

    // A bare route only counts when it is the whole title (or location): "DEL → BLR", "DEL to BLR", "DEL-BLR 6E 850".
    // A dash alone is how team pairs are written ("ENG - OPS", "CEO – CFO"), so a dashed route also needs a flight
    // number. In a longer title ("CEO - CFO lunch", "AWS to GCP migration") a route only adds to other flight signs.
    private val ROUTE_ONLY = Regex(
        """^\s*[A-Z]{3}\s*(→|->|–|—|-|to)\s*[A-Z]{3}\s*(?:\(?((?:[A-Z]\d|\d[A-Z]|[A-Z]{2})[\s-]?(\d{2,4}))\)?)?\s*$""",
    )
    private val ARROWS = setOf("→", "->", "to")
    private val KNOWN_FLIGHT_NO = Regex(
        """\b(6E|AI|QP|SG|UK|IX|9I|I5|FZ|G9|WY|SV|KU|GF|UL|LH|EK|QR|EY|SQ|BA|AF|KL|DL|UA|AA|WN|B6|AS|AC|NH|JL|CX|TG|MH|TK|LX|OS|VS|QF|NZ|FR|U2|W6|VY)[\s-]?(\d{2,4})\b""",
    )
    private val GENERIC_FLIGHT_NO = Regex("""\b([A-Z]\d|\d[A-Z]|[A-Z]{2})[\s-]?(\d{2,4})\b""")
    private val NON_FLIGHT_WORD = Regex(
        """\b(?:course|training|workshop|lecture|class|seminar|webinar|session|meeting|standup|sync|lab|exam|room|hall|conference|talk|presentation)\b""",
        RegexOption.IGNORE_CASE,
    )

    data class Detection(val isFlight: Boolean, val flightNumber: String?)

    fun detect(
        title: String,
        location: String,
        description: String,
        beginMs: Long,
        endMs: Long,
        allDay: Boolean,
        isHoliday: Boolean,
        isBirthdayCalendar: Boolean,
    ): Detection {
        val durationMs = endMs - beginMs
        if (allDay || isHoliday || isBirthdayCalendar || durationMs < 20 * 60_000L || durationMs > 24 * 3_600_000L) {
            return Detection(false, null)
        }

        val combined = "$title\n$location\n${description.take(400)}"
        val hasTitleFlight = FLIGHT_WORD.containsMatchIn(title)
        val hasAnyFlight = hasTitleFlight || FLIGHT_WORD.containsMatchIn(combined)
        val hasAviationCue = AVIATION_CUE.containsMatchIn(combined)
        val hasRoute = AIRPORT_ROUTE.containsMatchIn(title) || AIRPORT_ROUTE.containsMatchIn(location)
        val nonFlightTitle = NON_FLIGHT_WORD.containsMatchIn(title)

        // "UK 2026 offsite", "SG 2027 budget": a year after a country-like airline code is not a flight number,
        // unless something else says it's a flight ("flight", an airline or airport word, a route).
        val allowYear = hasAnyFlight || hasAviationCue || hasRoute
        // The route itself can't vouch for a year-like number beside it ("ENG - OPS Q3 2026"); a known airline
        // code still can, through the standalone-number rule below ("DEL-BLR 6E 2024").
        val strongCue = hasAnyFlight || hasAviationCue
        val routeOnly = isRouteOnly(title, strongCue) || isRouteOnly(location, strongCue)
        val knownMatch = flightNo(KNOWN_FLIGHT_NO, title, allowYear) ?: flightNo(KNOWN_FLIGHT_NO, combined, allowYear)
        val genericMatch = if (hasAnyFlight || hasAviationCue || hasRoute) {
            flightNo(GENERIC_FLIGHT_NO, title, allowYear) ?: flightNo(GENERIC_FLIGHT_NO, combined, allowYear)
        } else {
            null
        }
        val match = knownMatch ?: genericMatch
        val flightNo = match?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }

        val isFlight = when {
            hasTitleFlight -> true
            hasAnyFlight && (hasAviationCue || hasRoute || flightNo != null) -> true
            hasAviationCue && (hasRoute || flightNo != null) -> true
            routeOnly -> true
            // Standalone known airline number in title (e.g. "6E 850 to BLR"), excluding ambiguous "AI" unless aviation context exists.
            knownMatch != null && !nonFlightTitle && knownMatch.groupValues[1] != "AI" && flightNo(KNOWN_FLIGHT_NO, title, allowYear) != null -> true
            else -> false
        }

        return if (isFlight) Detection(true, flightNo) else Detection(false, null)
    }

    private fun isRouteOnly(text: String, allowYear: Boolean): Boolean {
        val m = ROUTE_ONLY.matchEntire(text) ?: return false
        val digits = m.groupValues[3]
        val hasNumber = digits.isNotEmpty() && (allowYear || digits.length != 4 || digits.toInt() !in YEAR)
        return m.groupValues[1] in ARROWS || hasNumber
    }

    private fun flightNo(regex: Regex, text: String, allowYear: Boolean): MatchResult? =
        regex.findAll(text).firstOrNull { m ->
            val n = m.groupValues[2]
            allowYear || n.length != 4 || n.toInt() !in YEAR
        }

    fun isDetected(e: Event): Boolean =
        e.isFlight || detect(e.title, "", "", e.begin, e.end, e.allDay, e.isHoliday, e.isBirthdayCalendar).isFlight
}

object Brief {
    /** Personal birthday (not a holiday calendar): same rule as the cake on the dot grid. */
    fun isBirthday(e: Event): Boolean = !e.isHoliday && (e.isBirthdayCalendar || BIRTHDAY_WORD.containsMatchIn(e.title))

    private val BIRTHDAY_WORD = Regex("""\b(?:birthday|bday|b-day)\b""", RegexOption.IGNORE_CASE)
    private val SERIES = Regex("""\s*[-–:]?\s*(day|part|session|week)\s*\d+\s*$""", RegexOption.IGNORE_CASE)
    private val TRAILING_DATE = Regex("""\s*[|–—-]\s*\d{1,2}\s+[A-Za-z]{3,9}(?:\s+\d{2,4})?\s*$""")
    private val FILLER_PREFIX = Regex("""^(?:introduction to|intro to|overview of)\s+""", RegexOption.IGNORE_CASE)
    private val ON_THE_HOUR = Regex(""":00(?=\s*[APap][Mm]\b)""")
    private const val MAX_ROWS = 120

    fun dayOf(e: Event, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(e.begin).atZone(if (e.allDay) ZoneOffset.UTC else zone).toLocalDate()

    // The end is exclusive: an event until exactly midnight doesn't also make the next day busy.
    private fun lastDayOf(e: Event, zone: ZoneId): LocalDate =
        if (e.allDay) Instant.ofEpochMilli(e.end - 1).atZone(ZoneOffset.UTC).toLocalDate()
        else Instant.ofEpochMilli(maxOf(e.begin, e.end - 1)).atZone(zone).toLocalDate()

    /**
     * Builds what the widget shows. Dayline's own words (headline connectors, dates) come from [l];
     * event titles are the person's text and pass through unchanged.
     */
    fun build(s: Snapshot, st: Settings, now: Long, zone: ZoneId, l: L10n): BriefView {
        val locale = l.locale
        val events = s.events
            ?: return BriefView(l.s(R.string.allow_calendar_in_app), null, emptyList(), null, emptySet(), emptySet(), null)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val date = DateTimeFormatter.ofPattern(l.s(R.string.pattern_row_date), locale)
        val dateShort = DateTimeFormatter.ofPattern(l.s(R.string.pattern_row_date_short), locale)
        val dayMonth = DateTimeFormatter.ofPattern(l.s(R.string.pattern_day_month), locale)
        val monthOnly = DateTimeFormatter.ofPattern("MMM", locale)

        val live = events
            .filter { e ->
                val active = if (e.allDay) lastDayOf(e, zone) >= today else e.end > now
                active && (st.showHolidays || !e.isHoliday)
            }
            .distinctBy { "${it.title.lowercase(locale)}|${it.begin}|${it.end}|${it.allDay}" }
        val busy = mutableSetOf<Int>()
        val birthdays = mutableSetOf<Int>()
        val flights = mutableSetOf<Int>()
        live.forEach { e ->
            val isBirthday = isBirthday(e)
            val isFlight = FlightDetector.isDetected(e)
            var d = maxOf(dayOf(e, zone), today)
            val last = lastDayOf(e, zone)
            while (!d.isAfter(last)) {
                val i = (d.toEpochDay() - today.toEpochDay()).toInt()
                if (i in 0..29) {
                    busy += i
                    if (isBirthday) birthdays += i
                    if (isFlight) flights += i
                }
                d = d.plusDays(1)
            }
        }

        val todays = live.filter { dayOf(it, zone) <= today }
        val headline = when {
            todays.isEmpty() -> l.s(R.string.headline_nothing)
            else -> {
                val first = todays.first()
                val title = trimWords(cleanTitle(first.title), 34)
                // Something that started on an earlier day (a multi-day offsite) has no start time today.
                val timed = if (first.allDay || dayOf(first, zone) < today) title
                else l.s(R.string.headline_at, title, compactTime(time.format(Instant.ofEpochMilli(first.begin))))
                val more = todays.size - 1
                if (more > 0) l.q(R.plurals.headline_more, more, timed, more) else timed
            }
        }

        // Prefer cached on-device Gemini Nano outlook when enabled and fresh; otherwise build deterministic ranges.
        val later = live.filter { dayOf(it, zone) > today }
        val cachedAi = if (st.aiSummary && st.summary != SummaryLength.OFF && !s.aiOutlook.isNullOrBlank()) {
            val expectedKey = AiBrief.inputKey(events, st.summary, st.showHolidays, now, zone, AiBrief.engineTag(st))
            s.aiOutlook.takeIf { s.aiKey == expectedKey }
        } else {
            null
        }
        val outlook = when {
            st.summary.items == 0 || later.isEmpty() -> null
            cachedAi != null -> cachedAi
            else -> {
                val grouped = linkedMapOf<String, MutableList<Event>>()
                later.forEach { e ->
                    val base = baseSeriesTitle(e.title)
                    grouped.getOrPut(base.lowercase(locale)) { mutableListOf() }.add(e)
                }
                grouped.values
                    .take(st.summary.items)
                    .joinToString(", ") { group ->
                        val label = trimWords(baseSeriesTitle(group.first().title).replace(FILLER_PREFIX, ""), 24)
                        val start = group.minOf { dayOf(it, zone) }
                        val end = group.maxOf { lastDayOf(it, zone) }
                        val span = formatDateRange(l, start, end, dayMonth, monthOnly)
                        "$label $span"
                    }.let { if (it.endsWith('.')) it else "$it." }   // German dates already end in "Dez."
            }
        }

        // Widget lists travel as one RemoteViews with a size limit: cap the rows, keep the true count.
        val rows = later.take(MAX_ROWS).map { e ->
            val at = if (e.allDay) "" else " · " + compactTime(time.format(Instant.ofEpochMilli(e.begin)))
            BriefRow(e.id * 31 + e.begin, e.title, date.format(dayOf(e, zone)) + at, e, dateShort.format(dayOf(e, zone)) + at)
        }

        val flight = if (!st.contextCards) null else live.firstOrNull {
            FlightDetector.isDetected(it) &&
                (it.begin - now in 0L..3 * 3_600_000L || now in it.begin..it.end)
        }
        val liveStatus = if (flight?.flightNumber != null && s.flightStatus != null) {
            val expectedIata = FlightStatusSource.normalizeIata(flight.flightNumber)
            s.flightStatus.takeIf { it.flightIata == expectedIata && (now - it.fetchedAt) < 6 * 3_600_000L }
        } else {
            null
        }
        return BriefView(headline, outlook, rows, busy, birthdays, flights, flight, liveStatus, later.size)
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(TRAILING_DATE, "").trim().ifEmpty { raw.trim() }

    private fun baseSeriesTitle(raw: String): String =
        cleanTitle(raw).replace(SERIES, "").trim().ifEmpty { raw.trim() }

    private fun compactTime(formatted: String): String =
        formatted.replace(ON_THE_HOUR, "")

    private fun formatDateRange(
        l: L10n,
        start: LocalDate,
        end: LocalDate,
        dayMonth: DateTimeFormatter,
        monthOnly: DateTimeFormatter,
    ): String = when {
        !end.isAfter(start) -> dayMonth.format(start)
        start.month == end.month && start.year == end.year ->
            l.s(R.string.range_same_month, start.dayOfMonth, end.dayOfMonth, monthOnly.format(start))
        else -> l.s(R.string.range_days, dayMonth.format(start), dayMonth.format(end))
    }

    private fun trimWords(text: String, maxChars: Int): String {
        val clean = text.trim()
        if (clean.length <= maxChars) return clean
        val cut = clean.lastIndexOf(' ', maxChars)
        return (if (cut >= maxChars / 2) clean.substring(0, cut) else clean.substring(0, maxChars)).trimEnd(',', ':', '-', '–', '|')
    }
}
