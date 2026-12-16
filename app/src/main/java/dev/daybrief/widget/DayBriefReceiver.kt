package dev.daybrief.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import dev.daybrief.work.RefreshWorker

class DayBriefReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayBriefWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.runNow(context)   // the first widget placed: fill it at once
    }
}
