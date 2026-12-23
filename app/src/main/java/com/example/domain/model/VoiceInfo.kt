package com.example.domain.model

enum class VoiceGender {
  MALE,
  FEMALE,
  NEUTRAL,
}

data class VoiceInfo(
  val name: String,
  val localeTag: String,
  val displayLanguage: String,
  val isNetworkConnectionRequired: Boolean,
  val qualityScore: Int,
  val gender: VoiceGender = VoiceGender.NEUTRAL,
)
