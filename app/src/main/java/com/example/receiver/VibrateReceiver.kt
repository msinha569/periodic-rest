package com.example.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.db.AppDatabase
import com.example.db.VibrationLogEntity
import com.example.repository.VibrationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VibrateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d("VibrateReceiver", "Alarm received! Action: $action")

        if (action != ACTION_VIBRATE) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val repository = VibrationRepository(db)

                // Check active state
                val isActiveStr = repository.getSetting("is_active", "false")
                if (isActiveStr != "true") {
                    Log.d("VibrateReceiver", "Vibration schedule is inactive. Skipping.")
                    return@launch
                }

                val intervalMins = repository.getSetting("interval_minutes", "30").toIntOrNull() ?: 30
                val durationSecs = repository.getSetting("duration_seconds", "3").toIntOrNull() ?: 3
                val durationMs = durationSecs * 1000L

                // Trigger device physical vibration
                val vibrateSuccess = vibrateDevice(context, durationMs)

                // Log the event in database
                val statusMessage = if (vibrateSuccess) "SUCCESS" else "FAILED"
                repository.insertLog(
                    VibrationLogEntity(
                        durationMs = durationMs,
                        status = statusMessage,
                        triggerType = "AUTO_INTERVAL"
                    )
                )

                // Calculate next run time and schedule next alarm
                val nextTriggerTime = System.currentTimeMillis() + (intervalMins * 60 * 1000L)
                repository.saveSetting("next_trigger_time", nextTriggerTime.toString())

                scheduleAlarm(context, nextTriggerTime)
                Log.d("VibrateReceiver", "Next alarm scheduled at $nextTriggerTime ($intervalMins min interval)")

            } catch (e: Exception) {
                Log.e("VibrateReceiver", "Error on periodic vibration run", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun vibrateDevice(context: Context, durationMs: Long): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vibratorManager?.defaultVibrator
                if (vibrator != null && vibrator.hasVibrator()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                    true
                } else {
                    legacyVibrate(context, durationMs)
                }
            } else {
                legacyVibrate(context, durationMs)
            }
        } catch (e: Exception) {
            Log.e("VibrateReceiver", "Failed to vibrate device", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyVibrate(context: Context, durationMs: Long): Boolean {
        return try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(durationMs)
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("VibrateReceiver", "Legacy vibration failed", e)
            false
        }
    }

    companion object {
        const val ACTION_VIBRATE = "com.example.action.VIBRATE"
        const val REQUEST_CODE = 4455

        fun scheduleAlarm(context: Context, triggerAtMillis: Long) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, VibrateReceiver::class.java).apply {
                action = ACTION_VIBRATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // RTC_WAKEUP is critical to wake device and vibrate even if screen is off and device is in idle state
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }

        fun cancelAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, VibrateReceiver::class.java).apply {
                action = ACTION_VIBRATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
    }
}
