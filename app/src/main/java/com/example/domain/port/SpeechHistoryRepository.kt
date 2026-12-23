package com.example.domain.port

import com.example.domain.model.SpeechHistoryItem
import kotlinx.coroutines.flow.Flow

interface SpeechHistoryRepository {
  fun observeHistory(): Flow<List<SpeechHistoryItem>>

  suspend fun saveEntry(text: String, languageTag: String, speechRate: Float)

  suspend fun deleteEntry(id: Long)

  suspend fun clearAll()
}
