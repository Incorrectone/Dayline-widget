package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Ut1SourceTest {
    private val today = 61392  // MJD of 2026-12-18

    /** One finals2000A.daily line: MJD in columns 8–15, I/P flag in 58, UT1−UTC in 59–68. */
    private fun usnoLine(mjd: Int, flag: Char, value: String): String {
        val c = CharArray(80) { ' ' }
        "%8.2f".format(java.util.Locale.US, mjd.toDouble()).forEachIndexed { i, ch -> c[7 + i] = ch }
        c[57] = flag
        "%10s".format(value).forEachIndexed { i, ch -> c[58 + i] = ch }
        return String(c)
    }

    private fun msAt(mjd: Double): Long = ((mjd - Ut1Source.MJD_UNIX) * 86_400_000L).toLong()

    @Test fun usnoKeepsFinalAndPredictedValuesAroundToday() {
        val text = listOf(
            usnoLine(today - 3, 'I', "-0.1040000"),   // too old
            usnoLine(today, 'I', "-0.1060000"),
            usnoLine(today + 1, 'P', "-0.1070000"),
            usnoLine(today + 2, ' ', "-0.1080000"),   // no flag: no value yet
            usnoLine(today + 11, 'P', "-0.1150000"),  // too far ahead
            "short line",
        ).joinToString("\n")
        assertEquals(
            listOf(Ut1Point(today, -0.106), Ut1Point(today + 1, -0.107)),
            Ut1Source.parseUsno(text, today),
        )
    }

    @Test fun iersCsvFindsColumnsByHeader() {
        val text = """
            MJD;Year;Month;Day;Type;x_pole;Type;UT1-UTC;sigma_UT1-UTC
            ${today - 1};2026;12;17;final;0.1;final;-0.1050;0.0001
            $today;2026;12;18;final;0.1;prediction;-0.1060;0.0001
            ${today + 1};2026;12;19;;;;;
            ${today + 20};2027;1;7;prediction;0.1;prediction;-0.1200;0.0001
        """.trimIndent()
        assertEquals(
            listOf(Ut1Point(today - 1, -0.105), Ut1Point(today, -0.106)),
            Ut1Source.parseIersCsv(text, today),
        )
    }

    @Test fun iersCsvWithAnUnknownHeaderGivesNothing() {
        assertEquals(emptyList<Ut1Point>(), Ut1Source.parseIersCsv("a;b;c\n1;2;3", today))
    }

    @Test fun valueIsInterpolatedThroughTheDay() {
        val points = listOf(Ut1Point(today, -0.100), Ut1Point(today + 1, -0.200))
        assertEquals(-0.100, Ut1Source.at(points, msAt(today.toDouble()))!!, 1e-9)
        assertEquals(-0.150, Ut1Source.at(points, msAt(today + 0.5))!!, 1e-9)
    }

    @Test fun noInterpolationAcrossALeapSecond() {
        val points = listOf(Ut1Point(today, -0.400), Ut1Point(today + 1, 0.600))
        assertEquals(-0.400, Ut1Source.at(points, msAt(today + 0.5))!!, 1e-9)
    }

    @Test fun lastKnownDayIsHeldAndMissingDaysGiveNull() {
        val points = listOf(Ut1Point(today, -0.100))
        assertEquals(-0.100, Ut1Source.at(points, msAt(today + 0.9))!!, 1e-9)
        assertNull(Ut1Source.at(points, msAt(today + 1.5)))
    }
}
