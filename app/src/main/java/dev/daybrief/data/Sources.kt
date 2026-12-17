package dev.daybrief.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private suspend fun httpGet(url: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 20_000
    c.setRequestProperty("User-Agent", "DayBrief/0.1 (Android)")
    headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
    try {
        if (c.responseCode !in 200..299) error("HTTP ${c.responseCode} from $url")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

/** Weather, wind, and optional US AQI from Open-Meteo: free, no key. Temperatures in Celsius, wind in km/h. */
object WeatherSource {
    suspend fun fetch(lat: Double, lon: Double, fetchAqi: Boolean = true): Weather {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,weather_code,is_day,wind_speed_10m,wind_direction_10m" +
                "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto",
            lat, lon,
        )
        val j = JSONObject(httpGet(url))
        val cur = j.getJSONObject("current")
        val daily = j.optJSONObject("daily")
        val windKmh = cur.optDouble("wind_speed_10m").takeIf { !it.isNaN() }
        val windDirDeg = cur.optDouble("wind_direction_10m").takeIf { !it.isNaN() }?.let { kotlin.math.round(it).toInt() }
        val aqi = if (fetchAqi) runCatching { fetchUsAqi(lat, lon) }.getOrNull() else null
        return Weather(
            tempC = cur.getDouble("temperature_2m"),
            code = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            hiC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() },
            loC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() },
            windKmh = windKmh,
            windDirDeg = windDirDeg,
            aqi = aqi,
        )
    }

    private suspend fun fetchUsAqi(lat: Double, lon: Double): Int? {
        val url = String.format(
            Locale.US,
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.2f&longitude=%.2f" +
                "&current=us_aqi&timezone=auto",
            lat, lon,
        )
        val j = JSONObject(httpGet(url))
        val cur = j.optJSONObject("current") ?: return null
        return cur.optDouble("us_aqi").takeIf { !it.isNaN() }?.let { kotlin.math.round(it).toInt() }
    }
}

/**
 * UT1 - UTC from the IERS file that the US Naval Observatory serves each day.
 * A line of finals2000A: MJD in columns 8-15, the UT1 flag (I measured, P predicted) in 58,
 * UT1-UTC in seconds in 59-68. Keeps the days around today.
 */
object Ut1Source {
    const val MJD_UNIX = 40587

    /** USNO's finals2000A.daily first; if USNO is down (it has had long outages), the IERS copy of the same data. */
    suspend fun fetch(nowMs: Long): List<Ut1Point> {
        val today = (nowMs / 86_400_000L).toInt() + MJD_UNIX
        return runCatching { fetchUsno(today) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: fetchIersCsv(today)
    }

    /**
     * IERS data centre CSV of the same daily series (`MJD;…;Type;UT1-UTC;…`, `;`-separated). Columns are found
     * by header name, not position: "UT1-UTC" and the "Type" column right before it (the file has several).
     */
    private suspend fun fetchIersCsv(today: Int): List<Ut1Point> =
        parseIersCsv(httpGet("https://datacenter.iers.org/data/csv/finals2000A.daily.csv"), today)

    internal fun parseIersCsv(text: String, today: Int): List<Ut1Point> {
        val lines = text.lines()
        val header = lines.firstOrNull()?.split(';')?.map { it.trim() }.orEmpty()
        val mjdCol = header.indexOf("MJD")
        val valueCol = header.indexOf("UT1-UTC")
        val typeCol = (valueCol - 1).takeIf { it >= 0 && header[it] == "Type" }
            ?: header.subList(0, maxOf(valueCol, 0)).lastIndexOf("Type")
        if (mjdCol < 0 || valueCol < 0 || typeCol < 0) {
            android.util.Log.w("DayBriefUT1", "IERS CSV header changed, no MJD/Type/UT1-UTC columns: $header")
            return emptyList()
        }
        val points = lines.drop(1).mapNotNull { l ->
            val c = l.split(';')
            if (c.size <= maxOf(mjdCol, valueCol, typeCol)) return@mapNotNull null
            val mjd = c[mjdCol].trim().toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val type = c[typeCol].trim()
            val v = c[valueCol].trim().toDoubleOrNull() ?: return@mapNotNull null
            if ((type != "final" && type != "prediction") || kotlin.math.abs(v) >= 1 || mjd < today - 2 || mjd > today + 10) null
            else Ut1Point(mjd, v)
        }
        if (points.isEmpty()) android.util.Log.w("DayBriefUT1", "IERS CSV parsed but had no UT1 points around MJD $today")
        return points
    }

    private suspend fun fetchUsno(today: Int): List<Ut1Point> =
        parseUsno(httpGet("https://maia.usno.navy.mil/ser7/finals2000A.daily"), today)

    /** finals2000A.daily fixed columns: MJD 8–15, I/P flag 58, UT1−UTC 59–68; only today −2 … +10 is kept. */
    internal fun parseUsno(text: String, today: Int): List<Ut1Point> =
        text.lineSequence().mapNotNull { l ->
            if (l.length < 68) return@mapNotNull null
            val mjd = l.substring(7, 15).trim().toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val flag = l[57]
            val v = l.substring(58, 68).trim().toDoubleOrNull() ?: return@mapNotNull null
            if ((flag != 'I' && flag != 'P') || kotlin.math.abs(v) >= 1 || mjd < today - 2 || mjd > today + 10) null
            else Ut1Point(mjd, v)
        }.toList()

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
    private val HOLIDAY_CAL = Regex("""\bholidays?\b""", RegexOption.IGNORE_CASE)
    private val BIRTHDAY_CAL = Regex("""\bbirthdays?\b""", RegexOption.IGNORE_CASE)
    private const val MAX_EVENTS = 250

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
            CalendarContract.Instances.OWNER_ACCOUNT,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        )
        val deduped = linkedMapOf<String, Event>()
        context.contentResolver.query(
            builder.build(), projection, "${CalendarContract.Instances.VISIBLE} = 1", null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            // Enough for a busy 31 days: a low cap filled up early and left the later days' dots empty.
            while (c.moveToNext() && deduped.size < MAX_EVENTS) {
                val title = c.getString(1)?.trim().orEmpty()
                if (title.isEmpty()) continue
                // Cancelled occurrences and invitations the person declined don't make a day busy.
                if (!c.isNull(9) && c.getInt(9) == CalendarContract.Events.STATUS_CANCELED) continue
                if (!c.isNull(10) && c.getInt(10) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                val begin = c.getLong(2)
                val end = c.getLong(3)
                val allDay = c.getInt(4) == 1
                val owner = c.getString(5).orEmpty()
                val calName = c.getString(6).orEmpty()
                val location = c.getString(7).orEmpty()
                val description = c.getString(8).orEmpty()
                val isHoliday = owner.contains("#holiday@", ignoreCase = true) || HOLIDAY_CAL.containsMatchIn(calName)
                val isBirthdayCal = !isHoliday && (owner.contains("#contacts@", ignoreCase = true) || BIRTHDAY_CAL.containsMatchIn(calName))
                val flight = FlightDetector.detect(title, location, description, begin, end, allDay, isHoliday, isBirthdayCal)
                val key = "${title.lowercase(Locale.ROOT)}|$begin|$end|$allDay"
                val existing = deduped[key]
                if (existing == null) {
                    deduped[key] = Event(
                        id = c.getLong(0),
                        title = title,
                        begin = begin,
                        end = end,
                        allDay = allDay,
                        isHoliday = isHoliday,
                        isBirthdayCalendar = isBirthdayCal,
                        isFlight = flight.isFlight,
                        flightNumber = flight.flightNumber,
                    )
                } else {
                    deduped[key] = existing.copy(
                        isHoliday = existing.isHoliday && isHoliday,
                        isBirthdayCalendar = existing.isBirthdayCalendar || isBirthdayCal,
                        isFlight = existing.isFlight || flight.isFlight,
                        flightNumber = existing.flightNumber ?: flight.flightNumber,
                    )
                }
            }
        }
        return deduped.values.toList()
    }
}

/**
 * Optional BYOK live flight status lookup supporting Aviationstack, AeroDataBox (RapidAPI), and AirLabs.
 * Sends only the public IATA flight number (e.g. "6E850") and the user's API key over HTTPS.
 */
object FlightStatusSource {
    private const val TAG = "DayBriefFlight"
    private const val MAX_MATCH_DRIFT_MS = 12 * 3_600_000L
    private const val PRE_DEPARTURE_LANDED_GUARD_MS = 30 * 60_000L
    private val TIME_PART = Regex("""(\d{2}:\d{2})""")
    private val LOCAL_DT_PART = Regex("""(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2}(?::\d{2})?)""")

    fun normalizeIata(flightNumber: String): String =
        flightNumber.replace(Regex("""[\s-]"""), "").uppercase(Locale.US)

    suspend fun fetch(
        provider: FlightProvider,
        flightNumber: String,
        apiKey: String,
        flightBeginMs: Long,
        zone: ZoneId,
        nowMs: Long,
    ): LiveFlightStatus? {
        val iata = normalizeIata(flightNumber)
        val key = apiKey.trim()
        if (iata.length < 3 || key.isEmpty()) return null
        return try {
            val result = when (provider) {
                FlightProvider.AVIATIONSTACK -> fetchAviationstack(iata, key, flightBeginMs, zone, nowMs)
                FlightProvider.AERODATABOX -> fetchAeroDataBox(iata, key, flightBeginMs, zone, nowMs)
                FlightProvider.AIRLABS -> fetchAirLabs(iata, key, flightBeginMs, nowMs)
            }
            Log.d(TAG, "$provider $iata -> ${result?.status ?: "no matching leg"} (delay=${result?.delayMinutes})")
            result
        } catch (t: Throwable) {
            Log.w(TAG, "$provider $iata lookup failed: ${t.javaClass.simpleName}: ${t.message?.replace(key, "***")}")
            null
        }
    }

    private suspend fun fetchAviationstack(
        iata: String,
        apiKey: String,
        flightBeginMs: Long,
        zone: ZoneId,
        nowMs: Long,
    ): LiveFlightStatus? {
        val url = "https://api.aviationstack.com/v1/flights?access_key=${URLEncoder.encode(apiKey, "UTF-8")}" +
            "&flight_iata=${URLEncoder.encode(iata, "UTF-8")}&limit=10"
        return parseAviationstack(httpGet(url), iata, flightBeginMs, zone, nowMs)
    }

    /** Picks the leg matching the calendar flight (date ±1, departure ±12 h, no "landed" before departure). */
    internal fun parseAviationstack(body: String, iata: String, flightBeginMs: Long, zone: ZoneId, nowMs: Long): LiveFlightStatus? {
        val root = JSONObject(body)
        root.optJSONObject("error")?.let { err ->
            Log.w(TAG, "Aviationstack API error: ${err.optString("type")} ${err.optString("info")}")
            return null
        }
        val data = root.optJSONArray("data") ?: return null
        val expectedDate = Instant.ofEpochMilli(flightBeginMs).atZone(zone).toLocalDate()

        var bestObj: JSONObject? = null
        var bestDiff = Long.MAX_VALUE
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val dep = item.optJSONObject("departure")
            val depMs = parseAviationstackDepMs(dep, zone)
            val dateStr = cleanStr(item.optString("flight_date"))
            val dateOk = dateStr == null || runCatching {
                abs(LocalDate.parse(dateStr).toEpochDay() - expectedDate.toEpochDay()) <= 1
            }.getOrDefault(false)
            if (!dateOk) continue

            val diff = if (depMs != null) abs(depMs - flightBeginMs) else Long.MAX_VALUE
            if (depMs != null && diff > MAX_MATCH_DRIFT_MS) continue
            if (depMs == null && dateStr != expectedDate.toString()) continue

            val candidateStatus = normalizeStatus(item.optString("flight_status"))
            if (candidateStatus == "landed" && nowMs < flightBeginMs - PRE_DEPARTURE_LANDED_GUARD_MS) continue

            if (diff < bestDiff) {
                bestDiff = diff
                bestObj = item
            }
        }
        val f = bestObj ?: return null
        val status = normalizeStatus(f.optString("flight_status")) ?: return null
        val dep = f.optJSONObject("departure")
        val arr = f.optJSONObject("arrival")
        val delay = optNonNegInt(dep, "delay") ?: optNonNegInt(arr, "delay")
        return LiveFlightStatus(
            flightIata = iata,
            status = status,
            delayMinutes = delay,
            depIata = cleanStr(dep?.optString("iata")),
            arrIata = cleanStr(arr?.optString("iata")),
            depTerminal = cleanStr(dep?.optString("terminal")),
            depGate = cleanStr(dep?.optString("gate")),
            depEstTime = extractTime(cleanStr(dep?.optString("estimated")) ?: dep?.optString("scheduled")),
            arrEstTime = extractTime(cleanStr(arr?.optString("estimated")) ?: arr?.optString("scheduled")),
            fetchedAt = nowMs,
        )
    }

    private suspend fun fetchAeroDataBox(
        iata: String,
        apiKey: String,
        flightBeginMs: Long,
        zone: ZoneId,
        nowMs: Long,
    ): LiveFlightStatus? {
        val localDate = DateTimeFormatter.ISO_LOCAL_DATE.format(Instant.ofEpochMilli(flightBeginMs).atZone(zone))
        val url = "https://aerodatabox.p.rapidapi.com/flights/number/${URLEncoder.encode(iata, "UTF-8")}/$localDate"
        val body = httpGet(
            url,
            headers = mapOf(
                "X-RapidAPI-Key" to apiKey,
                "X-RapidAPI-Host" to "aerodatabox.p.rapidapi.com",
            ),
        )
        return parseAeroDataBox(body, iata, flightBeginMs, nowMs)
    }

    internal fun parseAeroDataBox(body: String, iata: String, flightBeginMs: Long, nowMs: Long): LiveFlightStatus? {
        val arrJson = JSONArray(body)
        var bestObj: JSONObject? = null
        var bestDiff = Long.MAX_VALUE
        for (i in 0 until arrJson.length()) {
            val item = arrJson.optJSONObject(i) ?: continue
            val depUtc = item.optJSONObject("departure")?.optJSONObject("scheduledTime")?.optString("utc")
            val depMs = parseIsoUtcMs(depUtc)
            val diff = if (depMs != null) abs(depMs - flightBeginMs) else MAX_MATCH_DRIFT_MS
            if (depMs != null && diff > MAX_MATCH_DRIFT_MS) continue

            val candidateStatus = normalizeAeroStatus(item.optString("status"))
            if (candidateStatus == "landed" && nowMs < flightBeginMs - PRE_DEPARTURE_LANDED_GUARD_MS) continue

            if (diff < bestDiff) {
                bestDiff = diff
                bestObj = item
            }
        }
        val f = bestObj ?: return null
        val status = normalizeAeroStatus(f.optString("status"))
        val dep = f.optJSONObject("departure")
        val arr = f.optJSONObject("arrival")
        val depSched = dep?.optJSONObject("scheduledTime")?.optString("utc")
        val depRev = dep?.optJSONObject("revisedTime")?.optString("utc")
        val delay = diffMinutes(depSched, depRev)
        return LiveFlightStatus(
            flightIata = iata,
            status = status,
            delayMinutes = delay,
            depIata = cleanStr(dep?.optJSONObject("airport")?.optString("iata")),
            arrIata = cleanStr(arr?.optJSONObject("airport")?.optString("iata")),
            depTerminal = cleanStr(dep?.optString("terminal")),
            depGate = cleanStr(dep?.optString("gate")),
            depEstTime = extractTime(
                cleanStr(dep?.optJSONObject("revisedTime")?.optString("local"))
                    ?: dep?.optJSONObject("scheduledTime")?.optString("local"),
            ),
            arrEstTime = extractTime(
                cleanStr(arr?.optJSONObject("revisedTime")?.optString("local"))
                    ?: arr?.optJSONObject("scheduledTime")?.optString("local"),
            ),
            fetchedAt = nowMs,
        )
    }

    private suspend fun fetchAirLabs(
        iata: String,
        apiKey: String,
        flightBeginMs: Long,
        nowMs: Long,
    ): LiveFlightStatus? {
        val url = "https://airlabs.co/api/v9/flight?flight_iata=${URLEncoder.encode(iata, "UTF-8")}" +
            "&api_key=${URLEncoder.encode(apiKey, "UTF-8")}"
        return parseAirLabs(httpGet(url), iata, flightBeginMs, nowMs)
    }

    internal fun parseAirLabs(body: String, iata: String, flightBeginMs: Long, nowMs: Long): LiveFlightStatus? {
        val root = JSONObject(body)
        val r = root.optJSONObject("response") ?: return null
        val status = normalizeStatus(r.optString("status")) ?: return null

        val depTsSec = if (!r.isNull("dep_time_ts") && r.has("dep_time_ts")) r.optLong("dep_time_ts", -1L) else -1L
        val depMs = if (depTsSec > 0L) depTsSec * 1000L else parseUtcLocalFormatMs(r.optString("dep_time_utc"))
        if (depMs != null && abs(depMs - flightBeginMs) > MAX_MATCH_DRIFT_MS) return null
        if (status == "landed" && nowMs < flightBeginMs - PRE_DEPARTURE_LANDED_GUARD_MS) return null

        val delay = listOf("dep_delayed", "delayed", "arr_delayed").firstNotNullOfOrNull { optNonNegInt(r, it) }
        return LiveFlightStatus(
            flightIata = iata,
            status = status,
            delayMinutes = delay,
            depIata = cleanStr(r.optString("dep_iata")),
            arrIata = cleanStr(r.optString("arr_iata")),
            depTerminal = cleanStr(r.optString("dep_terminal")),
            depGate = cleanStr(r.optString("dep_gate")),
            depEstTime = extractTime(cleanStr(r.optString("dep_estimated")) ?: r.optString("dep_time")),
            arrEstTime = extractTime(cleanStr(r.optString("arr_estimated")) ?: r.optString("arr_time")),
            fetchedAt = nowMs,
        )
    }

    private fun normalizeStatus(raw: String): String? = when (raw.trim().lowercase(Locale.US)) {
        "" -> null
        "active", "en-route" -> "en-route"
        "landed" -> "landed"
        "cancelled", "canceled" -> "cancelled"
        else -> "scheduled"
    }

    private fun normalizeAeroStatus(raw: String): String {
        val s = raw.trim().lowercase(Locale.US)
        return when {
            s.contains("cancel") -> "cancelled"
            s.contains("arrived") || s.contains("landed") -> "landed"
            s.contains("enroute") || s.contains("departed") || s.contains("approach") -> "en-route"
            else -> "scheduled"
        }
    }

    /** Aviationstack formats departure.scheduled in local airport wall-clock time with a literal "+00:00". */
    private fun parseAviationstackDepMs(dep: JSONObject?, fallbackZone: ZoneId): Long? {
        val raw = cleanStr(dep?.optString("scheduled")) ?: return null
        val match = LOCAL_DT_PART.find(raw) ?: return null
        val tzName = cleanStr(dep?.optString("timezone"))
        val depZone = tzName?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
        return runCatching {
            val ldt = LocalDateTime.parse("${match.groupValues[1]}T${match.groupValues[2]}")
            ldt.atZone(depZone).toInstant().toEpochMilli()
        }.getOrNull()
    }

    private fun parseIsoUtcMs(raw: String?): Long? {
        val clean = cleanStr(raw) ?: return null
        return runCatching { OffsetDateTime.parse(clean.replace(" ", "T")).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun parseUtcLocalFormatMs(raw: String?): Long? {
        val clean = cleanStr(raw) ?: return null
        val match = LOCAL_DT_PART.find(clean) ?: return null
        return runCatching {
            LocalDateTime.parse("${match.groupValues[1]}T${match.groupValues[2]}")
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
        }.getOrNull()
    }

    private fun optNonNegInt(obj: JSONObject?, key: String): Int? =
        if (obj != null && !obj.isNull(key) && obj.has(key)) obj.optInt(key, -1).takeIf { it >= 0 } else null

    private fun cleanStr(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

    private fun extractTime(raw: String?): String? {
        val clean = cleanStr(raw) ?: return null
        return TIME_PART.find(clean)?.groupValues?.getOrNull(1)
    }

    private fun diffMinutes(scheduledUtc: String?, revisedUtc: String?): Int? {
        val sMs = parseIsoUtcMs(scheduledUtc) ?: return null
        val rMs = parseIsoUtcMs(revisedUtc) ?: return null
        return ((rMs - sMs) / 60_000L).toInt().takeIf { it >= 0 }
    }
}
