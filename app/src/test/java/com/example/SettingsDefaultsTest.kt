package com.example

import com.example.domain.model.SpeechSettings
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsDefaultsTest {

  @Test
  fun defaultSettings_haveSpeed25_maleVoice_andDarkTheme() {
    val defaults = SpeechSettings()
    assertEquals(2.5f, defaults.speechRate, 0.001f)
    assertEquals(VoiceGenderPreference.MALE, defaults.voiceGender)
    assertEquals(ThemePreference.DARK, defaults.themePreference)
  }
}
