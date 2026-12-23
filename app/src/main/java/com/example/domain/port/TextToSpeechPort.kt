package com.example.domain.port

import com.example.domain.model.PlaybackState
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.model.VoiceInfo
import kotlinx.coroutines.flow.StateFlow

interface TextToSpeechPort {
  val playbackState: StateFlow<PlaybackState>
  val availableVoices: StateFlow<List<VoiceInfo>>

  fun warmUp()

  fun speak(
    text: String,
    startOffset: Int = 0,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
    cleanMarkdown: Boolean = true,
  )

  fun pause()

  fun resume(
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
    cleanMarkdown: Boolean = true,
  )

  fun seekBySeconds(
    secondsDelta: Int,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
    cleanMarkdown: Boolean = true,
  )

  fun seekToFraction(
    text: String,
    fraction: Float,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
    cleanMarkdown: Boolean = true,
  )

  fun updateRateLive(
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference = VoiceGenderPreference.MALE,
    cleanMarkdown: Boolean = true,
  )

  fun stop()

  fun release()
}
