package dev.daybrief.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.daybrief.data.CalendarSource
import dev.daybrief.data.SettingsStore
import dev.daybrief.data.Snapshot
import dev.daybrief.data.SnapshotStore
import dev.daybrief.data.Ut1Source
import dev.daybrief.data.WeatherSource
import dev.daybrief.widget.DayBriefWidget
import java.util.concurrent.TimeUnit

/** Fetches every source, keeps the last good value of each one that fails, and redraws the widget. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val st = SettingsStore.read(ctx)
        val now = System.currentTimeMillis()
        val old = SnapshotStore.load(ctx)

        val weather = if (st.showWeather) runCatching { WeatherSource.fetch(st.lat, st.lon) }.getOrNull() else null
        val ut1 = if (st.showUt1) runCatching { Ut1Source.fetch(now) }.getOrNull()?.takeIf { it.isNotEmpty() } else null
        val events = runCatching { CalendarSource.read(ctx, now) }.getOrNull()

        SnapshotStore.save(
            ctx,
            Snapshot(
                at = now,
                weather = weather ?: old.weather,
                weatherAt = if (weather != null) now else old.weatherAt,
                ut1 = ut1 ?: old.ut1,
                events = events ?: old.events.takeIf { CalendarSource.hasPermission(ctx) },
            ),
        )
        DayBriefWidget.refreshAll(ctx)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, hours: Int) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(hours.coerceAtLeast(1).toLong(), TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork("refresh-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().build())
        }
    }
}
