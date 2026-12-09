package com.claudereset.tracker.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.claudereset.tracker.MainActivity
import com.claudereset.tracker.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.reminderDataStore by preferencesDataStore(name = "pre_reset_reminders")

enum class ReminderOffset(
    val minutesBefore: Int,
    val requestCode: Int,
    val chipLabel: String,
    val messageText: String
) {
    ONE_HOUR(
        minutesBefore = 60,
        requestCode = 2001,
        chipLabel = "1h before",
        messageText = "Your Claude limit resets in 1 hour"
    ),
    THIRTY_MINUTES(
        minutesBefore = 30,
        requestCode = 2002,
        chipLabel = "30m before",
        messageText = "Your Claude limit resets in 30 minutes"
    ),
    TEN_MINUTES(
        minutesBefore = 10,
        requestCode = 2003,
        chipLabel = "10m before",
        messageText = "Your Claude limit resets in 10 minutes"
    )
}

data class ReminderSettings(
    val oneHour: Boolean = false,
    val thirtyMinutes: Boolean = true,
    val tenMinutes: Boolean = true
) {
    fun isEnabled(offset: ReminderOffset): Boolean = when (offset) {
        ReminderOffset.ONE_HOUR -> oneHour
        ReminderOffset.THIRTY_MINUTES -> thirtyMinutes
        ReminderOffset.TEN_MINUTES -> tenMinutes
    }
}

object PreResetReminderManager {
    private const val CHANNEL_ID = "claude_pre_reset_reminders"
    private const val EXTRA_OFFSET_NAME = "extra_offset_name"
    private const val EXTRA_RESET_AT_MILLIS = "extra_reset_at_millis"

    private val KEY_1H = booleanPreferencesKey("remind_1h")
    private val KEY_30M = booleanPreferencesKey("remind_30m")
    private val KEY_10M = booleanPreferencesKey("remind_10m")
    private val KEY_RESET_AT = longPreferencesKey("active_session_reset_at")

    fun settingsFlow(context: Context) = context.reminderDataStore.data.map { prefs ->
        ReminderSettings(
            oneHour = prefs[KEY_1H] ?: false,
            thirtyMinutes = prefs[KEY_30M] ?: true,
            tenMinutes = prefs[KEY_10M] ?: true
        )
    }

    suspend fun toggleOffset(context: Context, offset: ReminderOffset) {
        var savedResetAt = 0L
        context.reminderDataStore.edit { prefs ->
            val key = when (offset) {
                ReminderOffset.ONE_HOUR -> KEY_1H
                ReminderOffset.THIRTY_MINUTES -> KEY_30M
                ReminderOffset.TEN_MINUTES -> KEY_10M
            }
            val current = prefs[key] ?: when (offset) {
                ReminderOffset.ONE_HOUR -> false
                ReminderOffset.THIRTY_MINUTES -> true
                ReminderOffset.TEN_MINUTES -> true
            }
            prefs[key] = !current
            savedResetAt = prefs[KEY_RESET_AT] ?: 0L
        }
        syncReminders(context, savedResetAt)
    }

    /**
     * Call whenever the 5-hour session timer starts, restarts, adds +5 mins,
     * sets a custom time, or resets (pass 0L when stopped/reset).
     */
    suspend fun syncReminders(context: Context, resetAtMillis: Long) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_RESET_AT] = resetAtMillis
        }

        val settings = settingsFlow(context).first()
        val now = System.currentTimeMillis()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        ReminderOffset.entries.forEach { offset ->
            cancelSingleAlarm(context, alarmManager, offset)

            if (resetAtMillis > now && settings.isEnabled(offset)) {
                val triggerAt = resetAtMillis - (offset.minutesBefore * 60_000L)
                // Only schedule if this milestone hasn't already passed
                if (triggerAt > now + 5_000L) {
                    scheduleSingleAlarm(context, alarmManager, offset, triggerAt, resetAtMillis)
                }
            }
        }
    }

    suspend fun restoreAfterReboot(context: Context) {
        val resetAtMillis = context.reminderDataStore.data.map { it[KEY_RESET_AT] ?: 0L }.first()
        syncReminders(context, resetAtMillis)
    }

    private fun scheduleSingleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        offset: ReminderOffset,
        triggerAtMillis: Long,
        resetAtMillis: Long
    ) {
        val intent = Intent(context, PreResetReminderReceiver::class.java).apply {
            putExtra(EXTRA_OFFSET_NAME, offset.name)
            putExtra(EXTRA_RESET_AT_MILLIS, resetAtMillis)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            offset.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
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

    private fun cancelSingleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        offset: ReminderOffset
    ) {
        val intent = Intent(context, PreResetReminderReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context,
            offset.requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    internal fun showReminderNotification(
        context: Context,
        offset: ReminderOffset,
        resetAtMillis: Long
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pre-Reset Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts 1 hour, 30 minutes, or 10 minutes before your Claude limit resets"
            }
            manager.createNotificationChannel(channel)
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            offset.requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeSuffix = if (resetAtMillis > 0L) {
            val formattedTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(resetAtMillis))
            " (at $formattedTime)"
        } else {
            ""
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Claude Reset Reminder")
            .setContentText("${offset.messageText}$timeSuffix")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        manager.notify(offset.requestCode, notification)
    }
}

class PreResetReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    PreResetReminderManager.restoreAfterReboot(context.applicationContext)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val offsetName = intent.getStringExtra("extra_offset_name") ?: return
        val offset = runCatching { ReminderOffset.valueOf(offsetName) }.getOrNull() ?: return
        val resetAtMillis = intent.getLongExtra("extra_reset_at_millis", 0L)

        PreResetReminderManager.showReminderNotification(
            context = context.applicationContext,
            offset = offset,
            resetAtMillis = resetAtMillis
        )
    }
}

/**
 * Drop-in card matching the Alarm Mode card styling with 1h / 30m / 10m filter chips.
 */
@Composable
fun PreResetReminderCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by remember {
        PreResetReminderManager.settingsFlow(context)
    }.collectAsState(initial = ReminderSettings())

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(
                text = "Early Reset Reminders",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Notify before your 5-hour session limit resets",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReminderOffset.entries.forEach { offset ->
                    val selected = settings.isEnabled(offset)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                PreResetReminderManager.toggleOffset(context, offset)
                            }
                        },
                        label = {
                            Text(
                                text = offset.chipLabel,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
