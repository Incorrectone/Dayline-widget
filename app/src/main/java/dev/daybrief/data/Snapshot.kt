package dev.daybrief.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Weather(
    val tempC: Double,
    val code: Int,
    val isDay: Boolean,
    val hiC: Double?,
    val loC: Double?,
    val windKmh: Double? = null,
    val windDirDeg: Int? = null,
    val aqi: Int? = null,
)
data class Ut1Point(val mjd: Int, val value: Double)
data class Event(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val isHoliday: Boolean = false,
    val isBirthdayCalendar: Boolean = false,
    val isFlight: Boolean = false,
    val flightNumber: String? = null,
)

data class LiveFlightStatus(
    val flightIata: String,
    val status: String,              // scheduled, en-route, landed, cancelled
    val delayMinutes: Int? = null,
    val depIata: String? = null,
    val arrIata: String? = null,
    val depTerminal: String? = null,
    val depGate: String? = null,
    val depEstTime: String? = null,
    val arrEstTime: String? = null,
    val fetchedAt: Long = 0L,
)

data class NowPlaying(
    val title: String,
    val artist: String? = null,
    val detectedAt: Long = 0L,
    val sourcePackage: String? = null,
    val isPlaying: Boolean = true,
) {
    val isControllable: Boolean get() = !sourcePackage.isNullOrBlank()

    fun displayText(includeArtist: Boolean = true): String =
        if (includeArtist && !artist.isNullOrBlank()) "$title · $artist" else title
}

/** All that the widget draws, saved after each refresh. Each part keeps its last good value when a source fails. */
data class Snapshot(
    val at: Long = 0,
    val weather: Weather? = null,
    val weatherAt: Long = 0,
    val ut1: List<Ut1Point> = emptyList(),
    val events: List<Event>? = null,   // null: no calendar permission yet
    val aiOutlook: String? = null,
    val aiKey: String? = null,
    val flightStatus: LiveFlightStatus? = null,
    val nowPlaying: NowPlaying? = null,
    val weatherLoc: String? = null,    // "lat,lon" the weather was fetched for: old weather never shows for a new place
)

object SnapshotStore {
    private const val FILE = "snapshot"
    private const val KEY = "json"
    const val NOW_PLAYING_MAX_AGE_MS = 15L * 60_000L

    fun load(context: Context): Snapshot {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return Snapshot()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(Snapshot())
    }

    @Synchronized
    fun save(context: Context, s: Snapshot) {
        write(context, s)
    }

    private fun write(context: Context, s: Snapshot) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, encode(s).toString()).apply()
    }

    /**
     * Saves a refresh result but keeps the Now Playing track stored now: the listener may have updated it
     * while the refresh was busy (cloud summaries can take minutes), and that newer track must not be lost.
     */
    @Synchronized
    fun saveRefresh(context: Context, s: Snapshot, keepNowPlaying: (NowPlaying?) -> NowPlaying?) {
        write(context, s.copy(nowPlaying = keepNowPlaying(load(context).nowPlaying)))
    }

    /** Atomically updates only the active Now Playing track without overwriting other snapshot fields. */
    @Synchronized
    fun updateNowPlaying(context: Context, track: NowPlaying?): Boolean {
        val current = load(context)
        if (current.nowPlaying?.title == track?.title &&
            current.nowPlaying?.artist == track?.artist &&
            current.nowPlaying?.sourcePackage == track?.sourcePackage &&
            current.nowPlaying?.isPlaying == track?.isPlaying
        ) {
            if (track == null) return false
            // Refresh timestamp quietly without triggering an unnecessary redraw if track is unchanged.
            write(context, current.copy(nowPlaying = track))
            return false
        }
        write(context, current.copy(nowPlaying = track))
        return true
    }

    private fun encode(s: Snapshot) = JSONObject().apply {
        put("at", s.at)
        put("weatherAt", s.weatherAt)
        s.weather?.let { w ->
            put("weather", JSONObject().apply {
                put("t", w.tempC); put("c", w.code); put("d", w.isDay)
                w.hiC?.let { put("hi", it) }; w.loC?.let { put("lo", it) }
                w.windKmh?.let { put("wSpd", it) }
                w.windDirDeg?.let { put("wDir", it) }
                w.aqi?.let { put("aqi", it) }
            })
        }
        put("ut1", JSONArray().apply { s.ut1.forEach { put(JSONArray().put(it.mjd).put(it.value)) } })
        s.events?.let { list ->
            put("events", JSONArray().apply {
                list.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("t", e.title)
                            .put("b", e.begin)
                            .put("e", e.end)
                            .put("a", e.allDay)
                            .put("hol", e.isHoliday)
                            .put("bcal", e.isBirthdayCalendar)
                            .put("flt", e.isFlight)
                            .apply { e.flightNumber?.let { put("fno", it) } },
                    )
                }
            })
        }
        s.weatherLoc?.let { put("wLoc", it) }
        s.aiOutlook?.let { put("ai", it) }
        s.aiKey?.let { put("aiKey", it) }
        s.flightStatus?.let { f ->
            put(
                "flightStatus",
                JSONObject()
                    .put("iata", f.flightIata)
                    .put("st", f.status)
                    .put("at", f.fetchedAt)
                    .apply {
                        f.delayMinutes?.let { put("del", it) }
                        f.depIata?.let { put("dep", it) }
                        f.arrIata?.let { put("arr", it) }
                        f.depTerminal?.let { put("term", it) }
                        f.depGate?.let { put("gate", it) }
                        f.depEstTime?.let { put("depEst", it) }
                        f.arrEstTime?.let { put("arrEst", it) }
                    },
            )
        }
        s.nowPlaying?.let { np ->
            put(
                "nowPlaying",
                JSONObject()
                    .put("t", np.title)
                    .put("at", np.detectedAt)
                    .put("play", np.isPlaying)
                    .apply {
                        np.artist?.let { put("a", it) }
                        np.sourcePackage?.let { put("pkg", it) }
                    },
            )
        }
    }

    private fun decode(j: JSONObject): Snapshot {
        val w = j.optJSONObject("weather")?.let {
            Weather(
                tempC = it.getDouble("t"),
                code = it.getInt("c"),
                isDay = it.optBoolean("d", true),
                hiC = if (it.has("hi")) it.getDouble("hi") else null,
                loC = if (it.has("lo")) it.getDouble("lo") else null,
                windKmh = if (it.has("wSpd")) it.optDouble("wSpd").takeIf { v -> !v.isNaN() } else null,
                windDirDeg = if (it.has("wDir")) it.optInt("wDir") else null,
                aqi = if (it.has("aqi")) it.optInt("aqi") else null,
            )
        }
        val ut1 = j.optJSONArray("ut1")?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { Ut1Point(it.getInt(0), it.getDouble(1)) } } }.orEmpty()
        val events = j.optJSONArray("events")?.let { a ->
            (0 until a.length()).map { i ->
                a.getJSONObject(i).let {
                    Event(
                        id = it.getLong("id"),
                        title = it.getString("t"),
                        begin = it.getLong("b"),
                        end = it.getLong("e"),
                        allDay = it.getBoolean("a"),
                        isHoliday = it.optBoolean("hol", false),
                        isBirthdayCalendar = it.optBoolean("bcal", false),
                        isFlight = it.optBoolean("flt", false),
                        flightNumber = if (it.has("fno")) it.optString("fno").takeIf { s -> s.isNotBlank() } else null,
                    )
                }
            }
        }
        val aiOutlook = if (j.has("ai")) j.optString("ai").takeIf { it.isNotBlank() } else null
        val aiKey = if (j.has("aiKey")) j.optString("aiKey").takeIf { it.isNotBlank() } else null
        val flightStatus = j.optJSONObject("flightStatus")?.let { f ->
            LiveFlightStatus(
                flightIata = f.optString("iata"),
                status = f.optString("st"),
                delayMinutes = if (f.has("del")) f.optInt("del") else null,
                depIata = f.optString("dep").takeIf { it.isNotBlank() },
                arrIata = f.optString("arr").takeIf { it.isNotBlank() },
                depTerminal = f.optString("term").takeIf { it.isNotBlank() },
                depGate = f.optString("gate").takeIf { it.isNotBlank() },
                depEstTime = f.optString("depEst").takeIf { it.isNotBlank() },
                arrEstTime = f.optString("arrEst").takeIf { it.isNotBlank() },
                fetchedAt = f.optLong("at", 0L),
            )
        }?.takeIf { it.flightIata.isNotBlank() }
        val nowPlaying = j.optJSONObject("nowPlaying")?.let { np ->
            val title = np.optString("t").trim()
            if (title.isBlank()) null
            else NowPlaying(
                title = title,
                artist = np.optString("a").trim().takeIf { it.isNotEmpty() },
                detectedAt = np.optLong("at", 0L),
                sourcePackage = np.optString("pkg").trim().takeIf { it.isNotEmpty() },
                isPlaying = np.optBoolean("play", true),
            )
        }
        val weatherLoc = if (j.has("wLoc")) j.optString("wLoc").takeIf { it.isNotBlank() } else null
        return Snapshot(j.optLong("at"), w, j.optLong("weatherAt"), ut1, events, aiOutlook, aiKey, flightStatus, nowPlaying, weatherLoc)
    }
}
