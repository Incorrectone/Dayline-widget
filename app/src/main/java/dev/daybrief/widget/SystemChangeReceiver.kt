package dev.daybrief.widget

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import dev.daybrief.work.RefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Redraws on system changes the periodic refresh would show late: the next alarm (set, changed, or just rang)
 * and the clock or time zone (travel). All three are exempt from implicit-broadcast limits.
 */
class SystemChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        DayBriefWidget.refreshAll(context.applicationContext)
                    } finally {
                        pending.finish()
                    }
                }
            }
            // A new zone moves "today", the boundary wakeup and event times: restart any refresh with the new zone.
            Intent.ACTION_TIMEZONE_CHANGED -> RefreshWorker.runNow(context.applicationContext)
            // Some networks send TIME_SET on every time sync: KEEP a refresh already queued or running.
            Intent.ACTION_TIME_CHANGED -> RefreshWorker.runNow(context.applicationContext, policy = ExistingWorkPolicy.KEEP)
        }
    }
}
