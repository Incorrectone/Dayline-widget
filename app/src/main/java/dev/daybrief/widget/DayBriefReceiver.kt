package dev.daybrief.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import dev.daybrief.work.RefreshWorker

/** Picker entry "Wide" (4x1). Also the base of the Medium and Large entries: same widget, other starting size. */
open class DayBriefReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayBriefWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.runNow(context)   // the first widget placed: fill it at once
    }
}

/** Picker entry "Medium" (4x2). */
class DayBriefMediumReceiver : DayBriefReceiver()

/** Picker entry "Large" (4x3). */
class DayBriefLargeReceiver : DayBriefReceiver()
