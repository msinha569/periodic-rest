package com.example.repository

import com.example.db.AppDatabase
import com.example.db.SettingEntity
import com.example.db.VibrationLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class VibrationRepository(private val db: AppDatabase) {
    private val settingsDao = db.settingsDao()
    private val vibrationLogDao = db.vibrationLogDao()

    val allLogs: Flow<List<VibrationLogEntity>> = vibrationLogDao.getAllLogsFlow()

    val settingsMap: Flow<Map<String, String>> = settingsDao.getAllSettingsFlow()
        .map { list -> list.associate { it.key to it.value } }

    suspend fun insertLog(log: VibrationLogEntity) = withContext(Dispatchers.IO) {
        vibrationLogDao.insertLog(log)
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        vibrationLogDao.clearAllLogs()
    }

    suspend fun saveSetting(key: String, value: String) = withContext(Dispatchers.IO) {
        settingsDao.saveSetting(SettingEntity(key, value))
    }

    suspend fun getSetting(key: String, default: String): String = withContext(Dispatchers.IO) {
        settingsDao.getSettingByKey(key)?.value ?: default
    }
}
