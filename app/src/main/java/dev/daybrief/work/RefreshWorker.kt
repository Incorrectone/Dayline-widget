package dev.daybrief.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.daybrief.data.AiBrief
import dev.daybrief.data.AiEngine
import dev.daybrief.data.CloudBrief
import dev.daybrief.data.CloudStatus
import dev.daybrief.data.CalendarSource
import dev.daybrief.data.Event
import dev.daybrief.data.FlightDetector
import dev.daybrief.data.FlightStatusSource
import dev.daybrief.data.SecretStore
import dev.daybrief.data.Settings
import dev.daybrief.data.SettingsStore
import dev.daybrief.data.Snapshot
import dev.daybrief.data.SnapshotStore
import dev.daybrief.data.SummaryLength
import dev.daybrief.data.Ut1Source
import dev.daybrief.data.DeviceLocation
import dev.daybrief.data.Lang
import dev.daybrief.data.WeatherSource
import dev.daybrief.widget.DayBriefWidget
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import dev.daybrief.data.BriefMode
import dev.daybrief.data.NowPlayingListener
import java.util.concurrent.TimeUnit

/** Fetches every source, keeps the last good value of each one that fails, and redraws the widget. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        // Live location: move the weather location to the phone's approximate position first.
        val st = runCatching { DeviceLocation.refresh(ctx, SettingsStore.read(ctx)) }.getOrElse { SettingsStore.read(ctx) }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val old = SnapshotStore.load(ctx)
        val forceAi = inputData.getBoolean(KEY_FORCE_AI, false)
        // Refresh the Now Playing timestamp of a track that is still playing (apps don't always report it).
        if (st.showNowPlaying) NowPlayingListener.requestSync()

        // Weather and AQI belong to one place: never carry them over to a different location.
        val weatherLoc = String.format(Locale.US, "%.2f,%.2f", st.weatherLat, st.weatherLon)
        val oldWeather = old.weather?.takeIf { old.weatherLoc == null || old.weatherLoc == weatherLoc }
        val fetchedWeather = if (st.showWeather || st.showAqi || st.showWind) {
            runCatching { WeatherSource.fetch(st.weatherLat, st.weatherLon, fetchAqi = st.showAqi) }.getOrNull()
        } else {
            null
        }
        val weather = fetchedWeather?.let { w ->
            // A failed AQI lookup keeps the last value for a while, not forever.
            val recentAqi = oldWeather?.aqi?.takeIf { now - old.weatherAt < AQI_CARRY_MS }
            if (st.showAqi && w.aqi == null && recentAqi != null) w.copy(aqi = recentAqi) else w
        }
        val ut1 = if (st.showUt1) runCatching { Ut1Source.fetch(now) }.getOrNull()?.takeIf { it.isNotEmpty() } else null
        val events = runCatching { CalendarSource.read(ctx, now) }.getOrNull()
        val finalEvents = events ?: old.events.takeIf { CalendarSource.hasPermission(ctx) }

        var aiOutlook = old.aiOutlook
        var aiKey = old.aiKey
        // Brief Off shows no outlook anywhere: don't spend on-device time or cloud quota (or send events) for it.
        if (st.aiSummary && st.summary != SummaryLength.OFF && st.briefMode != BriefMode.OFF && finalEvents != null) {
            val nextKey = AiBrief.inputKey(finalEvents, st.summary, st.showHolidays, now, zone, AiBrief.engineTag(st))
            if (forceAi || old.aiKey != nextKey || old.aiOutlook.isNullOrBlank()) {
                val aiLocale = Lang.aiLocale(st)
                val nano = suspend { AiBrief.summarize(finalEvents, st.summary, st.showHolidays, now, zone, aiLocale) }
                val generated = when (st.aiEngine) {
                    AiEngine.ON_DEVICE -> nano()
                    AiEngine.AUTO -> nano() ?: cloudSummary(st, finalEvents, now, zone)
                    AiEngine.CLOUD -> cloudSummary(st, finalEvents, now, zone) ?: nano()
                }
                if (generated != null) {
                    aiOutlook = generated
                    aiKey = nextKey
                } else if (old.aiKey != nextKey) {
                    aiOutlook = null
                    aiKey = null
                }
            }
        }

        // Optional BYOK live flight status: only polls during the active T-3h..landing window.
        var flightStatus = old.flightStatus
        val activeFlight = if (st.contextCards) {
            finalEvents?.firstOrNull {
                FlightDetector.isDetected(it) &&
                    it.flightNumber != null &&
                    (it.begin - now in 0L..THREE_HOURS_MS || now in it.begin..it.end)
            }
        } else {
            null
        }
        val flightApiKey = if (activeFlight != null) SecretStore.getFlightKey(ctx) else null
        if (activeFlight?.flightNumber != null && !flightApiKey.isNullOrBlank()) {
            val iata = FlightStatusSource.normalizeIata(activeFlight.flightNumber)
            val stale = old.flightStatus == null ||
                old.flightStatus.flightIata != iata ||
                (now - old.flightStatus.fetchedAt) >= FLIGHT_STATUS_TTL_MS
            if (forceAi || stale) {
                val fresh = runCatching {
                    FlightStatusSource.fetch(st.flightProvider, activeFlight.flightNumber, flightApiKey, activeFlight.begin, zone, now)
                }.getOrNull()
                flightStatus = fresh
            }
        } else if (activeFlight == null) {
            flightStatus = null
        }

        // A refresh replaced by a newer one must not save its older results over the newer ones.
        currentCoroutineContext().ensureActive()
        SnapshotStore.saveRefresh(
            ctx,
            Snapshot(
                at = now,
                weather = weather ?: oldWeather,
                weatherAt = if (weather != null) now else old.weatherAt,
                ut1 = ut1 ?: old.ut1,
                events = finalEvents,
                aiOutlook = aiOutlook,
                aiKey = aiKey,
                flightStatus = flightStatus,
                weatherLoc = if (weather != null || oldWeather != null) weatherLoc else null,
            ),
        ) { latest ->
            // The newest track the listener stored (it may have changed during this refresh), if still fresh.
            latest?.takeIf { st.showNowPlaying && (System.currentTimeMillis() - it.detectedAt) in 0L..SnapshotStore.NOW_PLAYING_MAX_AGE_MS }
        }
        DayBriefWidget.refreshAll(ctx)
        // Last: re-enqueueing unique work with REPLACE cancels this run if it is that work itself.
        scheduleBoundaryWakeup(ctx, finalEvents, now, zone)
        scheduleFlightWakeup(ctx, if (st.contextCards) finalEvents else null, now)
        return Result.success()
    }

    /** AI Studio summary with the stored key + chosen model; records the outcome for settings. Null on any failure. */
    private suspend fun cloudSummary(st: Settings, events: List<Event>, now: Long, zone: ZoneId): String? {
        val ctx = applicationContext
        val key = SecretStore.get(ctx, SecretStore.KEY_GEMINI_API)
        if (key.isNullOrBlank() || st.cloudModel.isBlank()) return null
        return try {
            CloudBrief.summarize(key, st.cloudModel, events, st.summary, st.showHolidays, now, zone, Lang.aiLocale(st)).also {
                if (it != null) CloudBrief.saveStatus(ctx, CloudStatus(ok = true, message = "", at = now))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t   // replaced by a newer refresh: not a model failure
            val (message, gone) = CloudBrief.describe(Lang.context(ctx, st).resources, t)
            android.util.Log.w("DayBriefCloud", "Cloud summary failed (${st.cloudModel}): ${t.javaClass.simpleName}: ${t.message}")
            CloudBrief.saveStatus(ctx, CloudStatus(ok = false, message = message, at = now, modelGone = gone))
            null
        }
    }

    companion object {
        private const val KEY_FORCE_AI = "force_ai"
        private const val FLIGHT_WORK = "flight-wakeup"
        private const val THREE_HOURS_MS = 3 * 3_600_000L
        private const val ONE_DAY_MS = 24 * 3_600_000L
        private const val ACTIVE_TICK_MS = 15 * 60_000L
        private const val FLIGHT_STATUS_TTL_MS = 12 * 60_000L
        private const val AQI_CARRY_MS = 6 * 3_600_000L
        private const val BOUNDARY_WORK = "day-boundary"

        /**
         * Redraws at the next change the periodic refresh (1-24 h) would show late: local midnight (date, weekday,
         * today's dot) or the end of an event later today (headline, busy line).
         */
        private fun scheduleBoundaryWakeup(context: Context, events: List<Event>?, now: Long, zone: ZoneId) {
            val midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
                .atStartOfDay(zone).toInstant().toEpochMilli()
            val nextEnd = events.orEmpty().asSequence()
                .filter { !it.allDay && it.end > now && it.end < midnight }
                .minOfOrNull { it.end }
            // The widget shows the next alarm once it's within 24 h: wake up as it crosses that line.
            val alarmEdge = context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
                ?.minus(24 * 3_600_000L)?.takeIf { it > now && it < midnight }
            val at = minOf(midnight, nextEnd ?: midnight, alarmEdge ?: midnight) + 60_000L
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInitialDelay((at - now).coerceAtLeast(60_000L), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(BOUNDARY_WORK, ExistingWorkPolicy.REPLACE, request)
        }

        fun schedule(context: Context, hours: Int) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(hours.coerceAtLeast(1).toLong(), TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** [policy] KEEP lets a refresh already queued or running finish (for repeated system broadcasts). */
        fun runNow(context: Context, forceAi: Boolean = false, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInputData(workDataOf(KEY_FORCE_AI to forceAi))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("refresh-now", policy, request)
        }

        /**
         * Schedules a targeted one-off refresh right at T-3h before an upcoming flight,
         * every 15 min while the flight card is active, and right after landing—cancelling when idle.
         */
        private fun scheduleFlightWakeup(context: Context, events: List<Event>?, now: Long) {
            val wm = WorkManager.getInstance(context)
            val nextFlight = events
                ?.filter { FlightDetector.isDetected(it) && it.end > now && it.begin - now <= ONE_DAY_MS }
                ?.minByOrNull { it.begin }

            if (nextFlight == null) {
                wm.cancelUniqueWork(FLIGHT_WORK)
                return
            }

            val windowStart = nextFlight.begin - THREE_HOURS_MS
            val delayMs = when {
                now < windowStart -> windowStart - now
                now < nextFlight.end -> minOf(ACTIVE_TICK_MS, (nextFlight.end - now) + 60_000L)
                else -> 60_000L
            }.coerceAtLeast(60_000L)

            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniqueWork(FLIGHT_WORK, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
