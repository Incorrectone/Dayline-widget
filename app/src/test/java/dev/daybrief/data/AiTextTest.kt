package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class AiTextTest {
    @Test fun cleanOutputStripsLabelsMarkdownAndQuotes() {
        assertEquals("Busy week ahead.", AiBrief.cleanOutput("Output: **Busy week**\nahead."))
        assertEquals("Quiet weekend.", AiBrief.cleanOutput("\"Quiet weekend.\""))
        assertEquals("Two trips.", AiBrief.cleanOutput("summary:   Two   trips."))
    }

    @Test fun cleanOutputRejectsEmptyOrRunawayText() {
        assertNull(AiBrief.cleanOutput("ok"))
        assertNull(AiBrief.cleanOutput("   "))
        assertNull(AiBrief.cleanOutput("word ".repeat(80)))
    }

    @Test fun upcomingEventsStartTomorrowAndSkipHolidaysWhenAsked() {
        val zone = ZoneId.of("Europe/Berlin")
        val today = LocalDate.of(2026, 12, 18)
        val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        fun timed(id: Long, day: LocalDate, h: Int) =
            day.atTime(h, 0).atZone(zone).toInstant().toEpochMilli().let { Event(id, "E$id", it, it + 3_600_000L, false) }
        fun allDay(id: Long, day: LocalDate, holiday: Boolean = false) =
            day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                .let { Event(id, "A$id", it, it + 86_400_000L, true, isHoliday = holiday) }

        val events = listOf(
            timed(1, today, 15),                  // later today: not "upcoming" for the outlook
            timed(2, today.plusDays(1), 9),
            allDay(3, today.plusDays(2), holiday = true),
            allDay(4, today.plusDays(3)),
        )
        assertEquals(listOf(2L, 3L, 4L), AiBrief.upcomingEvents(events, true, today, now, zone).map { it.id })
        assertEquals(listOf(2L, 4L), AiBrief.upcomingEvents(events, false, today, now, zone).map { it.id })
    }

    @Test fun onlyPlainGeminiTextModelsAreOffered() {
        val gen = listOf("generateContent", "countTokens")
        assertTrue(CloudBrief.isUsableTextModel("gemini-flash-lite-latest", gen, 8192))
        assertTrue(CloudBrief.isUsableTextModel("gemini-3.1-flash-lite", gen, null))
        assertFalse(CloudBrief.isUsableTextModel("gemma-3-27b-it", gen, 8192))
        assertFalse(CloudBrief.isUsableTextModel("gemini-embedding-001", listOf("embedContent"), 1))
        assertFalse(CloudBrief.isUsableTextModel("gemini-2.5-flash-preview-tts", gen, 8192))
        assertFalse(CloudBrief.isUsableTextModel("gemini-3-flash-image", gen, 8192))
        assertFalse(CloudBrief.isUsableTextModel("gemini-3-flash", listOf("countTokens"), 8192))
        assertFalse(CloudBrief.isUsableTextModel("gemini-3-flash", gen, 128))
    }
}
