package com.claudereset.tracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.claudereset.tracker.data.TimerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ResetAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DISMISS_ALARM -> {
                context.stopService(AlarmRingtoneService.stopIntent(context))
            }

            ACTION_TIMER_EXPIRED -> {
                val timerType = intent.getStringExtra(EXTRA_TIMER_TYPE)
                    ?: AlarmScheduler.TIMER_TYPE_SESSION

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = TimerPreferences(context.applicationContext)
                        val snapshot = prefs.getSnapshot()

                        if (timerType == AlarmScheduler.TIMER_TYPE_WEEKLY) {
                            prefs.clearWeeklyTimer()
                        } else {
                            prefs.clearSessionTimer()
                        }

                        if (snapshot.alarmModeEnabled) {
                            ContextCompat.startForegroundService(
                                context.applicationContext,
                                AlarmRingtoneService.startIntent(context.applicationContext, timerType)
                            )
                        } else {
                            NotificationHelper.showStandardResetNotification(
                                context.applicationContext,
                                timerType
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TIMER_EXPIRED = "com.claudereset.tracker.ACTION_TIMER_EXPIRED"
        const val ACTION_DISMISS_ALARM = "com.claudereset.tracker.ACTION_DISMISS_ALARM"
        const val EXTRA_TIMER_TYPE = "extra_timer_type"
    }
}
