package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SpeechSettings
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "tts_settings")

class SettingsDataStore(private val context: Context) {

  private object Keys {
    val SPEECH_RATE = floatPreferencesKey("speech_rate")
    val PITCH = floatPreferencesKey("pitch")
    val LANGUAGE_TAG = stringPreferencesKey("language_tag")
    val VOICE_NAME = stringPreferencesKey("voice_name")
    val VOICE_GENDER = stringPreferencesKey("voice_gender")
    val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
    val AUTO_PLAY_ON_PASTE = booleanPreferencesKey("auto_play_on_paste")
    val CLEAN_MARKDOWN = booleanPreferencesKey("clean_markdown")
  }

  val settingsFlow: Flow<SpeechSettings> =
    context.settingsDataStore.data.map { prefs ->
      val themeName = prefs[Keys.THEME_PREFERENCE] ?: ThemePreference.DARK.name
      val theme =
        runCatching { ThemePreference.valueOf(themeName) }.getOrDefault(ThemePreference.DARK)
      val genderName = prefs[Keys.VOICE_GENDER] ?: VoiceGenderPreference.MALE.name
      val gender =
        runCatching { VoiceGenderPreference.valueOf(genderName) }
          .getOrDefault(VoiceGenderPreference.MALE)

      SpeechSettings(
        speechRate = (prefs[Keys.SPEECH_RATE] ?: 2.5f).coerceIn(0.5f, 5.0f),
        pitch = (prefs[Keys.PITCH] ?: 1.0f).coerceIn(0.6f, 1.6f),
        languageTag = prefs[Keys.LANGUAGE_TAG] ?: "es-ES",
        voiceName = prefs[Keys.VOICE_NAME],
        voiceGender = gender,
        themePreference = theme,
        autoPlayOnPaste = prefs[Keys.AUTO_PLAY_ON_PASTE] ?: false,
        cleanMarkdownForSpeech = prefs[Keys.CLEAN_MARKDOWN] ?: true,
      )
    }

  suspend fun updateSpeechRate(rate: Float) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.5f, 5.0f) }
    }
  }

  suspend fun updatePitch(pitch: Float) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { it[Keys.PITCH] = pitch.coerceIn(0.6f, 1.6f) }
    }
  }

  suspend fun updateLanguageAndVoice(
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { prefs ->
        prefs[Keys.LANGUAGE_TAG] = languageTag
        prefs[Keys.VOICE_GENDER] = voiceGender.name
        if (voiceName == null) {
          prefs.remove(Keys.VOICE_NAME)
        } else {
          prefs[Keys.VOICE_NAME] = voiceName
        }
      }
    }
  }

  suspend fun updateVoiceGender(voiceGender: VoiceGenderPreference) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { prefs ->
        prefs[Keys.VOICE_GENDER] = voiceGender.name
        if (voiceGender != VoiceGenderPreference.CUSTOM) {
          prefs.remove(Keys.VOICE_NAME)
        }
      }
    }
  }

  suspend fun updateThemePreference(theme: ThemePreference) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { it[Keys.THEME_PREFERENCE] = theme.name }
    }
  }

  suspend fun updateAutoPlayOnPaste(enabled: Boolean) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { it[Keys.AUTO_PLAY_ON_PASTE] = enabled }
    }
  }

  suspend fun updateCleanMarkdown(enabled: Boolean) {
    withContext(NonCancellable) {
      context.settingsDataStore.edit { it[Keys.CLEAN_MARKDOWN] = enabled }
    }
  }
}
