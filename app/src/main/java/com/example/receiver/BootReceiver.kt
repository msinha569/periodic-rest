package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.db.AppDatabase
import com.example.repository.VibrationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d("BootReceiver", "Boot completed! Checking active settings.")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AppDatabase.getDatabase(context)
                    val repository = VibrationRepository(db)
                    val isActive = repository.getSetting("is_active", "false") == "true"
                    if (isActive) {
                        val intervalMins = repository.getSetting("interval_minutes", "30").toIntOrNull() ?: 30
                        val nextTrigger = System.currentTimeMillis() + (intervalMins * 60 * 1000L)
                        repository.saveSetting("next_trigger_time", nextTrigger.toString())
                        
                        VibrateReceiver.scheduleAlarm(context, nextTrigger)
                        Log.d("BootReceiver", "Rescheduled next vibration for interval: $intervalMins min")
                    }
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Failed to reschedule on boot", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
