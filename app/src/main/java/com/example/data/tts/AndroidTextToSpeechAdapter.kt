package com.example.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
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
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Low-latency Text-to-Speech engine adapter with mathematically exact playback speed
 * from 0.5x to 5.0x.
 *
 * Vendor Android TTS engines compress and clamp `TextToSpeech.setSpeechRate()` (often
 * plateauing around ~2.0x–2.5x). To guarantee faithful linear speeds (true 2x, 3x, 5x),
 * this adapter always synthesizes clean 1.0x audio via `synthesizeToFile` and pipes the
 * PCM stream through [SonicTimeStretcher] into an [AudioTrack] via [PcmStreamPlayer].
 *
 * Audio starts immediately when `UtteranceProgressListener.onAudioAvailable` streams the
 * first PCM slices, and seamlessly falls back to parsing the synthesized WAV file in
 * `onDone` on TTS engines that do not invoke `onAudioAvailable`.
 */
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
  private val pcmCacheDir: File by lazy {
    File(context.cacheDir, "tts_pcm").apply { mkdirs() }
  }

  private var tts: TextToSpeech? = null
  private var isInitialized = false
  private var isInitializing = false

  private var activeText: String = ""
  private var activeChunks: List<SpeechChunk> = emptyList()
  private var activeChunkBuffers: List<ChunkPcmBuffer> = emptyList()
  private var sessionBaseStartOffset: Int = 0
  private var activeLanguageTag: String? = null
  private var activeVoiceName: String? = null
  private var activeVoiceGender: VoiceGenderPreference? = null
  private var activePitch: Float = 1.0f
  private var activeSpeed: Float = 2.5f
  private var matchedSelectedGenderNative: Boolean = false
  private var pausedCharIndex: Int = 0
  private var currentAudioChunkIdx: Int = 0
  private var currentAudioFrameOffset: Int = 0
  private var currentUnplayedOutputSec: Double = 0.0
  private var currentSeekGeneration: Long = 0L
  private var cachedVoiceCpsAt1x: Float? = null
  private var pendingRequest: SpeakRequest? = null

  private val chunkFiles = ConcurrentHashMap<String, File>()
  private val chunkAudioFormats = ConcurrentHashMap<String, Int>()

  private val _playbackState = MutableStateFlow(PlaybackState())
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
  override val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

  private val pcmPlayer =
    PcmStreamPlayer(
      object : PcmPlaybackCallbacks {
        override fun onPlaybackStarted(chunkIndex: Int, charOffset: Int, seekGeneration: Long) {
          synchronized(stateLock) {
            if (seekGeneration != currentSeekGeneration) return
            val snapshot = buildTimelineSnapshotLocked(chunkIndex, 0, 0.0, activeSpeed)
            _playbackState.update {
              it.copy(
                status = PlaybackStatus.PLAYING,
                currentCharIndex = snapshot.currentCharOffset.coerceIn(0, activeText.length),
                totalChars = activeText.length,
                elapsedAudioSecAt1x = snapshot.elapsedAudioSecAt1x,
                totalAudioSecAt1x = snapshot.totalAudioSecAt1x,
                isTotalDurationExact = snapshot.isTotalExact,
                errorMessage = null,
              )
            }
          }
        }

        override fun onProgress(
          chunkIndex: Int,
          inputFrame: Int,
          unplayedOutputSec: Double,
          speed: Float,
          seekGeneration: Long,
        ) {
          synchronized(stateLock) {
            if (seekGeneration != currentSeekGeneration) return
            if (_playbackState.value.status != PlaybackStatus.PLAYING) return
            activeSpeed = speed
            currentAudioChunkIdx = chunkIndex
            currentAudioFrameOffset = inputFrame
            currentUnplayedOutputSec = unplayedOutputSec
            val snapshot =
              buildTimelineSnapshotLocked(chunkIndex, inputFrame, unplayedOutputSec, speed)
            pausedCharIndex = snapshot.currentCharOffset
            _playbackState.update {
              it.copy(
                currentCharIndex = snapshot.currentCharOffset,
                totalChars = activeText.length,
                elapsedAudioSecAt1x = snapshot.elapsedAudioSecAt1x,
                totalAudioSecAt1x = snapshot.totalAudioSecAt1x,
                isTotalDurationExact = snapshot.isTotalExact,
              )
            }
          }
        }

        override fun onCompleted(sessionId: Long) {
          synchronized(stateLock) {
            if (sessionId != sessionCounter.get()) return
            pausedCharIndex = 0
            currentAudioChunkIdx = 0
            currentAudioFrameOffset = 0
            currentUnplayedOutputSec = 0.0
            _playbackState.update {
              it.copy(
                status = PlaybackStatus.IDLE,
                currentCharIndex = 0,
                elapsedAudioSecAt1x = 0.0,
                activeWordRange = null,
              )
            }
          }
        }

        override fun onError(message: String) {
          synchronized(stateLock) {
            _playbackState.update {
              it.copy(
                status = PlaybackStatus.ERROR,
                activeWordRange = null,
                errorMessage = message,
              )
            }
          }
        }
      }
    )

  override fun warmUp() {
    clearStaleCacheFiles()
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
      val snapshot =
        buildTimelineSnapshotLocked(
          currentAudioChunkIdx,
          currentAudioFrameOffset,
          currentUnplayedOutputSec,
          activeSpeed,
        )
      pausedCharIndex = snapshot.currentCharOffset
      pcmPlayer.pause()
      _playbackState.update {
        it.copy(
          status = PlaybackStatus.PAUSED,
          currentCharIndex = snapshot.currentCharOffset,
          elapsedAudioSecAt1x = snapshot.elapsedAudioSecAt1x,
          totalAudioSecAt1x = snapshot.totalAudioSecAt1x,
          isTotalDurationExact = snapshot.isTotalExact,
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
    val canInstantResume: Boolean
    val fallbackText: String
    val fallbackOffset: Int
    val clampedRate = rate.coerceIn(0.5f, 5.0f)

    synchronized(stateLock) {
      if (activeText.isBlank()) return
      val voiceChanged =
        activeLanguageTag != languageTag ||
          activeVoiceName != voiceName ||
          activeVoiceGender != voiceGender ||
          kotlin.math.abs(activePitch - pitch) > 0.01f
      canInstantResume = !voiceChanged && activeChunkBuffers.isNotEmpty()
      fallbackText = activeText
      fallbackOffset = pausedCharIndex.coerceIn(0, activeText.length)

      if (canInstantResume) {
        activeSpeed = clampedRate
        pcmPlayer.setSpeedLive(clampedRate)
        pcmPlayer.resume()
        _playbackState.update {
          it.copy(
            status = PlaybackStatus.PLAYING,
            errorMessage = null,
          )
        }
        return
      }
    }

    speak(
      text = fallbackText,
      startOffset = fallbackOffset,
      rate = clampedRate,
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
    val resynthOffset: Int
    val clampedRate = rate.coerceIn(0.5f, 5.0f)

    synchronized(stateLock) {
      if (activeText.isBlank()) return
      text = activeText
      val currentState = _playbackState.value
      val wasPlaying =
        currentState.status == PlaybackStatus.PLAYING ||
          currentState.status == PlaybackStatus.PREPARING
      val cps = currentCpsAt1xLocked()

      // Use exact PCM frame math whenever session buffers are available
      if (activeChunkBuffers.isNotEmpty() && currentState.totalChars == text.length) {
        val entries = buildTimelineEntriesLocked()
        val target =
          AudioTimelineCalculator.computeSeekBySeconds(
            chunks = entries,
            baseStartCharOffset = sessionBaseStartOffset,
            totalTextLength = text.length,
            currentChunkIndex = currentAudioChunkIdx,
            currentFrameInChunk = currentAudioFrameOffset,
            unplayedOutputSec = currentUnplayedOutputSec,
            secondsDelta = secondsDelta,
            speed = clampedRate,
            charsPerSecondAt1x = cps,
          )
        if (target != null) {
          when (target) {
            is SeekTarget.InMemory -> {
              applyInMemorySeekLocked(target, clampedRate, text.length)
              return
            }
            is SeekTarget.Resynthesize -> {
              val snapped = TextChunker.snapToWordStart(text, target.charOffset)
              if (!wasPlaying) {
                pausedCharIndex = snapped
                _playbackState.update {
                  it.copy(
                    currentCharIndex = snapped,
                    totalChars = text.length,
                    elapsedAudioSecAt1x = target.targetAudioSecAt1x,
                    activeWordRange = null,
                  )
                }
                return
              }
              resynthOffset = snapped
            }
          }
        } else {
          return
        }
      } else {
        // Fallback when no active buffers exist yet (e.g., before first Play)
        val deltaChars = (secondsDelta * cps * clampedRate).toInt()
        val rawTarget = (currentState.currentCharIndex + deltaChars).coerceIn(0, (text.length - 1).coerceAtLeast(0))
        resynthOffset = TextChunker.snapToWordStart(text, rawTarget)
        if (!wasPlaying) {
          val estTotal = text.length.toDouble() / cps.toDouble()
          val estElapsed = (resynthOffset.toDouble() / cps.toDouble()).coerceIn(0.0, estTotal)
          pausedCharIndex = resynthOffset
          _playbackState.update {
            it.copy(
              currentCharIndex = resynthOffset,
              totalChars = text.length,
              elapsedAudioSecAt1x = estElapsed,
              totalAudioSecAt1x = estTotal,
              isTotalDurationExact = false,
              activeWordRange = null,
            )
          }
          return
        }
      }
    }

    speak(
      text = text,
      startOffset = resynthOffset,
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
    val clampedRate = rate.coerceIn(0.5f, 5.0f)
    val resynthOffset: Int

    synchronized(stateLock) {
      activeText = text
      val currentState = _playbackState.value
      val shouldAutoResume =
        currentState.status == PlaybackStatus.PLAYING ||
          currentState.status == PlaybackStatus.PREPARING
      val cps = currentCpsAt1xLocked()

      if (activeChunkBuffers.isNotEmpty() && currentState.totalChars == text.length) {
        val entries = buildTimelineEntriesLocked()
        val target =
          AudioTimelineCalculator.computeSeekByFraction(
            chunks = entries,
            baseStartCharOffset = sessionBaseStartOffset,
            totalTextLength = text.length,
            fraction = clampedFraction,
            charsPerSecondAt1x = cps,
          )
        if (target != null) {
          when (target) {
            is SeekTarget.InMemory -> {
              applyInMemorySeekLocked(target, clampedRate, text.length)
              return
            }
            is SeekTarget.Resynthesize -> {
              val snapped = TextChunker.snapToWordStart(text, target.charOffset)
              if (!shouldAutoResume) {
                pausedCharIndex = snapped
                _playbackState.update {
                  it.copy(
                    currentCharIndex = snapped,
                    totalChars = text.length,
                    elapsedAudioSecAt1x = target.targetAudioSecAt1x,
                    activeWordRange = null,
                  )
                }
                return
              }
              resynthOffset = snapped
            }
          }
        } else {
          return
        }
      } else {
        val rawOffset =
          (text.length * clampedFraction).toInt().coerceIn(0, (text.length - 1).coerceAtLeast(0))
        resynthOffset = TextChunker.snapToWordStart(text, rawOffset)
        if (!shouldAutoResume) {
          val estTotal = text.length.toDouble() / cps.toDouble()
          val estElapsed = estTotal * clampedFraction.toDouble()
          pausedCharIndex = resynthOffset
          _playbackState.update {
            it.copy(
              currentCharIndex = resynthOffset,
              totalChars = text.length,
              elapsedAudioSecAt1x = estElapsed,
              totalAudioSecAt1x = estTotal,
              isTotalDurationExact = false,
              activeWordRange = null,
            )
          }
          return
        }
      }
    }

    speak(
      text = text,
      startOffset = resynthOffset,
      rate = clampedRate,
      pitch = pitch,
      languageTag = languageTag,
      voiceName = voiceName,
      voiceGender = voiceGender,
      cleanMarkdown = cleanMarkdown,
    )
  }

  private fun applyInMemorySeekLocked(
    target: SeekTarget.InMemory,
    speed: Float,
    totalTextLength: Int,
  ) {
    val nextGen = ++currentSeekGeneration
    activeSpeed = speed
    currentAudioChunkIdx = target.chunkIndex
    currentAudioFrameOffset = target.frameOffset
    currentUnplayedOutputSec = 0.0
    pausedCharIndex = target.charOffset

    val (totalSec, isExact) =
      AudioTimelineCalculator.computeTotalDurationSec(
        chunks = buildTimelineEntriesLocked(),
        baseStartCharOffset = sessionBaseStartOffset,
        charsPerSecondAt1x = currentCpsAt1xLocked(),
      )

    pcmPlayer.seekTo(target.chunkIndex, target.frameOffset, nextGen)
    _playbackState.update {
      it.copy(
        currentCharIndex = target.charOffset,
        totalChars = totalTextLength,
        elapsedAudioSecAt1x = target.exactAudioSecAt1x,
        totalAudioSecAt1x = totalSec,
        isTotalDurationExact = isExact,
        activeWordRange = null,
      )
    }
  }

  private fun buildTimelineEntriesLocked(): List<ChunkTimelineEntry> =
    activeChunkBuffers.map { buf ->
      ChunkTimelineEntry(
        chunkIndex = buf.chunkIndex,
        startCharOffset = buf.startCharOffset,
        endCharOffset = buf.endCharOffset,
        totalFrames = buf.totalFrames(),
        sampleRateHz = buf.sampleRateHz,
        isSynthesisComplete = buf.isSynthesisComplete,
      )
    }

  private fun currentCpsAt1xLocked(): Float =
    cachedVoiceCpsAt1x ?: AudioTimelineCalculator.DEFAULT_CHARS_PER_SECOND_AT_1X

  private fun buildTimelineSnapshotLocked(
    chunkIndex: Int,
    frameOffset: Int,
    unplayedOutputSec: Double,
    speed: Float,
  ): TimelineSnapshot =
    AudioTimelineCalculator.computeSnapshot(
      chunks = buildTimelineEntriesLocked(),
      baseStartCharOffset = sessionBaseStartOffset,
      totalTextLength = activeText.length,
      currentChunkIndex = chunkIndex,
      currentFrameInChunk = frameOffset,
      unplayedOutputSec = unplayedOutputSec,
      speed = speed,
      charsPerSecondAt1x = currentCpsAt1xLocked(),
    )

  override fun updateRateLive(
    rate: Float,
    pitch: Float,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
    cleanMarkdown: Boolean,
  ) {
    val clamped = rate.coerceIn(0.5f, 5.0f)
    activeSpeed = clamped
    // Instantaneous, zero-restart speed update applied directly inside SonicTimeStretcher
    pcmPlayer.setSpeedLive(clamped)
  }

  override fun stop() {
    synchronized(stateLock) {
      sessionCounter.incrementAndGet()
      currentSeekGeneration++
      pendingRequest = null
      pausedCharIndex = 0
      sessionBaseStartOffset = 0
      currentAudioChunkIdx = 0
      currentAudioFrameOffset = 0
      currentUnplayedOutputSec = 0.0
      activeChunks = emptyList()
      activeChunkBuffers = emptyList()
      pcmPlayer.stop()
      tts?.stop()
      clearStaleCacheFiles()
      _playbackState.update {
        it.copy(
          status = PlaybackStatus.IDLE,
          currentCharIndex = 0,
          elapsedAudioSecAt1x = 0.0,
          totalAudioSecAt1x = 0.0,
          isTotalDurationExact = false,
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
      activeChunkBuffers = emptyList()
      pcmPlayer.stop()
      tts?.stop()
      tts?.shutdown()
      tts = null
      isInitialized = false
      isInitializing = false
      clearStaleCacheFiles()
    }
  }

  private fun executeSpeak(request: SpeakRequest) {
    val engine: TextToSpeech
    val sessionId: Long
    val chunks: List<SpeechChunk>
    val buffers: List<ChunkPcmBuffer>

    synchronized(stateLock) {
      engine = tts ?: return
      if (!isInitialized) {
        pendingRequest = request
        return
      }
      pcmPlayer.stop()
      engine.stop()
      clearStaleCacheFiles()

      sessionId = sessionCounter.incrementAndGet()
      chunks =
        TextChunker.chunkText(
          rawText = request.text,
          startOffset = request.startOffset,
          cleanMarkdown = request.cleanMarkdown,
          firstChunkMaxLength = 120,
          subsequentChunkMaxLength = 320,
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

      buffers =
        chunks.mapIndexed { idx, chunk ->
          ChunkPcmBuffer(
            chunkIndex = idx,
            startCharOffset = chunk.startOffset,
            endCharOffset = chunk.endOffset,
          )
        }

      activeText = request.text
      activeChunks = chunks
      activeChunkBuffers = buffers
      sessionBaseStartOffset = request.startOffset
      currentAudioChunkIdx = 0
      currentAudioFrameOffset = 0
      currentUnplayedOutputSec = 0.0
      currentSeekGeneration = 0L
      activePitch = request.pitch
      activeSpeed = request.rate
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
            else (request.pitch * 0.85f).coerceIn(0.5f, 1.5f)
          VoiceGenderPreference.FEMALE ->
            if (matchedSelectedGenderNative) request.pitch
            else (request.pitch * 1.18f).coerceIn(0.6f, 1.6f)
          VoiceGenderPreference.CUSTOM -> request.pitch
        }

      // CRITICAL: Always synthesize at clean 1.0x speed so SonicTimeStretcher delivers exact
      // linear speeds from 0.5x up to 5.0x without vendor engine clamping or distortion.
      engine.setSpeechRate(1.0f)
      engine.setPitch(calibratedPitch)

      val initialSnapshot =
        buildTimelineSnapshotLocked(
          chunkIndex = 0,
          frameOffset = 0,
          unplayedOutputSec = 0.0,
          speed = request.rate,
        )

      _playbackState.update {
        it.copy(
          status = PlaybackStatus.PREPARING,
          currentCharIndex = request.startOffset,
          totalChars = request.text.length,
          elapsedAudioSecAt1x = initialSnapshot.elapsedAudioSecAt1x,
          totalAudioSecAt1x = initialSnapshot.totalAudioSecAt1x,
          isTotalDurationExact = initialSnapshot.isTotalExact,
          activeWordRange = null,
          errorMessage = null,
        )
      }
    }

    pcmPlayer.startSession(
      sessionId = sessionId,
      chunks = buffers,
      initialSpeed = request.rate,
      maleVoiceRequest =
        if (request.voiceGender == VoiceGenderPreference.MALE) {
          MaleVoiceRequest(
            userPitch = request.pitch,
            factorIfUnmeasured = if (matchedSelectedGenderNative) 1.0f else 0.78f,
          )
        } else {
          null
        },
    )

    val params = Bundle()
    chunks.forEachIndexed { index, chunk ->
      val utteranceId = "$sessionId:$index"
      val outFile = File(pcmCacheDir, "chunk_${sessionId}_${index}.wav")
      chunkFiles[utteranceId] = outFile
      engine.synthesizeToFile(chunk.speakableText, params, outFile, utteranceId)
    }
  }

  private fun clearStaleCacheFiles() {
    chunkFiles.values.forEach { file -> runCatching { file.delete() } }
    chunkFiles.clear()
    chunkAudioFormats.clear()
    runCatching {
      pcmCacheDir.listFiles()?.forEach { file -> file.delete() }
    }
  }

  private fun applyLanguageAndVoiceIfNeeded(
    engine: TextToSpeech,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ) {
    val rawVoices =
      runCatching { engine.voices }
        .getOrNull()
        .orEmpty()
        .filter { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }

    if (
      activeLanguageTag == languageTag &&
        activeVoiceName == voiceName &&
        activeVoiceGender == voiceGender &&
        rawVoices.isNotEmpty()
    ) {
      return
    }

    val voiceInfos =
      rawVoices.map { voice ->
        val locale = voice.locale ?: Locale.getDefault()
        val displayLang =
          locale.getDisplayName(Locale("es")).replaceFirstChar { it.uppercaseChar() }
        VoiceInfo(
          name = voice.name,
          localeTag = locale.toLanguageTag(),
          displayLanguage = displayLang,
          isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
          qualityScore = voice.quality,
          gender = VoiceSelector.classifyGender(voice.name, voice.features.orEmpty()),
        )
      }

    val selection =
      VoiceSelector.selectBestVoice(
        voices = voiceInfos,
        languageTag = languageTag,
        voiceName = voiceName,
        voiceGender = voiceGender,
      )
    val selectedVoice =
      selection.voice?.let { chosen -> rawVoices.firstOrNull { it.name == chosen.name } }

    matchedSelectedGenderNative = selection.matchedRequestedGenderNatively
    if (selectedVoice != null) {
      val voiceChanged =
        activeLanguageTag != languageTag ||
          activeVoiceName != voiceName ||
          activeVoiceGender != voiceGender
      if (voiceChanged) {
        cachedVoiceCpsAt1x = null
      }
      activeLanguageTag = languageTag
      activeVoiceName = voiceName
      activeVoiceGender = voiceGender
      engine.voice = selectedVoice
    } else {
      // Do not cache when voices were unavailable so we re-select once TTS finishes loading voices
      activeLanguageTag = null
      activeVoiceName = null
      activeVoiceGender = null
      engine.language = Locale.forLanguageTag(languageTag)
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
          gender = VoiceSelector.classifyGender(voice.name, voice.features.orEmpty()),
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

  private fun createProgressListener(): UtteranceProgressListener =
    object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {
        // Synthesis started; audio playback begins automatically when PCM arrives.
      }

      override fun onBeginSynthesis(
        utteranceId: String?,
        sampleRateInHz: Int,
        audioFormat: Int,
        channelCount: Int,
      ) {
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        if (utteranceId != null) {
          chunkAudioFormats[utteranceId] = audioFormat
        }
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          val buffer = activeChunkBuffers.getOrNull(chunkIndex) ?: return
          buffer.configureFormat(sampleRateInHz, channelCount, fromCallback = true)
          pcmPlayer.notifyDataAvailable()
        }
      }

      override fun onAudioAvailable(utteranceId: String?, audio: ByteArray?) {
        if (utteranceId == null || audio == null || audio.isEmpty()) return
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        val buffer =
          synchronized(stateLock) {
            if (sessionId != sessionCounter.get()) return
            activeChunkBuffers.getOrNull(chunkIndex) ?: return
          }
        val audioFormat = chunkAudioFormats[utteranceId] ?: AudioFormat.ENCODING_PCM_16BIT
        val shorts = WavParser.decodeToPcm16(audio, 0, audio.size, audioFormat)
        if (shorts.isNotEmpty()) {
          buffer.appendSamples(shorts, markCallback = true)
          pcmPlayer.notifyDataAvailable()
        }
      }

      override fun onDone(utteranceId: String?) {
        if (utteranceId == null) return
        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        val outFile = chunkFiles.remove(utteranceId)
        chunkAudioFormats.remove(utteranceId)

        val buffer =
          synchronized(stateLock) {
            if (sessionId != sessionCounter.get()) {
              outFile?.let { runCatching { it.delete() } }
              return
            }
            activeChunkBuffers.getOrNull(chunkIndex)
          } ?: run {
            outFile?.let { runCatching { it.delete() } }
            return
          }

        if (buffer.streamedViaCallback && buffer.totalFrames() > 0) {
          buffer.markComplete()
          outFile?.let { runCatching { it.delete() } }
        } else if (outFile != null) {
          val parsed = WavParser.parseFile(outFile)
          runCatching { outFile.delete() }
          if (parsed != null) {
            buffer.replaceAllSamples(parsed.sampleRateHz, parsed.channelCount, parsed.samples)
          } else {
            buffer.markComplete()
          }
        } else {
          buffer.markComplete()
        }

        // Recompute real measured speaking pace at 1.0x and exact total duration from real PCM frames
        synchronized(stateLock) {
          if (sessionId == sessionCounter.get()) {
            val entries = buildTimelineEntriesLocked()
            val measuredCps = AudioTimelineCalculator.computeMeasuredCharsPerSecond(entries)
            if (measuredCps != null) {
              cachedVoiceCpsAt1x = measuredCps
            }
            val effectiveCps = currentCpsAt1xLocked()
            val (totalSec, isExact) =
              AudioTimelineCalculator.computeTotalDurationSec(
                chunks = entries,
                baseStartCharOffset = sessionBaseStartOffset,
                charsPerSecondAt1x = effectiveCps,
              )
            _playbackState.update {
              it.copy(
                measuredCharsPerSecondAt1x = measuredCps ?: it.measuredCharsPerSecondAt1x,
                totalAudioSecAt1x = totalSec,
                isTotalDurationExact = isExact,
              )
            }
          }
        }
        pcmPlayer.notifyDataAvailable()
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        handleUtteranceError(utteranceId)
      }

      override fun onError(utteranceId: String?, errorCode: Int) {
        handleUtteranceError(utteranceId)
      }

      private fun handleUtteranceError(utteranceId: String?) {
        if (utteranceId == null) return
        val outFile = chunkFiles.remove(utteranceId)
        chunkAudioFormats.remove(utteranceId)
        outFile?.let { runCatching { it.delete() } }

        val (sessionId, chunkIndex) = parseUtteranceId(utteranceId) ?: return
        synchronized(stateLock) {
          if (sessionId != sessionCounter.get()) return
          val buffer = activeChunkBuffers.getOrNull(chunkIndex)
          if (buffer != null) {
            buffer.markComplete()
            pcmPlayer.notifyDataAvailable()
          }
          if (chunkIndex == 0 && (buffer?.totalFrames() ?: 0) == 0) {
            pcmPlayer.stop()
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
