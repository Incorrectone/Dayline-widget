package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightDetectorTest {
    private val begin = 1_800_000_000_000L
    private val twoHours = 2 * 3_600_000L

    private fun detect(
        title: String,
        location: String = "",
        description: String = "",
        durationMs: Long = twoHours,
        allDay: Boolean = false,
        holiday: Boolean = false,
        birthday: Boolean = false,
    ) = FlightDetector.detect(title, location, description, begin, begin + durationMs, allDay, holiday, birthday)

    private fun assertFlight(title: String, location: String = "", number: String? = null) {
        val d = detect(title, location)
        assertTrue("expected a flight: \"$title\" / \"$location\"", d.isFlight)
        if (number != null) assertEquals(number, d.flightNumber)
    }

    private fun assertNotFlight(title: String, location: String = "") =
        assertFalse("expected no flight: \"$title\" / \"$location\"", detect(title, location).isFlight)

    @Test fun flightWordInTitle() = assertFlight("Flight to Berlin")

    @Test fun arrowRoutes() {
        assertFlight("DEL → BLR")
        assertFlight("DEL -> BLR")
        assertFlight("DEL to BLR")
    }

    @Test fun dashedRouteNeedsAFlightNumber() {
        assertFlight("DEL-BLR 6E 850", number = "6E 850")
        assertFlight("DEL - BLR (6E-850)", number = "6E 850")
        assertNotFlight("ENG - OPS")
        assertNotFlight("CEO – CFO")
    }

    @Test fun routeInsideALongerTitleIsNotEnough() {
        assertNotFlight("CEO - CFO lunch")
        assertNotFlight("AWS to GCP migration")
    }

    @Test fun knownAirlineNumberAlone() {
        assertFlight("LH 455", number = "LH 455")
        assertFlight("6E 850 to BLR", number = "6E 850")
        assertFlight("FZ-442", number = "FZ 442")
    }

    @Test fun yearAfterAnAirlineCodeIsNotAFlightNumber() {
        assertNotFlight("UK 2026 offsite")
        assertNotFlight("SG 2027 budget")
        assertNotFlight("ENG - OPS Q3 2026")
    }

    @Test fun yearLikeNumberCountsWithOtherFlightSigns() {
        assertFlight("Trip home UA 1987", location = "SFO Terminal 3", number = "UA 1987")
        assertFlight("DEL-BLR 6E 2024", number = "6E 2024")
        assertFlight("Flight UK 2026", number = "UK 2026")
    }

    @Test fun ambiguousAiNeedsAviationContext() {
        assertNotFlight("AI 101 lecture")
        assertNotFlight("AI 450")
        assertFlight("AI 450", location = "Delhi airport", number = "AI 450")
    }

    @Test fun everydayTitles() {
        assertNotFlight("Standup")
        assertNotFlight("Dentist")
        assertNotFlight("Team dinner")
    }

    @Test fun allDayHolidayBirthdayAndOddDurationsAreNeverFlights() {
        assertFalse(detect("Flight to Berlin", allDay = true).isFlight)
        assertFalse(detect("Flight to Berlin", holiday = true).isFlight)
        assertFalse(detect("Flight to Berlin", birthday = true).isFlight)
        assertFalse(detect("Flight to Berlin", durationMs = 10 * 60_000L).isFlight)
        assertFalse(detect("Flight to Berlin", durationMs = 30 * 3_600_000L).isFlight)
    }

    @Test fun noFlightMeansNoNumber() = assertNull(detect("UK 2026 offsite").flightNumber)

    @Test fun isDetectedTrustsTheCalendarTag() {
        val tagged = Event(1, "Trip", begin, begin + twoHours, allDay = false, isFlight = true)
        assertTrue(FlightDetector.isDetected(tagged))
        assertTrue(FlightDetector.isDetected(tagged.copy(isFlight = false, title = "DEL → BLR")))
        assertFalse(FlightDetector.isDetected(tagged.copy(isFlight = false)))
    }
}
