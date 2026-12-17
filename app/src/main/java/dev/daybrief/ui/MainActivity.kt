package dev.daybrief.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.daybrief.work.RefreshWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE) {
            // Opened from the launcher's widget-settings entry: confirm so the widget is kept as is.
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }
        enableEdgeToEdge()
        setContent {
            DayBriefTheme {
                SettingsScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RefreshWorker.runNow(this)   // opening the app refreshes the widget
    }
}
