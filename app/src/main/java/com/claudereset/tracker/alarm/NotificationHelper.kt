package com.claudereset.tracker.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.claudereset.tracker.MainActivity
import com.claudereset.tracker.R

object NotificationHelper {

    const val CHANNEL_STANDARD_ID = "claude_reset_standard_channel"
    const val CHANNEL_ALARM_ID = "claude_reset_alarm_channel"

    const val NOTIF_ID_STANDARD_SESSION = 2001
    const val NOTIF_ID_STANDARD_WEEKLY = 2002
    const val NOTIF_ID_ALARM_FOREGROUND = 2003

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val standardAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val standardChannel = NotificationChannel(
            CHANNEL_STANDARD_ID,
            "Claude Reset Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts when your Claude usage limit resets"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 200, 350)
            setSound(defaultSound, standardAudio)
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM_ID,
            "Claude Reset Continuous Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Continuous alarm notification until dismissed"
            enableVibration(false)
            setSound(null, null)
        }

        manager.createNotificationChannel(standardChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    fun showStandardResetNotification(context: Context, timerType: String) {
        createNotificationChannels(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val isWeekly = timerType == AlarmScheduler.TIMER_TYPE_WEEKLY
        val title = if (isWeekly) "Claude Weekly Limit Reset" else "Claude 5-Hour Session Reset"
        val body = "Your Claude usage limit has reset!"
        val notifId = if (isWeekly) NOTIF_ID_STANDARD_WEEKLY else NOTIF_ID_STANDARD_SESSION

        val openAppIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_STANDARD_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .setVibrate(longArrayOf(0, 350, 200, 350))
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun buildAlarmForegroundNotification(context: Context, timerType: String): Notification {
        createNotificationChannels(context)

        val isWeekly = timerType == AlarmScheduler.TIMER_TYPE_WEEKLY
        val title = if (isWeekly) "Claude Weekly Limit Reset!" else "Claude Usage Limit Reset!"

        val openAppIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_ALARM_FOREGROUND,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            context,
            9001,
            Intent(context, ResetAlarmReceiver::class.java).apply {
                action = ResetAlarmReceiver.ACTION_DISMISS_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_ALARM_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Your Claude usage limit has reset! Tap Dismiss to stop alarm.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_notification,
                "Dismiss Alarm",
                dismissIntent
            )
            .build()
    }
}
