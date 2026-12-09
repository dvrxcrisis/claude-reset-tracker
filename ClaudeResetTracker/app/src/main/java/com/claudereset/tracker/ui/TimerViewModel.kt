package com.claudereset.tracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.claudereset.tracker.alarm.AlarmRingtoneService
import com.claudereset.tracker.alarm.AlarmScheduler
import com.claudereset.tracker.data.PersistedTimerState
import com.claudereset.tracker.data.TimerPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TimerUiState(
    val isSessionActive: Boolean = false,
    val sessionRemainingMillis: Long = 0L,
    val sessionProgress: Float = 0f,
    val sessionResetLabel: String = "Not started",
    val isWeeklyActive: Boolean = false,
    val weeklyRemainingMillis: Long = 0L,
    val weeklyResetLabel: String = "Not scheduled",
    val alarmModeEnabled: Boolean = false,
    val isAlarmRinging: Boolean = false
)

class TimerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = TimerPreferences(appContext)
    private val nowFlow = MutableStateFlow(System.currentTimeMillis())

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val weeklyFormatter = DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())

    val uiState: StateFlow<TimerUiState> = combine(
        prefs.stateFlow,
        nowFlow,
        AlarmRingtoneService.isRinging
    ) { persisted, now, ringing ->
        val sessionRemaining = (persisted.sessionEndMillis - now).coerceAtLeast(0L)
        val sessionActive = persisted.sessionEndMillis > now && sessionRemaining > 0L
        val sessionProgress = if (sessionActive && persisted.sessionDurationMillis > 0L) {
            (sessionRemaining.toFloat() / persisted.sessionDurationMillis.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val sessionResetLabel = if (sessionActive) {
            val zdt = Instant.ofEpochMilli(persisted.sessionEndMillis).atZone(ZoneId.systemDefault())
            val isTomorrow = zdt.toLocalDate().isAfter(LocalDate.now())
            val timeText = zdt.format(timeFormatter)
            if (isTomorrow) "Resets tomorrow at $timeText" else "Resets at $timeText"
        } else {
            "Ready to track"
        }

        val weeklyRemaining = (persisted.weeklyEndMillis - now).coerceAtLeast(0L)
        val weeklyActive = persisted.weeklyEndMillis > now && weeklyRemaining > 0L
        val weeklyResetLabel = if (weeklyActive) {
            val zdt = Instant.ofEpochMilli(persisted.weeklyEndMillis).atZone(ZoneId.systemDefault())
            "Resets ${zdt.format(weeklyFormatter)}"
        } else {
            "No weekly limit set"
        }

        TimerUiState(
            isSessionActive = sessionActive,
            sessionRemainingMillis = sessionRemaining,
            sessionProgress = sessionProgress,
            sessionResetLabel = sessionResetLabel,
            isWeeklyActive = weeklyActive,
            weeklyRemainingMillis = weeklyRemaining,
            weeklyResetLabel = weeklyResetLabel,
            alarmModeEnabled = persisted.alarmModeEnabled,
            isAlarmRinging = ringing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TimerUiState()
    )

    init {
        viewModelScope.launch {
            while (true) {
                nowFlow.value = System.currentTimeMillis()
                delay(250L)
            }
        }
    }

    fun startFiveHourSession() {
        val now = System.currentTimeMillis()
        val duration = PersistedTimerState.FIVE_HOURS_MILLIS
        val endMillis = now + duration
        nowFlow.value = now

        viewModelScope.launch {
            prefs.saveSessionTimer(endMillis, duration)
            AlarmScheduler.scheduleSessionAlarm(appContext, endMillis)
        }
    }

    fun startCustomDurationSession(hours: Int, minutes: Int) {
        val durationMillis = ((hours.coerceAtLeast(0) * 60L) + minutes.coerceAtLeast(0)) * 60L * 1000L
        if (durationMillis <= 0L) return

        val now = System.currentTimeMillis()
        val endMillis = now + durationMillis
        nowFlow.value = now

        viewModelScope.launch {
            prefs.saveSessionTimer(endMillis, durationMillis)
            AlarmScheduler.scheduleSessionAlarm(appContext, endMillis)
        }
    }

    fun startCustomClockTimeSession(hourOfDay: Int, minute: Int) {
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone)
        var targetZdt = LocalDateTime.of(nowZdt.toLocalDate(), LocalTime.of(hourOfDay, minute))
            .atZone(zone)

        if (!targetZdt.isAfter(nowZdt)) {
            targetZdt = targetZdt.plusDays(1)
        }

        val now = System.currentTimeMillis()
        val endMillis = targetZdt.toInstant().toEpochMilli()
        val durationMillis = (endMillis - now).coerceAtLeast(1000L)
        nowFlow.value = now

        viewModelScope.launch {
            prefs.saveSessionTimer(endMillis, durationMillis)
            AlarmScheduler.scheduleSessionAlarm(appContext, endMillis)
        }
    }

    fun addFiveMinutesToSession() {
        viewModelScope.launch {
            val current = prefs.getSnapshot()
            val now = System.currentTimeMillis()
            val fiveMin = 5L * 60L * 1000L

            if (current.sessionEndMillis > now) {
                val newEnd = current.sessionEndMillis + fiveMin
                val newDuration = current.sessionDurationMillis + fiveMin
                nowFlow.value = now
                prefs.saveSessionTimer(newEnd, newDuration)
                AlarmScheduler.scheduleSessionAlarm(appContext, newEnd)
            } else {
                val newEnd = now + fiveMin
                nowFlow.value = now
                prefs.saveSessionTimer(newEnd, fiveMin)
                AlarmScheduler.scheduleSessionAlarm(appContext, newEnd)
            }
        }
    }

    fun resetSessionTimer() {
        viewModelScope.launch {
            AlarmScheduler.cancelSessionAlarm(appContext)
            prefs.clearSessionTimer()
            nowFlow.value = System.currentTimeMillis()
        }
    }

    fun setWeeklyResetDateTime(date: LocalDate, hourOfDay: Int, minute: Int) {
        val zone = ZoneId.systemDefault()
        val targetZdt = LocalDateTime.of(date, LocalTime.of(hourOfDay, minute)).atZone(zone)
        val endMillis = targetZdt.toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        if (endMillis <= now) return

        nowFlow.value = now
        viewModelScope.launch {
            prefs.saveWeeklyTimer(endMillis)
            AlarmScheduler.scheduleWeeklyAlarm(appContext, endMillis)
        }
    }

    fun clearWeeklyTimer() {
        viewModelScope.launch {
            AlarmScheduler.cancelWeeklyAlarm(appContext)
            prefs.clearWeeklyTimer()
            nowFlow.value = System.currentTimeMillis()
        }
    }

    fun setAlarmMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAlarmMode(enabled)
        }
    }

    fun dismissRingingAlarm() {
        appContext.stopService(AlarmRingtoneService.stopIntent(appContext))
    }
}
