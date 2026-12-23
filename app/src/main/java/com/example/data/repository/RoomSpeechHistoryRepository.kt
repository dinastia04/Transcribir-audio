package com.example.data.repository

import com.example.data.local.SpeechHistoryDao
import com.example.data.local.SpeechHistoryEntity
import com.example.domain.model.SpeechHistoryItem
import com.example.domain.port.SpeechHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSpeechHistoryRepository(
  private val dao: SpeechHistoryDao,
) : SpeechHistoryRepository {

  override fun observeHistory(): Flow<List<SpeechHistoryItem>> =
    dao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override suspend fun saveEntry(text: String, languageTag: String, speechRate: Float) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    val latest = dao.getLatest()
    if (latest != null && latest.text == trimmed) {
      // Update timestamp and rate instead of creating duplicate consecutive entries
      dao.insert(
        latest.copy(
          languageTag = languageTag,
          speechRate = speechRate,
          createdAtMillis = System.currentTimeMillis(),
        )
      )
      return
    }
    dao.insert(
      SpeechHistoryEntity(
        text = trimmed,
        languageTag = languageTag,
        speechRate = speechRate,
        createdAtMillis = System.currentTimeMillis(),
      )
    )
  }

  override suspend fun deleteEntry(id: Long) = dao.deleteById(id)

  override suspend fun clearAll() = dao.deleteAll()
}
