package dev.daybrief.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.daybrief.work.RefreshWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
