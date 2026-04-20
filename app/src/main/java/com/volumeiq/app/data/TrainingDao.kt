package com.volumeiq.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TrainingDao {
    @Query("SELECT * FROM ai_training_data ORDER BY timestamp DESC")
    fun getAll(): Flow<List<TrainingData>>

    @Insert
    suspend fun insert(data: TrainingData)

    @Update
    suspend fun update(data: TrainingData)

    @Delete
    suspend fun delete(data: TrainingData)

    @Query("DELETE FROM ai_training_data")
    suspend fun deleteAll()
    
    @Query("SELECT * FROM ai_training_data WHERE decibelValue BETWEEN :minDb AND :maxDb")
    suspend fun getInRange(minDb: Float, maxDb: Float): List<TrainingData>
}
