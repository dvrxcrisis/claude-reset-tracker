package com.claudereset.tracker.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AlarmRingtoneService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        val timerType = intent?.getStringExtra(ResetAlarmReceiver.EXTRA_TIMER_TYPE)
            ?: AlarmScheduler.TIMER_TYPE_SESSION

        val notification = NotificationHelper.buildAlarmForegroundNotification(this, timerType)
        startForeground(NotificationHelper.NOTIF_ID_ALARM_FOREGROUND, notification)

        startRingtoneAndVibration()
        _isRinging.value = true

        return START_STICKY
    }

    private fun startRingtoneAndVibration() {
        stopMediaAndVibration()

        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmRingtoneService, alarmUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
        }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 600, 400)
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun stopMediaAndVibration() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        } finally {
            vibrator = null
        }
    }

    private fun stopAlarmAndSelf() {
        stopMediaAndVibration()
        _isRinging.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopMediaAndVibration()
        _isRinging.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.claudereset.tracker.ACTION_START_ALARM"
        const val ACTION_STOP = "com.claudereset.tracker.ACTION_STOP_ALARM"

        private val _isRinging = MutableStateFlow(false)
        val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

        fun startIntent(context: Context, timerType: String): Intent =
            Intent(context, AlarmRingtoneService::class.java).apply {
                action = ACTION_START
                putExtra(ResetAlarmReceiver.EXTRA_TIMER_TYPE, timerType)
            }

        fun stopIntent(context: Context): Intent =
            Intent(context, AlarmRingtoneService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
