package com.example.presentation.screens.settings

import com.example.domain.model.SpeechSettings
import com.example.domain.model.VoiceInfo

data class SettingsUiState(
  val settings: SpeechSettings = SpeechSettings(),
  val availableVoices: List<VoiceInfo> = emptyList(),
)
