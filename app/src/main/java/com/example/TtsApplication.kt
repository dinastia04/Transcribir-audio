package com.example

import android.app.Application
import com.example.di.AppContainer

class TtsApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    // Pre-warm the on-device TTS engine at startup for near-zero latency
    container.ttsPort.warmUp()
  }
}
