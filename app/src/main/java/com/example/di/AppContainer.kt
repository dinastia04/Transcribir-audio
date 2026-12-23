package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.DataStoreSettingsRepository
import com.example.data.repository.RoomSpeechHistoryRepository
import com.example.data.tts.AndroidTextToSpeechAdapter
import com.example.domain.port.SettingsRepository
import com.example.domain.port.SpeechHistoryRepository
import com.example.domain.port.TextToSpeechPort
import com.example.domain.usecase.ClearHistoryUseCase
import com.example.domain.usecase.DeleteHistoryEntryUseCase
import com.example.domain.usecase.ObserveHistoryUseCase
import com.example.domain.usecase.ObserveSettingsUseCase
import com.example.domain.usecase.SeekSpeechUseCase
import com.example.domain.usecase.SpeakTextUseCase
import com.example.domain.usecase.StopSpeechUseCase
import com.example.domain.usecase.TogglePlayPauseUseCase
import com.example.domain.usecase.UpdateSettingsUseCase
import com.example.domain.usecase.UpdateSpeechRateUseCase

class AppContainer(context: Context) {

  private val appContext = context.applicationContext

  private val database: AppDatabase by lazy {
    Room.databaseBuilder(appContext, AppDatabase::class.java, "tts_app.db").build()
  }

  private val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(appContext) }

  val ttsPort: TextToSpeechPort by lazy { AndroidTextToSpeechAdapter(appContext) }

  val historyRepository: SpeechHistoryRepository by lazy {
    RoomSpeechHistoryRepository(database.speechHistoryDao())
  }

  val settingsRepository: SettingsRepository by lazy {
    DataStoreSettingsRepository(settingsDataStore)
  }

  val speakTextUseCase: SpeakTextUseCase by lazy {
    SpeakTextUseCase(ttsPort, historyRepository)
  }

  val togglePlayPauseUseCase: TogglePlayPauseUseCase by lazy {
    TogglePlayPauseUseCase(ttsPort, speakTextUseCase)
  }

  val seekSpeechUseCase: SeekSpeechUseCase by lazy { SeekSpeechUseCase(ttsPort) }

  val stopSpeechUseCase: StopSpeechUseCase by lazy { StopSpeechUseCase(ttsPort) }

  val updateSpeechRateUseCase: UpdateSpeechRateUseCase by lazy {
    UpdateSpeechRateUseCase(settingsRepository, ttsPort)
  }

  val observeHistoryUseCase: ObserveHistoryUseCase by lazy {
    ObserveHistoryUseCase(historyRepository)
  }

  val deleteHistoryEntryUseCase: DeleteHistoryEntryUseCase by lazy {
    DeleteHistoryEntryUseCase(historyRepository)
  }

  val clearHistoryUseCase: ClearHistoryUseCase by lazy {
    ClearHistoryUseCase(historyRepository)
  }

  val observeSettingsUseCase: ObserveSettingsUseCase by lazy {
    ObserveSettingsUseCase(settingsRepository)
  }

  val updateSettingsUseCase: UpdateSettingsUseCase by lazy {
    UpdateSettingsUseCase(settingsRepository)
  }
}
