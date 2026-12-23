package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SpeechHistoryDao {
  @Query("SELECT * FROM speech_history ORDER BY createdAtMillis DESC")
  fun observeAll(): Flow<List<SpeechHistoryEntity>>

  @Query("SELECT * FROM speech_history ORDER BY createdAtMillis DESC LIMIT 1")
  suspend fun getLatest(): SpeechHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: SpeechHistoryEntity)

  @Query("DELETE FROM speech_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM speech_history")
  suspend fun deleteAll()
}
