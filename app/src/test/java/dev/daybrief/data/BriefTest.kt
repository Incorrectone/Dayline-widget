package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class BriefTest {
    private val la = ZoneId.of("America/Los_Angeles")
    private val tokyo = ZoneId.of("Asia/Tokyo")

    private fun event(title: String, holiday: Boolean = false, birthdayCalendar: Boolean = false) =
        Event(1, title, 0L, 3_600_000L, allDay = false, isHoliday = holiday, isBirthdayCalendar = birthdayCalendar)

    @Test fun birthdaysByWordOrCalendar() {
        assertTrue(Brief.isBirthday(event("Sam's birthday")))
        assertTrue(Brief.isBirthday(event("Sam bday")))
        assertTrue(Brief.isBirthday(event("Sam B-Day drinks")))
        assertTrue(Brief.isBirthday(event("Sam", birthdayCalendar = true)))
        assertFalse(Brief.isBirthday(event("Birthdays planning")))
        assertFalse(Brief.isBirthday(event("Team dinner")))
    }

    @Test fun holidayCalendarsAreNeverPersonalBirthdays() {
        assertFalse(Brief.isBirthday(event("Queen's Birthday", holiday = true)))
    }

    @Test fun allDayEventsKeepTheirDateInEveryZone() {
        val day = LocalDate.of(2026, 12, 27)
        val begin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val e = Event(1, "Sam's birthday", begin, begin + 86_400_000L, allDay = true)
        assertEquals(day, Brief.dayOf(e, la))
        assertEquals(day, Brief.dayOf(e, tokyo))
    }

    @Test fun timedEventsUseTheLocalZone() {
        val begin = LocalDate.of(2026, 12, 19).atTime(23, 30).atZone(la).toInstant().toEpochMilli()
        val e = Event(1, "Late call", begin, begin + 3_600_000L, allDay = false)
        assertEquals(LocalDate.of(2026, 12, 19), Brief.dayOf(e, la))
        assertEquals(LocalDate.of(2026, 12, 20), Brief.dayOf(e, tokyo))
    }
}
