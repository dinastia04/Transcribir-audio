package com.example.domain.usecase

import com.example.domain.model.PlaybackStatus
import com.example.domain.model.SpeechHistoryItem
import com.example.domain.model.SpeechSettings
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.port.SettingsRepository
import com.example.domain.port.SpeechHistoryRepository
import com.example.domain.port.TextToSpeechPort
import kotlinx.coroutines.flow.Flow

class SpeakTextUseCase(
  private val ttsPort: TextToSpeechPort,
  private val historyRepository: SpeechHistoryRepository,
) {
  suspend operator fun invoke(
    text: String,
    settings: SpeechSettings,
    startOffset: Int = 0,
    saveToHistory: Boolean = true,
  ) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    ttsPort.speak(
      text = text,
      startOffset = startOffset,
      rate = settings.speechRate,
      pitch = settings.pitch,
      languageTag = settings.languageTag,
      voiceName = settings.voiceName,
      voiceGender = settings.voiceGender,
      cleanMarkdown = settings.cleanMarkdownForSpeech,
    )
    if (saveToHistory) {
      historyRepository.saveEntry(
        text = trimmed,
        languageTag = settings.languageTag,
        speechRate = settings.speechRate,
      )
    }
  }
}

class TogglePlayPauseUseCase(
  private val ttsPort: TextToSpeechPort,
  private val speakTextUseCase: SpeakTextUseCase,
) {
  suspend operator fun invoke(currentText: String, settings: SpeechSettings) {
    val state = ttsPort.playbackState.value
    when (state.status) {
      PlaybackStatus.PLAYING,
      PlaybackStatus.PREPARING -> ttsPort.pause()
      PlaybackStatus.PAUSED ->
        ttsPort.resume(
          rate = settings.speechRate,
          pitch = settings.pitch,
          languageTag = settings.languageTag,
          voiceName = settings.voiceName,
          voiceGender = settings.voiceGender,
          cleanMarkdown = settings.cleanMarkdownForSpeech,
        )
      PlaybackStatus.IDLE,
      PlaybackStatus.ERROR -> {
        val resumeOffset =
          if (state.totalChars == currentText.length && state.currentCharIndex in 1 until currentText.length) {
            state.currentCharIndex
          } else {
            0
          }
        speakTextUseCase(
          text = currentText,
          settings = settings,
          startOffset = resumeOffset,
          saveToHistory = true,
        )
      }
    }
  }
}

class SeekSpeechUseCase(
  private val ttsPort: TextToSpeechPort,
) {
  operator fun invoke(secondsDelta: Int, settings: SpeechSettings) {
    ttsPort.seekBySeconds(
      secondsDelta = secondsDelta,
      rate = settings.speechRate,
      pitch = settings.pitch,
      languageTag = settings.languageTag,
      voiceName = settings.voiceName,
      voiceGender = settings.voiceGender,
      cleanMarkdown = settings.cleanMarkdownForSpeech,
    )
  }

  fun seekToFraction(text: String, fraction: Float, settings: SpeechSettings) {
    ttsPort.seekToFraction(
      text = text,
      fraction = fraction,
      rate = settings.speechRate,
      pitch = settings.pitch,
      languageTag = settings.languageTag,
      voiceName = settings.voiceName,
      voiceGender = settings.voiceGender,
      cleanMarkdown = settings.cleanMarkdownForSpeech,
    )
  }
}

class StopSpeechUseCase(
  private val ttsPort: TextToSpeechPort,
) {
  operator fun invoke() = ttsPort.stop()
}

class UpdateSpeechRateUseCase(
  private val settingsRepository: SettingsRepository,
  private val ttsPort: TextToSpeechPort,
) {
  suspend operator fun invoke(newRate: Float, currentSettings: SpeechSettings) {
    val clamped = newRate.coerceIn(0.5f, 5.0f)
    settingsRepository.updateSpeechRate(clamped)
    val status = ttsPort.playbackState.value.status
    if (status == PlaybackStatus.PLAYING || status == PlaybackStatus.PREPARING) {
      ttsPort.updateRateLive(
        rate = clamped,
        pitch = currentSettings.pitch,
        languageTag = currentSettings.languageTag,
        voiceName = currentSettings.voiceName,
        voiceGender = currentSettings.voiceGender,
        cleanMarkdown = currentSettings.cleanMarkdownForSpeech,
      )
    }
  }
}

class ObserveHistoryUseCase(
  private val historyRepository: SpeechHistoryRepository,
) {
  operator fun invoke(): Flow<List<SpeechHistoryItem>> = historyRepository.observeHistory()
}

class DeleteHistoryEntryUseCase(
  private val historyRepository: SpeechHistoryRepository,
) {
  suspend operator fun invoke(id: Long) = historyRepository.deleteEntry(id)
}

class ClearHistoryUseCase(
  private val historyRepository: SpeechHistoryRepository,
) {
  suspend operator fun invoke() = historyRepository.clearAll()
}

class ObserveSettingsUseCase(
  private val settingsRepository: SettingsRepository,
) {
  operator fun invoke(): Flow<SpeechSettings> = settingsRepository.settings
}

class UpdateSettingsUseCase(
  private val settingsRepository: SettingsRepository,
) {
  suspend fun setTheme(theme: ThemePreference) = settingsRepository.updateThemePreference(theme)

  suspend fun setPitch(pitch: Float) = settingsRepository.updatePitch(pitch.coerceIn(0.6f, 1.6f))

  suspend fun setLanguageAndVoice(
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) = settingsRepository.updateLanguageAndVoice(languageTag, voiceName, voiceGender)

  suspend fun setVoiceGender(voiceGender: VoiceGenderPreference) =
    settingsRepository.updateVoiceGender(voiceGender)

  suspend fun setAutoPlayOnPaste(enabled: Boolean) =
    settingsRepository.updateAutoPlayOnPaste(enabled)

  suspend fun setCleanMarkdownForSpeech(enabled: Boolean) =
    settingsRepository.updateCleanMarkdownForSpeech(enabled)
}
