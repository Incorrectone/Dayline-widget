package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class FlightStatusParsingTest {
    private val la = ZoneId.of("America/Los_Angeles")

    /** LH 455 in the calendar: Sat 2026-12-19 08:00 in San Francisco (16:00 UTC). */
    private val begin = LocalDateTime.of(2026, 12, 19, 8, 0).atZone(la).toInstant().toEpochMilli()
    private val hour = 3_600_000L

    @Test fun flightNumbersAreNormalized() {
        assertEquals("LH455", FlightStatusSource.normalizeIata("lh 455"))
        assertEquals("6E850", FlightStatusSource.normalizeIata("6E-850"))
    }

    // Aviationstack -----------------------------------------------------------------------------

    private fun aviationstackLeg(date: String, status: String, time: String = "08:00", delay: Int? = null) = """
        {"flight_date":"$date","flight_status":"$status",
         "departure":{"iata":"SFO","timezone":"America/Los_Angeles","scheduled":"${date}T$time:00+00:00",
                      "estimated":"${date}T08:20:00+00:00","delay":${delay ?: "null"},"terminal":"I","gate":"G94"},
         "arrival":{"iata":"FRA","scheduled":"2026-12-20T04:00:00+00:00","estimated":null,"delay":null}}
    """

    @Test fun aviationstackReadsTheMatchingLeg() {
        val body = """{"data":[${aviationstackLeg("2026-12-19", "active", delay = 20)}]}"""
        val s = FlightStatusSource.parseAviationstack(body, "LH455", begin, la, begin - hour)
        assertNotNull(s)
        assertEquals("en-route", s!!.status)
        assertEquals(20, s.delayMinutes)
        assertEquals("SFO", s.depIata)
        assertEquals("FRA", s.arrIata)
        assertEquals("G94", s.depGate)
        assertEquals("08:20", s.depEstTime)
    }

    @Test fun aviationstackSkipsYesterdaysLeg() {
        val body = """{"data":[${aviationstackLeg("2026-12-18", "landed")},${aviationstackLeg("2026-12-19", "scheduled")}]}"""
        assertEquals("scheduled", FlightStatusSource.parseAviationstack(body, "LH455", begin, la, begin - hour)?.status)
    }

    @Test fun aviationstackRejectsLandedBeforeDeparture() {
        val body = """{"data":[${aviationstackLeg("2026-12-19", "landed")}]}"""
        assertNull(FlightStatusSource.parseAviationstack(body, "LH455", begin, la, begin - 2 * hour))
    }

    @Test fun aviationstackApiErrorGivesNothing() {
        val body = """{"error":{"code":101,"type":"invalid_access_key","info":"bad key"}}"""
        assertNull(FlightStatusSource.parseAviationstack(body, "LH455", begin, la, begin))
    }

    // AeroDataBox -------------------------------------------------------------------------------

    @Test fun aeroDataBoxReadsDelayFromTheRevisedTime() {
        val body = """[{"status":"Departed",
            "departure":{"airport":{"iata":"SFO"},"terminal":"I","gate":"G94",
              "scheduledTime":{"utc":"2026-12-19 16:00Z","local":"2026-12-19 08:00-08:00"},
              "revisedTime":{"utc":"2026-12-19 16:25Z","local":"2026-12-19 08:25-08:00"}},
            "arrival":{"airport":{"iata":"FRA"},
              "scheduledTime":{"utc":"2026-12-20 03:00Z","local":"2026-12-20 04:00+01:00"}}}]"""
        val s = FlightStatusSource.parseAeroDataBox(body, "LH455", begin, begin + hour)
        assertNotNull(s)
        assertEquals("en-route", s!!.status)
        assertEquals(25, s.delayMinutes)
        assertEquals("08:25", s.depEstTime)
        assertEquals("04:00", s.arrEstTime)
        assertEquals("SFO", s.depIata)
    }

    @Test fun aeroDataBoxIgnoresLegsFarFromTheCalendarTime() {
        val body = """[{"status":"Arrived","departure":{"scheduledTime":{"utc":"2026-12-18 16:00Z"}}}]"""
        assertNull(FlightStatusSource.parseAeroDataBox(body, "LH455", begin, begin))
    }

    // AirLabs -----------------------------------------------------------------------------------

    @Test fun airLabsReadsTheResponse() {
        val body = """{"response":{"status":"scheduled","dep_time_ts":${begin / 1000},"dep_iata":"SFO","arr_iata":"FRA",
            "dep_terminal":"I","dep_gate":"G94","dep_delayed":15,"dep_estimated":"2026-12-19 08:15","arr_time":"2026-12-20 04:00"}}"""
        val s = FlightStatusSource.parseAirLabs(body, "LH455", begin, begin - hour)
        assertNotNull(s)
        assertEquals("scheduled", s!!.status)
        assertEquals(15, s.delayMinutes)
        assertEquals("08:15", s.depEstTime)
        assertEquals("04:00", s.arrEstTime)
    }

    @Test fun airLabsRejectsAnotherDaysFlight() {
        val body = """{"response":{"status":"landed","dep_time_ts":${(begin - 24 * hour) / 1000}}}"""
        assertNull(FlightStatusSource.parseAirLabs(body, "LH455", begin, begin - hour))
    }

    @Test fun airLabsWithoutAResponseGivesNothing() {
        assertNull(FlightStatusSource.parseAirLabs("""{"error":{"message":"Unknown api_key"}}""", "LH455", begin, begin))
    }
}
