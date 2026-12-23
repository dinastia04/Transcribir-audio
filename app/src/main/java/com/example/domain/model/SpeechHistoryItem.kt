package com.example.domain.model

data class SpeechHistoryItem(
  val id: Long = 0L,
  val text: String,
  val languageTag: String,
  val speechRate: Float,
  val createdAtMillis: Long,
)
