package com.example.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vibration_logs")
data class VibrationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long,
    val status: String, // "SUCCESS", "DELAYED", "MANUAL_TEST" etc.
    val triggerType: String // "AUTO_INTERVAL" or "MANUAL"
)
