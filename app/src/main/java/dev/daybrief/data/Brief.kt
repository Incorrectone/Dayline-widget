package dev.daybrief.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * What the right side says, worked out from the calendar alone.
 * This is the stand-in until mail and the AI summary arrive: same shape, so the widget will not change.
 */
data class BriefView(
    val headline: String,
    val outlook: String?,
    val rows: List<BriefRow>,
    val busyDays: Set<Int>?,      // day offsets 0..29 with something on; null without calendar access
    val flight: Event?,           // a flight soon: it takes over the right side
)

data class BriefRow(val id: Long, val title: String, val meta: String, val event: Event)

object Brief {
    // "Flight" in any case, or a flight number such as 6E 850 or AI 101 (capitals, as airlines write them).
    private val FLIGHT_WORD = Regex("""\bflight\b""", RegexOption.IGNORE_CASE)
    private val FLIGHT_NO = Regex("""\b(?:[A-Z]\d|\d[A-Z]|[A-Z]{2})\s?\d{2,4}\b""")
    private val SERIES = Regex("""\s*[-–:]?\s*(day|part|session|week)\s*\d+\s*$""", RegexOption.IGNORE_CASE)

    fun dayOf(e: Event, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(e.begin).atZone(if (e.allDay) ZoneOffset.UTC else zone).toLocalDate()

    private fun lastDayOf(e: Event, zone: ZoneId): LocalDate =
        if (e.allDay) Instant.ofEpochMilli(e.end - 1).atZone(ZoneOffset.UTC).toLocalDate()
        else Instant.ofEpochMilli(e.end).atZone(zone).toLocalDate()

    fun build(s: Snapshot, st: Settings, now: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): BriefView {
        val events = s.events
            ?: return BriefView("Allow calendar access in the app", null, emptyList(), null, null)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val date = DateTimeFormatter.ofPattern("EEE, MMM d", locale)
        val shortDate = DateTimeFormatter.ofPattern("MMM d", locale)

        val live = events.filter { if (it.allDay) lastDayOf(it, zone) >= today else it.end > now }
        val busy = buildSet {
            live.forEach { e ->
                var d = maxOf(dayOf(e, zone), today)
                val last = lastDayOf(e, zone)
                while (!d.isAfter(last)) {
                    val i = (d.toEpochDay() - today.toEpochDay()).toInt()
                    if (i in 0..29) add(i)
                    d = d.plusDays(1)
                }
            }
        }

        val todays = live.filter { dayOf(it, zone) <= today }
        val headline = when {
            todays.isEmpty() -> "Nothing left today"
            else -> {
                val first = todays.first()
                val at = if (first.allDay) "today" else "at " + time.format(Instant.ofEpochMilli(first.begin))
                first.title + " " + at + if (todays.size > 1) " · +${todays.size - 1} more" else ""
            }
        }

        // The month's outlook: each series once ("Training - Day 3" and "Day 4" are one thing), with its first date.
        val later = live.filter { dayOf(it, zone) > today }
        val outlook = if (st.summary.items == 0 || later.isEmpty()) null else later
            .distinctBy { it.title.replace(SERIES, "").lowercase(locale) }
            .take(st.summary.items)
            .joinToString(" · ") { shortDate.format(dayOf(it, zone)) + " " + it.title.replace(SERIES, "") }

        val rows = later.map { e ->
            val meta = date.format(dayOf(e, zone)) + if (e.allDay) "" else " · " + time.format(Instant.ofEpochMilli(e.begin))
            BriefRow(e.id * 31 + e.begin, e.title, meta, e)
        }

        val flight = if (!st.contextCards) null else live.firstOrNull {
            !it.allDay && (FLIGHT_WORD.containsMatchIn(it.title) || FLIGHT_NO.containsMatchIn(it.title)) &&
                (it.begin - now in 0L..3 * 3_600_000L || now in it.begin..it.end)
        }
        return BriefView(headline, outlook, rows, busy, flight)
    }
}
