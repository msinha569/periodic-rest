package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.db.AppDatabase
import com.example.db.VibrationLogEntity
import com.example.receiver.VibrateReceiver
import com.example.repository.VibrationRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VibrationViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val repository: VibrationRepository

    init {
        val db = AppDatabase.getDatabase(context)
        repository = VibrationRepository(db)
    }

    val logsState: StateFlow<List<VibrationLogEntity>> = repository.allLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val settingsState: StateFlow<VibrationSettingsState> = repository.settingsMap
        .map { map ->
            VibrationSettingsState(
                isActive = map["is_active"] == "true",
                intervalMinutes = map["interval_minutes"]?.toIntOrNull() ?: 30,
                durationSeconds = map["duration_seconds"]?.toIntOrNull() ?: 3,
                nextTriggerTime = map["next_trigger_time"]?.toLongOrNull() ?: 0L
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = VibrationSettingsState()
        )

    fun toggleScheduler(active: Boolean) {
        viewModelScope.launch {
            val currentState = settingsState.value
            repository.saveSetting("is_active", active.toString())

            if (active) {
                // Schedule the next alarm from now
                val nextTrigger = System.currentTimeMillis() + (currentState.intervalMinutes * 60 * 1000L)
                repository.saveSetting("next_trigger_time", nextTrigger.toString())
                VibrateReceiver.scheduleAlarm(context, nextTrigger)
            } else {
                // Cancel existing alarm
                repository.saveSetting("next_trigger_time", "0")
                VibrateReceiver.cancelAlarm(context)
            }
        }
    }

    fun updateInterval(minutes: Int) {
        viewModelScope.launch {
            repository.saveSetting("interval_minutes", minutes.toString())
            // If active, reschedule with new interval duration
            val currentState = settingsState.value
            if (currentState.isActive) {
                val nextTrigger = System.currentTimeMillis() + (minutes * 60 * 1000L)
                repository.saveSetting("next_trigger_time", nextTrigger.toString())
                VibrateReceiver.scheduleAlarm(context, nextTrigger)
            }
        }
    }

    fun updateDuration(seconds: Int) {
        viewModelScope.launch {
            repository.saveSetting("duration_seconds", seconds.toString())
        }
    }

    fun testVibrateNow() {
        val durationSecs = settingsState.value.durationSeconds
        val durationMs = durationSecs * 1000L
        viewModelScope.launch {
            repository.insertLog(
                VibrationLogEntity(
                    durationMs = durationMs,
                    status = "SUCCESS",
                    triggerType = "MANUAL_TEST"
                )
            )
            vibrateLocal(durationMs)
        }
    }

    fun clearLogHistory() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    private fun vibrateLocal(durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vibratorManager?.defaultVibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {}
    }
}

data class VibrationSettingsState(
    val isActive: Boolean = false,
    val intervalMinutes: Int = 30,
    val durationSeconds: Int = 3,
    val nextTriggerTime: Long = 0L
)
