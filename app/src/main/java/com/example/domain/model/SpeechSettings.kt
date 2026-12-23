package com.example.domain.model

data class SpeechSettings(
  val speechRate: Float = 2.5f,
  val pitch: Float = 1.0f,
  val languageTag: String = "es-ES",
  val voiceName: String? = null,
  val voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
  val themePreference: ThemePreference = ThemePreference.DARK,
  val autoPlayOnPaste: Boolean = false,
  val cleanMarkdownForSpeech: Boolean = true,
)
