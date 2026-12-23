package com.example.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.port.TextToSpeechPort
import com.example.domain.usecase.ObserveSettingsUseCase
import com.example.domain.usecase.UpdateSettingsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  observeSettingsUseCase: ObserveSettingsUseCase,
  private val updateSettingsUseCase: UpdateSettingsUseCase,
  private val ttsPort: TextToSpeechPort,
) : ViewModel() {

  val uiState: StateFlow<SettingsUiState> =
    combine(observeSettingsUseCase(), ttsPort.availableVoices) { settings, voices ->
        SettingsUiState(settings = settings, availableVoices = voices)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(),
      )

  fun onThemeSelected(theme: ThemePreference) {
    viewModelScope.launch { updateSettingsUseCase.setTheme(theme) }
  }

  fun onVoiceGenderSelected(voiceGender: VoiceGenderPreference) {
    viewModelScope.launch {
      updateSettingsUseCase.setVoiceGender(voiceGender)
      previewVoice(voiceGender = voiceGender, languageTag = uiState.value.settings.languageTag, voiceName = null)
    }
  }

  fun onPreviewCurrentVoice() {
    val s = uiState.value.settings
    previewVoice(voiceGender = s.voiceGender, languageTag = s.languageTag, voiceName = s.voiceName)
  }

  private fun previewVoice(
    voiceGender: VoiceGenderPreference,
    languageTag: String,
    voiceName: String?,
  ) {
    val s = uiState.value.settings
    val sampleText =
      when {
        languageTag.startsWith("en", ignoreCase = true) ->
          if (voiceGender == VoiceGenderPreference.FEMALE) "Hello, this is the female voice."
          else "Hello, this is the male voice."
        languageTag.startsWith("pt", ignoreCase = true) ->
          if (voiceGender == VoiceGenderPreference.FEMALE) "Olá, esta é a voz feminina."
          else "Olá, esta é a voz masculina."
        else ->
          when (voiceGender) {
            VoiceGenderPreference.MALE -> "Hola, así suena la voz masculina."
            VoiceGenderPreference.FEMALE -> "Hola, así suena la voz femenina."
            VoiceGenderPreference.CUSTOM -> "Hola, así suena la voz seleccionada."
          }
      }
    ttsPort.speak(
      text = sampleText,
      startOffset = 0,
      rate = s.speechRate.coerceIn(0.8f, 1.5f),
      pitch = s.pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = false,
    )
  }

  fun onAutoPlayOnPasteChanged(enabled: Boolean) {
    viewModelScope.launch { updateSettingsUseCase.setAutoPlayOnPaste(enabled) }
  }

  fun onCleanMarkdownChanged(enabled: Boolean) {
    viewModelScope.launch { updateSettingsUseCase.setCleanMarkdownForSpeech(enabled) }
  }

  fun onPitchChanged(pitch: Float) {
    viewModelScope.launch { updateSettingsUseCase.setPitch(pitch) }
  }

  fun onLanguageAndVoiceSelected(
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) {
    viewModelScope.launch {
      updateSettingsUseCase.setLanguageAndVoice(languageTag, voiceName, voiceGender)
      previewVoice(voiceGender = voiceGender, languageTag = languageTag, voiceName = voiceName)
    }
  }

  companion object {
    fun factory(
      observeSettingsUseCase: ObserveSettingsUseCase,
      updateSettingsUseCase: UpdateSettingsUseCase,
      ttsPort: TextToSpeechPort,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return SettingsViewModel(
            observeSettingsUseCase = observeSettingsUseCase,
            updateSettingsUseCase = updateSettingsUseCase,
            ttsPort = ttsPort,
          ) as T
        }
      }
  }
}
