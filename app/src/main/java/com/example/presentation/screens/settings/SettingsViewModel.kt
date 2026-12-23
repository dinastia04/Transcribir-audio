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
  ttsPort: TextToSpeechPort,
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
    viewModelScope.launch { updateSettingsUseCase.setVoiceGender(voiceGender) }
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
