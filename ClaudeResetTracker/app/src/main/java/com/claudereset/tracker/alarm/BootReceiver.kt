package com.claudereset.tracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.claudereset.tracker.data.TimerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val prefs = TimerPreferences(appContext)
                val state = prefs.getSnapshot()
                val now = System.currentTimeMillis()

                if (state.sessionEndMillis > now) {
                    AlarmScheduler.scheduleSessionAlarm(appContext, state.sessionEndMillis)
                } else if (state.sessionEndMillis > 0L) {
                    prefs.clearSessionTimer()
                }

                if (state.weeklyEndMillis > now) {
                    AlarmScheduler.scheduleWeeklyAlarm(appContext, state.weeklyEndMillis)
                } else if (state.weeklyEndMillis > 0L) {
                    prefs.clearWeeklyTimer()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
