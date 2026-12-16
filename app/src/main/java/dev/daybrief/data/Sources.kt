package dev.daybrief.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 20_000
    c.setRequestProperty("User-Agent", "DayBrief/0.1 (Android)")
    try {
        if (c.responseCode !in 200..299) error("HTTP ${c.responseCode} from $url")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

/** Weather from Open-Meteo: free, no key. Temperatures in Celsius. */
object WeatherSource {
    suspend fun fetch(lat: Double, lon: Double): Weather {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min" +
                "&forecast_days=1&timezone=auto",
            lat, lon,
        )
        val j = JSONObject(httpGet(url))
        val cur = j.getJSONObject("current")
        val daily = j.optJSONObject("daily")
        return Weather(
            tempC = cur.getDouble("temperature_2m"),
            code = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            hiC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() },
            loC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() },
        )
    }
}

/**
 * UT1 - UTC from the IERS file that the US Naval Observatory serves each day.
 * A line of finals2000A: MJD in columns 8-15, the UT1 flag (I measured, P predicted) in 58,
 * UT1-UTC in seconds in 59-68. Keeps the days around today.
 */
object Ut1Source {
    const val MJD_UNIX = 40587

    suspend fun fetch(nowMs: Long): List<Ut1Point> {
        val today = (nowMs / 86_400_000L).toInt() + MJD_UNIX
        return httpGet("https://maia.usno.navy.mil/ser7/finals2000A.daily").lineSequence().mapNotNull { l ->
            if (l.length < 68) return@mapNotNull null
            val mjd = l.substring(7, 15).trim().toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val flag = l[57]
            val v = l.substring(58, 68).trim().toDoubleOrNull() ?: return@mapNotNull null
            if ((flag != 'I' && flag != 'P') || kotlin.math.abs(v) >= 1 || mjd < today - 2 || mjd > today + 10) null
            else Ut1Point(mjd, v)
        }.toList()
    }

    /** The value at a moment, eased between the daily values (not across a leap second's jump). */
    fun at(points: List<Ut1Point>, nowMs: Long): Double? {
        val m = nowMs / 86_400_000.0 + MJD_UNIX
        val a = points.firstOrNull { it.mjd == kotlin.math.floor(m).toInt() } ?: return null
        val b = points.firstOrNull { it.mjd == a.mjd + 1 }
        return if (b != null && kotlin.math.abs(b.value - a.value) < 0.5) a.value + (b.value - a.value) * (m - a.mjd) else a.value
    }
}

/** The phone's own calendars: no sign-in. Needs READ_CALENDAR. */
object CalendarSource {
    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun read(context: Context, nowMs: Long, days: Int = 31): List<Event>? {
        if (!hasPermission(context)) return null
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, nowMs - 86_400_000L)
        ContentUris.appendId(builder, nowMs + days * 86_400_000L)
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val out = mutableListOf<Event>()
        context.contentResolver.query(
            builder.build(), projection, "${CalendarContract.Instances.VISIBLE} = 1", null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 80) {
                val title = c.getString(1)?.trim().orEmpty()
                if (title.isEmpty()) continue
                out += Event(id = c.getLong(0), title = title, begin = c.getLong(2), end = c.getLong(3), allDay = c.getInt(4) == 1)
            }
        }
        return out
    }
}
