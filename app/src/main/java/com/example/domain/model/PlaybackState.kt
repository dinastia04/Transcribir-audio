package com.example.domain.model

data class PlaybackState(
  val status: PlaybackStatus = PlaybackStatus.IDLE,
  val currentCharIndex: Int = 0,
  val totalChars: Int = 0,
  val activeWordRange: IntRange? = null,
  val isEngineReady: Boolean = false,
  val measuredCharsPerSecondAt1x: Float? = null,
  val elapsedAudioSecAt1x: Double = 0.0,
  val totalAudioSecAt1x: Double = 0.0,
  val isTotalDurationExact: Boolean = false,
  val errorMessage: String? = null,
) {
  val progressFraction: Float
    get() =
      when {
        totalAudioSecAt1x > 0.0 -> (elapsedAudioSecAt1x / totalAudioSecAt1x).toFloat().coerceIn(0f, 1f)
        totalChars <= 0 -> 0f
        else -> (currentCharIndex.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
      }
}
