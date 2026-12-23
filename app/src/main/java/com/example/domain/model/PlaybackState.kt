package com.example.domain.model

data class PlaybackState(
  val status: PlaybackStatus = PlaybackStatus.IDLE,
  val currentCharIndex: Int = 0,
  val totalChars: Int = 0,
  val activeWordRange: IntRange? = null,
  val isEngineReady: Boolean = false,
  val errorMessage: String? = null,
) {
  val progressFraction: Float
    get() =
      if (totalChars <= 0) 0f
      else (currentCharIndex.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
}
