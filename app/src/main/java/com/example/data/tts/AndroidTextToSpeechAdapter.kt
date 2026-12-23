package com.example.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.domain.model.PlaybackState
import com.example.domain.model.PlaybackStatus
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.model.VoiceInfo
import com.example.domain.port.TextToSpeechPort
import com.example.domain.usecase.SpeechChunk
import com.example.domain.usecase.TextChunker
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AndroidTextToSpeechAdapter(
  private val context: Context,
) : TextToSpeechPort {

  private data class SpeakRequest(
    val text: String,
    val startOffset: Int,
    val rate: Float,
    val pitch: Float,
    val languageTag: String,
    val voiceName: String?,
    val voiceGender: VoiceGenderPreference,
    val cleanMarkdown: Boolean,
  )

  private val stateLock = Any()
  private val sessionCounter = AtomicLong(0L)

  private var tts: TextToSpeech? = null
  private var isInitialized = false
  private var isInitializing = false

  private var activeText: String = ""
  private var activeChunks: List<SpeechChunk> = emptyList()
  private var pausedCharIndex: Int = 0
  private var activeLanguageTag: String? = null
  private var activeVoiceName: String? = null
  private var activeVoiceGender: VoiceGenderPreference? = null
  private var matchedSelectedGenderNative: Boolean = false
  private var pendingRequest: SpeakRequest? = null

  private val _playbackState = MutableStateFlow(PlaybackState())
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
  override val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

  override fun warmUp() {
    synchronized(stateLock) {
      if (tts != null || isInitializing) return
      isInitializing = true
      tts =
        TextToSpeech(context.applicationContext) { status ->
          handleEngineInit(status)
        }
    }
  }

  private fun handleEngineInit(status: Int) {
    val requestToRun: SpeakRequest?
    synchronized(stateLock) {
      isInitializing = false
      if (status != TextToSpeech.SUCCESS) {
        isInitialized = false
        _playbackState.update {
          it.copy(
            status = PlaybackStatus.ERROR,
            isEngineReady = false,
            errorMessage = "Motor de voz no disponible en este dispositivo.",
          )
        }
        return
      }

      val engine = tts ?: return
      engine.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      engine.setOnUtteranceProgressListener(createProgressListener())
      isInitialized = true
      _availableVoices.value = extractVoices(engine)
      _playbackState.update { it.copy(isEngineReady = true, errorMessage = null) }
      requestToRun = pendingRequest
      pendingRequest = null
    }

    if (requestToRun != null) {
      executeSpeak(requestToRun)
    }
  }

  override fun speak(
    text: String,
    startOffset: Int,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    if (text.isBlank()) return
    val request =
      SpeakRequest(
        text = text,
        startOffset = startOffset.coerceIn(0, text.length),
        rate = rate.coerceIn(0.5f, 5.0f),
        pitch = pitch.coerceIn(0.6f, 1.6f),
        languageTag = languageTag,
        voiceName = voiceName,
        voiceGender = voiceGender,
        cleanMarkdown = cleanMarkdown,
      )

    synchronized(stateLock) {
      activeText = text
      if (!isInitialized) {
        pendingRequest = request
        _playbackState.update {
          it.copy(
            status = PlaybackStatus.PREPARING,
            currentCharIndex = request.startOffset,
            totalChars = text.length,
            errorMessage = null,
          )
        }
        warmUp()
        return
      }
    }
    executeSpeak(request)
  }

  override fun pause() {
    synchronized(stateLock) {
      val currentStatus = _playbackState.value.status
      if (currentStatus != PlaybackStatus.PLAYING && currentStatus != PlaybackStatus.PREPARING) {
        return
      }
      sessionCounter.incrementAndGet()
      pausedCharIndex = _playbackState.value.currentCharIndex
      pendingRequest = null
      tts?.stop()
      _playbackState.update {
        it.copy(
          status = PlaybackStatus.PAUSED,
          activeWordRange = null,
        )
      }
    }
  }

  override fun resume(
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    val textToResume: String
    val offset: Int
    synchronized(stateLock) {
      if (activeText.isBlank()) return
      textToResume = activeText
      offset = pausedCharIndex.coerceIn(0, activeText.length)
    }
    speak(
      text = textToResume,
      startOffset = offset,
      rate = rate,
      pitch = pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = cleanMarkdown,
    )
  }

  override fun seekBySeconds(
    secondsDelta: Int,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    val text: String
    val targetOffset: Int
    val wasPlaying: Boolean
    val clampedRate = rate.coerceIn(0.5f, 5.0f)

    synchronized(stateLock) {
      if (activeText.isBlank()) return
      text = activeText
      val currentState = _playbackState.value
      wasPlaying =
        currentState.status == PlaybackStatus.PLAYING ||
          currentState.status == PlaybackStatus.PREPARING
      val basePos =
        if (currentState.status == PlaybackStatus.PAUSED) pausedCharIndex
        else currentState.currentCharIndex

      val charsPerSecond = (14.5f * clampedRate).coerceAtLeast(6f)
      val deltaChars = (secondsDelta * charsPerSecond).toInt()
      val rawTarget = (basePos + deltaChars).coerceIn(0, (text.length - 1).coerceAtLeast(0))
      targetOffset = TextChunker.snapToWordStart(text, rawTarget)

      if (!wasPlaying) {
        pausedCharIndex = targetOffset
        _playbackState.update {
          it.copy(
            currentCharIndex = targetOffset,
            totalChars = text.length,
            activeWordRange = null,
          )
        }
        return
      }
    }

    speak(
      text = text,
      startOffset = targetOffset,
      rate = clampedRate,
      pitch = pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = cleanMarkdown,
    )
  }

  override fun seekToFraction(
    text: String,
    fraction: Float,
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    if (text.isBlank()) return
    val clampedFraction = fraction.coerceIn(0f, 1f)
    val rawOffset = (text.length * clampedFraction).toInt().coerceIn(0, (text.length - 1).coerceAtLeast(0))
    val targetOffset = TextChunker.snapToWordStart(text, rawOffset)
    val shouldAutoResume: Boolean

    synchronized(stateLock) {
      activeText = text
      val currentStatus = _playbackState.value.status
      shouldAutoResume =
        currentStatus == PlaybackStatus.PLAYING || currentStatus == PlaybackStatus.PREPARING
      if (!shouldAutoResume) {
        pausedCharIndex = targetOffset
        _playbackState.update {
          it.copy(
            currentCharIndex = targetOffset,
            totalChars = text.length,
            activeWordRange = null,
          )
        }
        return
      }
    }

    speak(
      text = text,
      startOffset = targetOffset,
      rate = rate,
      pitch = pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = cleanMarkdown,
    )
  }

  override fun updateRateLive(
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    val text: String
    val resumeFrom: Int
    synchronized(stateLock) {
      val status = _playbackState.value.status
      if (status != PlaybackStatus.PLAYING && status != PlaybackStatus.PREPARING) return
      if (activeText.isBlank()) return
      text = activeText
      resumeFrom = _playbackState.value.currentCharIndex.coerceIn(0, text.length)
    }
    speak(
      text = text,
      startOffset = resumeFrom,
      rate = rate,
      pitch = pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = cleanMarkdown,
    )
  }

  override fun stop() {
    synchronized(stateLock) {
      sessionCounter.incrementAndGet()
      pendingRequest = null
      pausedCharIndex = 0
      activeChunks = emptyList()
      tts?.stop()
      _playbackState.update {
        it.copy(
          status = PlaybackStatus.IDLE,
          currentCharIndex = 0,
          activeWordRange = null,
          errorMessage = null,
        )
      }
    }
  }

  override fun release() {
    synchronized(stateLock) {
      sessionCounter.incrementAndGet()
      pendingRequest = null
      tts?.stop()
      tts?.shutdown()
      tts = null
      isInitialized = false
      isInitializing = false
    }
  }

  private fun executeSpeak(request: SpeakRequest) {
    val engine: TextToSpeech
    val sessionId: Long
    val chunks: List<SpeechChunk>

    synchronized(stateLock) {
      engine = tts ?: return
      if (!isInitialized) {
        pendingRequest = request
        return
      }
      sessionId = sessionCounter.incrementAndGet()
      chunks =
        TextChunker.chunkText(
          rawText = request.text,
          startOffset = request.startOffset,
          cleanMarkdown = request.cleanMarkdown,
        )
      if (chunks.isEmpty()) {
        _playbackState.update {
          it.copy(
            status = PlaybackStatus.IDLE,
            currentCharIndex = 0,
            totalChars = request.text.length,
            activeWordRange = null,
          )
        }
        return
      }

      activeText = request.text
      activeChunks = chunks
      pausedCharIndex = request.startOffset

      applyLanguageAndVoiceIfNeeded(
        engine = engine,
        languageTag = request.languageTag,
        voiceName = request.voiceName,
        voiceGender = request.voiceGender,
      )
      val calibratedPitch =
        when (request.voiceGender) {
          VoiceGenderPreference.MALE ->
            if (matchedSelectedGenderNative) request.pitch
            else (request.pitch * 0.78f).coerceIn(0.55f, 1.5f)
          VoiceGenderPreference.FEMALE ->
            if (matchedSelectedGenderNative) request.pitch
            else (request.pitch * 1.14f).coerceIn(0.6f, 1.6f)
          VoiceGenderPreference.CUSTOM -> request.pitch
        }
      engine.setSpeechRate(request.rate)
      engine.setPitch(calibratedPitch)

      _playbackState.update {
        it.copy(
          status = PlaybackStatus.PREPARING,
          currentCharIndex = request.startOffset,
          totalChars = request.text.length,
          activeWordRange = null,
          errorMessage = null,
        )
      }
    }

    val params = Bundle()
    chunks.forEachIndexed { index, chunk ->
      val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
      val utteranceId = "$sessionId:$index"
      engine.speak(chunk.speakableText, queueMode, params, utteranceId)
    }
  }

  private fun applyLanguageAndVoiceIfNeeded(
    engine: TextToSpeech,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) {
    if (
      activeLanguageTag == languageTag &&
        activeVoiceName == voiceName &&
        activeVoiceGender == voiceGender
    ) {
      return
    }
    activeLanguageTag = languageTag
    activeVoiceName = voiceName
    activeVoiceGender = voiceGender

    val targetLocale = Locale.forLanguageTag(languageTag)
    val voices =
      runCatching { engine.voices }
        .getOrNull()
        .orEmpty()
        .filter { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }

    val exactLocaleVoices =
      voices.filter {
        it.locale.language.equals(targetLocale.language, ignoreCase = true) &&
          (targetLocale.country.isEmpty() ||
            it.locale.country.equals(targetLocale.country, ignoreCase = true))
      }
    val languagePool =
      exactLocaleVoices.ifEmpty {
        voices.filter { it.locale.language.equals(targetLocale.language, ignoreCase = true) }
      }

    var selectedVoice: Voice? = null
    var matchedNativeGender = false

    when (voiceGender) {
      VoiceGenderPreference.CUSTOM -> {
        selectedVoice =
          if (!voiceName.isNullOrBlank()) voices.firstOrNull { it.name == voiceName } else null
        matchedNativeGender = selectedVoice != null
      }
      VoiceGenderPreference.MALE -> {
        val maleCandidate =
          languagePool
            .filter { classifyVoiceGender(it.name) == VoiceGender.MALE }
            .sortedWith(
              compareBy<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality }
            )
            .firstOrNull()
        if (maleCandidate != null) {
          selectedVoice = maleCandidate
          matchedNativeGender = true
        } else {
          selectedVoice =
            languagePool
              .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality }
              )
              .firstOrNull()
          matchedNativeGender = false
        }
      }
      VoiceGenderPreference.FEMALE -> {
        val femaleCandidate =
          languagePool
            .filter { classifyVoiceGender(it.name) == VoiceGender.FEMALE }
            .sortedWith(
              compareBy<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality }
            )
            .firstOrNull()
        if (femaleCandidate != null) {
          selectedVoice = femaleCandidate
          matchedNativeGender = true
        } else {
          selectedVoice =
            languagePool
              .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality }
              )
              .firstOrNull()
          matchedNativeGender = false
        }
      }
    }

    matchedSelectedGenderNative = matchedNativeGender
    if (selectedVoice != null) {
      engine.voice = selectedVoice
    } else {
      engine.language = targetLocale
    }
  }

  private fun extractVoices(engine: TextToSpeech): List<VoiceInfo> {
    val rawVoices = runCatching { engine.voices }.getOrNull().orEmpty()
    return rawVoices
      .asSequence()
      .filter { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
      .map { voice ->
        val locale = voice.locale ?: Locale.getDefault()
        val displayLang =
          locale.getDisplayName(Locale("es")).replaceFirstChar { it.uppercaseChar() }
        VoiceInfo(
          name = voice.name,
          localeTag = locale.toLanguageTag(),
          displayLanguage = displayLang,
          isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
          qualityScore = voice.quality,
          gender = classifyVoiceGender(voice.name),
        )
      }
      .sortedWith(
        compareBy<VoiceInfo> { it.isNetworkConnectionRequired }
          .thenByDescending { it.localeTag.startsWith("es", ignoreCase = true) }
          .thenBy { it.gender != VoiceGender.MALE }
          .thenBy { it.displayLanguage }
          .thenByDescending { it.qualityScore }
      )
      .distinctBy { it.name }
      .toList()
  }

  private fun classifyVoiceGender(voiceName: String): VoiceGender {
    val lower = voiceName.lowercase(Locale.US)
    val maleTokens =
      listOf(
        "male",
        "masc",
        "hombre",
        "-man",
        "_man",
        "diego",
        "jorge",
        "carlos",
        "pablo",
        "enrique",
        "alonso",
        "mateo",
        "antonio",
        "raul",
        "miguel",
        "david",
        "daniel",
        "-eef-",
        "-eed-",
        "-esd-",
        "-esf-",
        "-iom-",
        "-tpd-",
        "-iol-",
        "-pte-",
        "-ptd-",
      )
    val femaleTokens =
      listOf(
        "female",
        "fem",
        "mujer",
        "woman",
        "monica",
        "paulina",
        "lucia",
        "elena",
        "sofia",
        "laura",
        "carmen",
        "maria",
        "samantha",
        "karen",
        "-eea-",
        "-eeb-",
        "-eec-",
        "-esc-",
        "-ese-",
        "-sfg-",
        "-tpc-",
        "-tpf-",
        "-iob-",
      )
    return when {
      femaleTokens.any { lower.contains(it) } -> VoiceGender.FEMALE
      maleTokens.any { lower.contains(it) } -> VoiceGender.MALE
      else -> VoiceGender.NEUTRAL
    }
  }

  private fun createProgressListener(): UtteranceProgressListener =
    object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          val chunk = activeChunks.getOrNull(chunkIndex) ?: return
          _playbackState.update {
            it.copy(
              status = PlaybackStatus.PLAYING,
              currentCharIndex = chunk.startOffset,
              errorMessage = null,
            )
          }
        }
      }

      override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          val chunk = activeChunks.getOrNull(chunkIndex) ?: return
          val globalStart = (chunk.startOffset + start).coerceIn(0, activeText.length)
          val globalEnd = (chunk.startOffset + end).coerceIn(globalStart, activeText.length)
          _playbackState.update {
            it.copy(
              status = PlaybackStatus.PLAYING,
              currentCharIndex = globalStart,
              activeWordRange = globalStart until globalEnd,
            )
          }
        }
      }

      override fun onDone(utteranceId: String?) {
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          if (chunkIndex >= activeChunks.lastIndex) {
            pausedCharIndex = 0
            _playbackState.update {
              it.copy(
                status = PlaybackStatus.IDLE,
                currentCharIndex = 0,
                activeWordRange = null,
              )
            }
          }
        }
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        handleUtteranceError(utteranceId)
      }

      override fun onError(utteranceId: String?, errorCode: Int) {
        handleUtteranceError(utteranceId)
      }

      private fun handleUtteranceError(utteranceId: String?) {
        val (sessionId, _) = parseUtteranceId(utteranceId) ?: return
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          _playbackState.update {
            it.copy(
              status = PlaybackStatus.ERROR,
              activeWordRange = null,
              errorMessage = "Error al sintetizar el audio.",
            )
          }
        }
      }
    }

  private fun parseUtteranceId(utteranceId: String?): Pair<Long, Int>? {
    if (utteranceId.isNullOrBlank()) return null
    val parts = utteranceId.split(':')
    if (parts.size != 2) return null
    val sessionId = parts[0].toLongOrNull() ?: return null
    val chunkIndex = parts[1].toIntOrNull() ?: return null
    return sessionId to chunkIndex
  }
}
