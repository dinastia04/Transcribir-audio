package com.example.presentation.screens.speak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.PlaybackStatus
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.port.TextToSpeechPort
import com.example.domain.usecase.ObserveSettingsUseCase
import com.example.domain.usecase.SeekSpeechUseCase
import com.example.domain.usecase.SpeakTextUseCase
import com.example.domain.usecase.StopSpeechUseCase
import com.example.domain.usecase.TogglePlayPauseUseCase
import com.example.domain.usecase.UpdateSettingsUseCase
import com.example.domain.usecase.UpdateSpeechRateUseCase
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SpeakViewModel(
  private val ttsPort: TextToSpeechPort,
  observeSettingsUseCase: ObserveSettingsUseCase,
  private val speakTextUseCase: SpeakTextUseCase,
  private val togglePlayPauseUseCase: TogglePlayPauseUseCase,
  private val seekSpeechUseCase: SeekSpeechUseCase,
  private val stopSpeechUseCase: StopSpeechUseCase,
  private val updateSpeechRateUseCase: UpdateSpeechRateUseCase,
  private val updateSettingsUseCase: UpdateSettingsUseCase,
) : ViewModel() {

  private val textFlow = MutableStateFlow("")
  private val sliderPreviewFlow = MutableStateFlow<Float?>(null)
  private val timelinePreviewFlow = MutableStateFlow<Float?>(null)
  private val snackbarFlow = MutableStateFlow<String?>(null)
  private var speedPersistJob: Job? = null

  private val interactionFlows =
    combine(textFlow, sliderPreviewFlow, timelinePreviewFlow, snackbarFlow) {
      text,
      speedPreview,
      timelinePreview,
      snackbar ->
      InteractionSnapshot(text, speedPreview, timelinePreview, snackbar)
    }

  val uiState: StateFlow<SpeakUiState> =
    combine(
        interactionFlows,
        observeSettingsUseCase(),
        ttsPort.playbackState,
      ) { interaction, settings, playback ->
        SpeakUiState(
          text = interaction.text,
          settings = settings,
          playback = playback,
          sliderSpeedPreview = interaction.speedPreview,
          timelineScrubPreview = interaction.timelinePreview,
          snackbarMessage = interaction.snackbar,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SpeakUiState(),
      )

  private data class InteractionSnapshot(
    val text: String,
    val speedPreview: Float?,
    val timelinePreview: Float?,
    val snackbar: String?,
  )

  fun onTextChanged(newText: String) {
    val previous = textFlow.value
    textFlow.value = newText
    timelinePreviewFlow.value = null
    val status = uiState.value.playback.status
    if (previous != newText && (status == PlaybackStatus.PLAYING || status == PlaybackStatus.PAUSED)) {
      stopSpeechUseCase()
    }
  }

  fun onPasteText(pasted: String?) {
    if (pasted.isNullOrBlank()) {
      snackbarFlow.value = "El portapapeles está vacío"
      return
    }
    textFlow.value = pasted
    timelinePreviewFlow.value = null
    stopSpeechUseCase()
    if (uiState.value.settings.autoPlayOnPaste) {
      viewModelScope.launch {
        speakTextUseCase(pasted, uiState.value.settings, saveToHistory = true)
      }
    }
  }

  fun onSharedTextReceived(sharedText: String, autoPlay: Boolean = true) {
    if (sharedText.isBlank()) return
    textFlow.value = sharedText
    timelinePreviewFlow.value = null
    stopSpeechUseCase()
    if (autoPlay) {
      viewModelScope.launch {
        speakTextUseCase(sharedText, uiState.value.settings, saveToHistory = true)
      }
    }
  }

  fun loadFromHistory(historyText: String, autoPlay: Boolean = true) {
    textFlow.value = historyText
    timelinePreviewFlow.value = null
    stopSpeechUseCase()
    if (autoPlay) {
      viewModelScope.launch {
        speakTextUseCase(historyText, uiState.value.settings, saveToHistory = false)
      }
    }
  }

  fun onClearText() {
    textFlow.value = ""
    timelinePreviewFlow.value = null
    stopSpeechUseCase()
  }

  fun onTogglePlayPause() {
    val currentText = textFlow.value
    if (currentText.isBlank()) {
      snackbarFlow.value = "Pega o escribe algún texto primero"
      return
    }
    viewModelScope.launch {
      togglePlayPauseUseCase(currentText, uiState.value.settings)
    }
  }

  fun onSeekBackward() {
    if (textFlow.value.isBlank()) return
    seekSpeechUseCase(-10, uiState.value.settings)
  }

  fun onSeekForward() {
    if (textFlow.value.isBlank()) return
    seekSpeechUseCase(10, uiState.value.settings)
  }

  fun onTimelineScrubbing(fraction: Float) {
    if (textFlow.value.isBlank()) return
    timelinePreviewFlow.value = fraction.coerceIn(0f, 1f)
  }

  fun onTimelineScrubCommitted() {
    val targetFraction = timelinePreviewFlow.value ?: return
    val currentText = textFlow.value
    timelinePreviewFlow.value = null
    if (currentText.isBlank()) return
    seekSpeechUseCase.seekToFraction(
      text = currentText,
      fraction = targetFraction,
      settings = uiState.value.settings,
    )
  }

  fun onStepSpeed(delta: Float) {
    val current = uiState.value.effectiveSpeed
    val stepped = ((current + delta) * 20f).roundToInt() / 20f
    val clamped = stepped.coerceIn(0.5f, 5.0f)
    speedPersistJob?.cancel()
    sliderPreviewFlow.value = null
    viewModelScope.launch {
      updateSpeechRateUseCase(clamped, uiState.value.settings)
    }
  }

  fun onSliderSpeedChanging(rawValue: Float) {
    val snapped = ((rawValue * 20f).roundToInt() / 20f).coerceIn(0.5f, 5.0f)
    sliderPreviewFlow.value = snapped
    // Zero-cost volatile speed update directly inside SonicTimeStretcher — no TTS restart!
    val currentSettings = uiState.value.settings
    ttsPort.updateRateLive(
      rate = snapped,
      pitch = currentSettings.pitch,
      languageTag = currentSettings.languageTag,
      voiceName = currentSettings.voiceName,
      voiceGender = currentSettings.voiceGender,
      cleanMarkdown = currentSettings.cleanMarkdownForSpeech,
    )
    speedPersistJob?.cancel()
    speedPersistJob =
      viewModelScope.launch {
        delay(220)
        updateSpeechRateUseCase(snapped, uiState.value.settings)
      }
  }

  fun onSliderSpeedCommitted() {
    val preview = sliderPreviewFlow.value ?: return
    speedPersistJob?.cancel()
    sliderPreviewFlow.value = null
    viewModelScope.launch {
      updateSpeechRateUseCase(preview, uiState.value.settings)
    }
  }

  fun onQuickToggleVoiceGender() {
    val current = uiState.value.settings.voiceGender
    val next =
      when (current) {
        VoiceGenderPreference.MALE -> VoiceGenderPreference.FEMALE
        VoiceGenderPreference.FEMALE,
        VoiceGenderPreference.CUSTOM -> VoiceGenderPreference.MALE
      }
    viewModelScope.launch {
      updateSettingsUseCase.setVoiceGender(next)
      val status = uiState.value.playback.status
      if (status == PlaybackStatus.PLAYING || status == PlaybackStatus.PREPARING) {
        val currentOffset = uiState.value.playback.currentCharIndex
        val updatedSettings = uiState.value.settings.copy(voiceGender = next, voiceName = null)
        speakTextUseCase(
          text = textFlow.value,
          settings = updatedSettings,
          startOffset = currentOffset,
          saveToHistory = false,
        )
      }
    }
  }

  fun onSnackbarConsumed() {
    snackbarFlow.value = null
  }

  companion object {
    fun formatSpeed(speed: Float): String {
      val rounded = (speed * 100f).roundToInt() / 100f
      return if (rounded % 1.0f == 0f || (rounded * 10f) % 1.0f == 0f) {
        String.format(Locale.US, "%.1f", rounded)
      } else {
        String.format(Locale.US, "%.2f", rounded)
      }
    }

    fun formatDuration(seconds: Int): String {
      val safe = seconds.coerceAtLeast(0)
      val mins = safe / 60
      val secs = safe % 60
      return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun factory(
      ttsPort: TextToSpeechPort,
      observeSettingsUseCase: ObserveSettingsUseCase,
      speakTextUseCase: SpeakTextUseCase,
      togglePlayPauseUseCase: TogglePlayPauseUseCase,
      seekSpeechUseCase: SeekSpeechUseCase,
      stopSpeechUseCase: StopSpeechUseCase,
      updateSpeechRateUseCase: UpdateSpeechRateUseCase,
      updateSettingsUseCase: UpdateSettingsUseCase,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return SpeakViewModel(
            ttsPort = ttsPort,
            observeSettingsUseCase = observeSettingsUseCase,
            speakTextUseCase = speakTextUseCase,
            togglePlayPauseUseCase = togglePlayPauseUseCase,
            seekSpeechUseCase = seekSpeechUseCase,
            stopSpeechUseCase = stopSpeechUseCase,
            updateSpeechRateUseCase = updateSpeechRateUseCase,
            updateSettingsUseCase = updateSettingsUseCase,
          ) as T
        }
      }
  }
}
