package com.example.data.repository

import com.example.data.local.SettingsDataStore
import com.example.domain.model.SpeechSettings
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.port.SettingsRepository
import kotlinx.coroutines.flow.Flow

class DataStoreSettingsRepository(
  private val dataStore: SettingsDataStore,
) : SettingsRepository {

  override val settings: Flow<SpeechSettings> = dataStore.settingsFlow

  override suspend fun updateSpeechRate(rate: Float) = dataStore.updateSpeechRate(rate)

  override suspend fun updatePitch(pitch: Float) = dataStore.updatePitch(pitch)

  override suspend fun updateLanguageAndVoice(
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) = dataStore.updateLanguageAndVoice(languageTag, voiceName, voiceGender)

  override suspend fun updateVoiceGender(voiceGender: VoiceGenderPreference) =
    dataStore.updateVoiceGender(voiceGender)

  override suspend fun updateThemePreference(theme: ThemePreference) =
    dataStore.updateThemePreference(theme)

  override suspend fun updateAutoPlayOnPaste(enabled: Boolean) =
    dataStore.updateAutoPlayOnPaste(enabled)

  override suspend fun updateCleanMarkdownForSpeech(enabled: Boolean) =
    dataStore.updateCleanMarkdown(enabled)
}
