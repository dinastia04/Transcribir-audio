package com.example.domain.port

import com.example.domain.model.SpeechSettings
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
  val settings: Flow<SpeechSettings>

  suspend fun updateSpeechRate(rate: Float)

  suspend fun updatePitch(pitch: Float)

  suspend fun updateLanguageAndVoice(
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  )

  suspend fun updateVoiceGender(voiceGender: VoiceGenderPreference)

  suspend fun updateThemePreference(theme: ThemePreference)

  suspend fun updateAutoPlayOnPaste(enabled: Boolean)

  suspend fun updateCleanMarkdownForSpeech(enabled: Boolean)
}
