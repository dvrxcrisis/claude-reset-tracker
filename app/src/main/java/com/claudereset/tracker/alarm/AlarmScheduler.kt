package com.claudereset.tracker.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {

    private const val REQ_CODE_SESSION = 1001
    private const val REQ_CODE_WEEKLY = 1002

    const val TIMER_TYPE_SESSION = "SESSION"
    const val TIMER_TYPE_WEEKLY = "WEEKLY"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun scheduleSessionAlarm(context: Context, triggerAtMillis: Long) {
        scheduleExact(context, triggerAtMillis, TIMER_TYPE_SESSION, REQ_CODE_SESSION)
    }

    fun cancelSessionAlarm(context: Context) {
        cancel(context, TIMER_TYPE_SESSION, REQ_CODE_SESSION)
    }

    fun scheduleWeeklyAlarm(context: Context, triggerAtMillis: Long) {
        scheduleExact(context, triggerAtMillis, TIMER_TYPE_WEEKLY, REQ_CODE_WEEKLY)
    }

    fun cancelWeeklyAlarm(context: Context) {
        cancel(context, TIMER_TYPE_WEEKLY, REQ_CODE_WEEKLY)
    }

    private fun scheduleExact(
        context: Context,
        triggerAtMillis: Long,
        timerType: String,
        requestCode: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context, timerType, requestCode)

        if (canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancel(context: Context, timerType: String, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context, timerType, requestCode)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(
        context: Context,
        timerType: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, ResetAlarmReceiver::class.java).apply {
            action = ResetAlarmReceiver.ACTION_TIMER_EXPIRED
            putExtra(ResetAlarmReceiver.EXTRA_TIMER_TYPE, timerType)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
