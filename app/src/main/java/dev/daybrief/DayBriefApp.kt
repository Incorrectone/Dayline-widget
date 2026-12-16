package dev.daybrief

import android.app.Application
import dev.daybrief.data.SettingsStore
import dev.daybrief.work.RefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DayBriefApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Keep the periodic refresh scheduled at the interval chosen in settings.
        scope.launch { RefreshWorker.schedule(this@DayBriefApp, SettingsStore.read(this@DayBriefApp).refreshHours) }
    }
}
