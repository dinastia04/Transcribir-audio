package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.SpeechHistoryItem

@Entity(tableName = "speech_history")
data class SpeechHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val text: String,
  val languageTag: String,
  val speechRate: Float,
  val createdAtMillis: Long,
) {
  fun toDomain(): SpeechHistoryItem =
    SpeechHistoryItem(
      id = id,
      text = text,
      languageTag = languageTag,
      speechRate = speechRate,
      createdAtMillis = createdAtMillis,
    )
}
