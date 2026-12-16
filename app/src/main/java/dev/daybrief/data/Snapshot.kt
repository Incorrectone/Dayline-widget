package dev.daybrief.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Weather(val tempC: Double, val code: Int, val isDay: Boolean, val hiC: Double?, val loC: Double?)
data class Ut1Point(val mjd: Int, val value: Double)
data class Event(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean)

/** All that the widget draws, saved after each refresh. Each part keeps its last good value when a source fails. */
data class Snapshot(
    val at: Long = 0,
    val weather: Weather? = null,
    val weatherAt: Long = 0,
    val ut1: List<Ut1Point> = emptyList(),
    val events: List<Event>? = null,   // null: no calendar permission yet
)

object SnapshotStore {
    private const val FILE = "snapshot"
    private const val KEY = "json"

    fun load(context: Context): Snapshot {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return Snapshot()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(Snapshot())
    }

    fun save(context: Context, s: Snapshot) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, encode(s).toString()).apply()
    }

    private fun encode(s: Snapshot) = JSONObject().apply {
        put("at", s.at)
        put("weatherAt", s.weatherAt)
        s.weather?.let { w ->
            put("weather", JSONObject().apply {
                put("t", w.tempC); put("c", w.code); put("d", w.isDay)
                w.hiC?.let { put("hi", it) }; w.loC?.let { put("lo", it) }
            })
        }
        put("ut1", JSONArray().apply { s.ut1.forEach { put(JSONArray().put(it.mjd).put(it.value)) } })
        s.events?.let { list ->
            put("events", JSONArray().apply {
                list.forEach { e -> put(JSONObject().put("id", e.id).put("t", e.title).put("b", e.begin).put("e", e.end).put("a", e.allDay)) }
            })
        }
    }

    private fun decode(j: JSONObject): Snapshot {
        val w = j.optJSONObject("weather")?.let {
            Weather(it.getDouble("t"), it.getInt("c"), it.optBoolean("d", true),
                if (it.has("hi")) it.getDouble("hi") else null, if (it.has("lo")) it.getDouble("lo") else null)
        }
        val ut1 = j.optJSONArray("ut1")?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { Ut1Point(it.getInt(0), it.getDouble(1)) } } }.orEmpty()
        val events = j.optJSONArray("events")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Event(it.getLong("id"), it.getString("t"), it.getLong("b"), it.getLong("e"), it.getBoolean("a")) } }
        }
        return Snapshot(j.optLong("at"), w, j.optLong("weatherAt"), ut1, events)
    }
}
