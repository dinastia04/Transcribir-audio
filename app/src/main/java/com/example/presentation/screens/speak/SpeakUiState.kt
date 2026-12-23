package com.example.presentation.screens.speak

import com.example.domain.model.PlaybackState
import com.example.domain.model.SpeechSettings
import kotlin.math.roundToInt

data class SpeakUiState(
  val text: String = "",
  val settings: SpeechSettings = SpeechSettings(),
  val playback: PlaybackState = PlaybackState(),
  val sliderSpeedPreview: Float? = null,
  val timelineScrubPreview: Float? = null,
  val snackbarMessage: String? = null,
) {
  val effectiveSpeed: Float
    get() = sliderSpeedPreview ?: settings.speechRate

  val effectiveProgressFraction: Float
    get() {
      if (text.isBlank()) return 0f
      timelineScrubPreview?.let { return it.coerceIn(0f, 1f) }
      if (playback.totalChars == text.length && playback.totalChars > 0) {
        return playback.progressFraction
      }
      return 0f
    }

  val estimatedTotalSeconds: Int
    get() {
      if (text.isBlank()) return 0
      val charsPerSecond = (14.5f * effectiveSpeed).coerceAtLeast(6f)
      return (text.length / charsPerSecond).roundToInt().coerceAtLeast(1)
    }

  val estimatedElapsedSeconds: Int
    get() = (estimatedTotalSeconds * effectiveProgressFraction).roundToInt()
}
