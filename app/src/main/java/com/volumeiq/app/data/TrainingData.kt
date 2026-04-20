package com.volumeiq.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ai_training_data")
data class TrainingData(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,
    val decibelValue: Float,
    val volumeLevel: Int, // 0-100
    val mode: String,
    val audioType: String,
    val deviceType: String,
    val isManualTrigger: Boolean,
    val triggerSource: String, // AI_AUTO, MANUAL_MODE, MANUAL_OVERRIDE
    val userRating: Int = 0, // 0 to 5 stars
    val userLabel: String = "Normal", // Perfect, Too Loud, Too Quiet, Wrong Mode
    val confidenceScore: Float = 1.0f,
    val isFavorite: Boolean = false
)
