package com.volumeiq.app.data

import android.content.Context
import com.volumeiq.app.service.HeadphoneReceiver
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

class AIRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val dao = db.trainingDao()
    private val settings = SettingsRepository(context)

    fun getAllTrainingData(): Flow<List<TrainingData>> = dao.getAll()

    suspend fun insertTrainingData(data: TrainingData) {
        dao.insert(data)
    }

    suspend fun deleteTrainingData(data: TrainingData) {
        dao.delete(data)
    }

    suspend fun clearAll() {
        dao.deleteAll()
    }

    suspend fun updateTrainingData(data: TrainingData) {
        dao.update(data)
    }

    suspend fun getPredictiveVolume(dbValue: Float): Float? {
        val range = dao.getInRange(dbValue - 5f, dbValue + 5f)
        if (range.isEmpty()) return null

        val deviceType = if (HeadphoneReceiver.isHeadsetConnected.value) "HEADPHONES" else "SPEAKER"
        val mode = settings.activeMode
        
        // Filter by device type first as it's a hardware constraint
        val deviceMatches = range.filter { it.deviceType == deviceType }
        if (deviceMatches.isEmpty()) return null

        var totalWeight = 0f
        var weightedSum = 0f
        
        deviceMatches.forEach { entry ->
            // Base weight from manual vs auto
            var weight = if (entry.isManualTrigger) 5.0f else 1.0f
            
            // Adjust weight by user rating (1-5 stars)
            weight *= when (entry.userRating) {
                5 -> 2.0f
                4 -> 1.5f
                3 -> 1.0f
                2 -> 0.5f
                1 -> 0.1f
                else -> 1.0f
            }

            // Adjust weight by recency (newer is better)
            val ageHours = (System.currentTimeMillis() - entry.timestamp) / (1000 * 60 * 60)
            val recencyWeight = if (ageHours < 24) 1.5f else 1.0f
            weight *= recencyWeight

            // Adjust by label
            if (entry.userLabel == "Perfect") weight *= 2.0f
            if (entry.userLabel == "Wrong Mode") weight *= 0.1f

            weightedSum += (entry.volumeLevel / 100f) * weight
            totalWeight += weight
        }
        
        return if (totalWeight > 0) weightedSum / totalWeight else null
    }

    suspend fun calculateConfidence(dbValue: Float, targetMode: String): Float {
        val range = dao.getInRange(dbValue - 10f, dbValue + 10f)
        if (range.size < 10) return (range.size * 5f) / 100f // Low data confidence

        val sameModeMatches = range.filter { it.mode == targetMode }
        val highRatedMatches = sameModeMatches.filter { it.userRating >= 4 || it.userLabel == "Perfect" }
        
        val consistencyRatio = sameModeMatches.size.toFloat() / range.size.toFloat()
        val qualityRatio = highRatedMatches.size.toFloat() / sameModeMatches.size.coerceAtLeast(1).toFloat()
        
        return (consistencyRatio * 0.6f + qualityRatio * 0.4f).coerceIn(0f, 1f)
    }

    suspend fun getBestModeForEnvironment(dbValue: Float): String? {
        val range = dao.getInRange(dbValue - 10f, dbValue + 10f)
        if (range.isEmpty()) return null

        val modeCounts = range.groupingBy { it.mode }.eachCount()
        val mostFrequentMode = modeCounts.maxByOrNull { it.value }?.key ?: return null
        
        val confidence = calculateConfidence(dbValue, mostFrequentMode)
        
        // ONLY return mode if confidence is 100% (or very close)
        return if (confidence >= 0.95f) mostFrequentMode else null
    }
}
