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
      val speed = effectiveSpeed.coerceAtLeast(0.5f).toDouble()
      if (playback.totalChars == text.length && playback.totalAudioSecAt1x > 0.0) {
        return (playback.totalAudioSecAt1x / speed).roundToInt().coerceAtLeast(1)
      }
      val baseCpsAt1x = (playback.measuredCharsPerSecondAt1x ?: 13.5f).toDouble()
      val charsPerSecond = (baseCpsAt1x * speed).coerceAtLeast(3.0)
      return (text.length / charsPerSecond).roundToInt().coerceAtLeast(1)
    }

  val estimatedElapsedSeconds: Int
    get() {
      if (text.isBlank()) return 0
      val total = estimatedTotalSeconds
      if (total <= 0) return 0
      timelineScrubPreview?.let { preview ->
        return (total * preview.coerceIn(0f, 1f)).roundToInt().coerceIn(0, total)
      }
      val speed = effectiveSpeed.coerceAtLeast(0.5f).toDouble()
      if (playback.totalChars == text.length && playback.totalAudioSecAt1x > 0.0) {
        // Small epsilon (0.08s) prevents off-by-one flicker right after +/-10s seeks (e.g., 19.99s -> 0:20)
        return (playback.elapsedAudioSecAt1x / speed + 0.08).toInt().coerceIn(0, total)
      }
      return (total * effectiveProgressFraction).roundToInt().coerceIn(0, total)
    }
}
