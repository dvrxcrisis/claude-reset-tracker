package com.claudereset.tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.claudereset.tracker.alarm.NotificationHelper
import com.claudereset.tracker.ui.MainScreen
import com.claudereset.tracker.ui.ThemeRevealContainer
import com.claudereset.tracker.ui.TimerViewModel
import com.claudereset.tracker.ui.theme.ClaudeResetTrackerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TimerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.createNotificationChannels(this)

        setContent {
            ThemeRevealContainer { isDarkTheme ->
                ClaudeResetTrackerTheme(darkTheme = isDarkTheme) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
    }
}
