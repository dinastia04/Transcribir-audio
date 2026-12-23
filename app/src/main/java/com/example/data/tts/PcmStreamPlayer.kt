package com.example.data.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * Thread-safe chunked PCM buffer for a single synthesized TTS sentence/chunk.
 * Allows concurrent streaming append from `UtteranceProgressListener.onAudioAvailable`
 * and sequential frame reading from the audio playback thread.
 */
class ChunkPcmBuffer(
  val chunkIndex: Int,
  val startCharOffset: Int,
  val endCharOffset: Int,
) {
  private val lock = Object()

  @Volatile var sampleRateHz: Int = 22050
    private set

  @Volatile var channelCount: Int = 1
    private set

  @Volatile var streamedViaCallback: Boolean = false
    private set

  @Volatile var isSynthesisComplete: Boolean = false
    private set

  private var data = ShortArray(0)
  private var sampleCount: Int = 0

  fun configureFormat(sampleRateHz: Int, channelCount: Int, fromCallback: Boolean) {
    synchronized(lock) {
      this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
      this.channelCount = channelCount.coerceIn(1, 2)
      if (fromCallback) {
        this.streamedViaCallback = true
      }
      lock.notifyAll()
    }
  }

  fun appendSamples(newSamples: ShortArray, markCallback: Boolean = true) {
    if (newSamples.isEmpty()) return
    synchronized(lock) {
      if (markCallback) {
        streamedViaCallback = true
      }
      val required = sampleCount + newSamples.size
      if (required > data.size) {
        val nextCap = maxOf(required, data.size * 2, 16384)
        data = data.copyOf(nextCap)
      }
      System.arraycopy(newSamples, 0, data, sampleCount, newSamples.size)
      sampleCount = required
      lock.notifyAll()
    }
  }

  fun replaceAllSamples(sampleRateHz: Int, channelCount: Int, allSamples: ShortArray) {
    synchronized(lock) {
      this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
      this.channelCount = channelCount.coerceIn(1, 2)
      this.data = allSamples
      this.sampleCount = allSamples.size
      this.isSynthesisComplete = true
      lock.notifyAll()
    }
  }

  fun markComplete() {
    synchronized(lock) {
      isSynthesisComplete = true
      lock.notifyAll()
    }
  }

  fun totalFrames(): Int = synchronized(lock) { sampleCount / channelCount.coerceAtLeast(1) }

  fun readFrames(startFrame: Int, destination: ShortArray, maxFrames: Int): Int {
    synchronized(lock) {
      val channels = channelCount.coerceAtLeast(1)
      val total = sampleCount / channels
      val available = total - startFrame
      if (available <= 0) return 0
      val count = min(available, maxFrames)
      System.arraycopy(data, startFrame * channels, destination, 0, count * channels)
      return count
    }
  }
}

interface PcmPlaybackCallbacks {
  fun onPlaybackStarted(chunkIndex: Int, charOffset: Int, seekGeneration: Long)
  fun onProgress(
    chunkIndex: Int,
    inputFrame: Int,
    unplayedOutputSec: Double,
    speed: Float,
    seekGeneration: Long,
  )
  fun onCompleted(sessionId: Long)
  fun onError(message: String)
}

/** Asks the player to make sure the audio sounds male. */
data class MaleVoiceRequest(
  val userPitch: Float,
  val factorIfUnmeasured: Float,
)

/**
 * Plays queued [ChunkPcmBuffer]s through an [AudioTrack] driven by [SonicTimeStretcher].
 * Supports exact linear speed changes (0.5x–5.0x) live without restarting synthesis.
 */
class PcmStreamPlayer(
  private val callbacks: PcmPlaybackCallbacks,
) {
  private val sessionLock = Any()
  private val wakeupLock = Object()
  private val activeSessionId = AtomicLong(0L)
  private val isPaused = AtomicBoolean(false)

  private data class SeekCommand(
    val chunkIndex: Int,
    val frameOffset: Int,
    val generation: Long,
  )

  @Volatile private var targetSpeed: Float = 2.5f

  @Volatile private var maleVoice: MaleVoiceRequest? = null
  @Volatile private var currentChunks: List<ChunkPcmBuffer> = emptyList()
  @Volatile private var startChunkIndex: Int = 0
  @Volatile private var startFrameOffset: Int = 0
  @Volatile private var currentChunkIndex: Int = 0
  @Volatile private var currentFrameOffset: Int = 0
  @Volatile private var currentSeekGeneration: Long = 0L
  @Volatile private var lastUnplayedOutputSec: Double = 0.0
  @Volatile private var pendingSeek: SeekCommand? = null
  @Volatile private var playbackThread: Thread? = null
  @Volatile private var audioTrack: AudioTrack? = null

  fun startSession(
    sessionId: Long,
    chunks: List<ChunkPcmBuffer>,
    initialSpeed: Float,
    maleVoiceRequest: MaleVoiceRequest? = null,
    initialChunkIndex: Int = 0,
    initialFrameOffset: Int = 0,
  ) {
    stop()
    synchronized(sessionLock) {
      activeSessionId.set(sessionId)
      targetSpeed = initialSpeed.coerceIn(0.5f, 5.0f)
      maleVoice = maleVoiceRequest
      currentChunks = chunks
      startChunkIndex = initialChunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
      startFrameOffset = initialFrameOffset.coerceAtLeast(0)
      currentChunkIndex = startChunkIndex
      currentFrameOffset = startFrameOffset
      currentSeekGeneration = 0L
      lastUnplayedOutputSec = 0.0
      pendingSeek = null
      isPaused.set(false)

      val thread =
        Thread(
          { runPlaybackLoop(sessionId) },
          "TtsSonicAudioThread-$sessionId",
        )
      playbackThread = thread
      thread.start()
    }
  }

  fun notifyDataAvailable() {
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
  }

  fun setSpeedLive(speed: Float) {
    targetSpeed = speed.coerceIn(0.5f, 5.0f)
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
  }

  fun pause() {
    isPaused.set(true)
    runCatching { audioTrack?.pause() }
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
  }

  fun resume() {
    isPaused.set(false)
    runCatching { audioTrack?.play() }
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
  }

  fun getCurrentPosition(): Triple<Int, Int, Double> =
    Triple(currentChunkIndex, currentFrameOffset, lastUnplayedOutputSec)

  /**
   * Performs an instant in-memory seek if [chunkIndex] already has audio buffered.
   * Passing [generation] lets the caller discard stale in-flight progress callbacks.
   */
  fun seekTo(chunkIndex: Int, frameOffset: Int, generation: Long) {
    val safeFrame = frameOffset.coerceAtLeast(0)
    currentSeekGeneration = generation
    currentChunkIndex = chunkIndex
    currentFrameOffset = safeFrame
    lastUnplayedOutputSec = 0.0
    pendingSeek = SeekCommand(chunkIndex, safeFrame, generation)
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
  }

  fun stop() {
    activeSessionId.incrementAndGet()
    isPaused.set(false)
    synchronized(wakeupLock) { wakeupLock.notifyAll() }
    val track = audioTrack
    audioTrack = null
    if (track != null) {
      runCatching {
        track.pause()
        track.flush()
        track.release()
      }
    }
    val thread = playbackThread
    playbackThread = null
    if (thread != null && thread !== Thread.currentThread()) {
      runCatching { thread.join(120) }
    }
  }

  private fun runPlaybackLoop(sessionId: Long) {
    runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

    val chunks = currentChunks
    if (chunks.isEmpty()) {
      callbacks.onCompleted(sessionId)
      return
    }

    var chunkIdx = startChunkIndex
    var frameOffset = startFrameOffset
    var activeSeekGen = 0L
    var activeSampleRate = 0
    var activeChannels = 0
    var maxTrackBufSec = 0.18
    var writtenOutputFrames = 0L
    var headBaseline = 0L
    var track: AudioTrack? = null
    var sonic: SonicTimeStretcher? = null
    val maleRequest = maleVoice
    var voiceFactor: Float? = if (maleRequest == null) 1.0f else null
    var inputBuf = ShortArray(INPUT_CHUNK_FRAMES * 2)
    var outputBuf = ShortArray(OUTPUT_CHUNK_FRAMES * 2)
    var notifiedPlaying = false
    var lastProgressUpdateMs = 0L

    try {
      while (activeSessionId.get() == sessionId && chunkIdx < chunks.size) {
        // Handle pause cleanly with zero CPU spin
        while (isPaused.get() && activeSessionId.get() == sessionId) {
          synchronized(wakeupLock) {
            if (isPaused.get() && activeSessionId.get() == sessionId) {
              wakeupLock.wait(50)
            }
          }
        }
        if (activeSessionId.get() != sessionId) break

        // Handle pending instant seeks
        val seekRequest = pendingSeek
        if (seekRequest != null) {
          pendingSeek = null
          chunkIdx = seekRequest.chunkIndex.coerceIn(0, chunks.lastIndex)
          frameOffset = seekRequest.frameOffset.coerceAtLeast(0)
          activeSeekGen = seekRequest.generation
          currentChunkIndex = chunkIdx
          currentFrameOffset = frameOffset
          lastUnplayedOutputSec = 0.0
          writtenOutputFrames = 0L
          lastProgressUpdateMs = 0L
          sonic?.reset()
          track?.let {
            runCatching {
              it.pause()
              it.flush()
              headBaseline = it.playbackHeadPosition.toLong() and 0xFFFFFFFFL
              if (!isPaused.get()) it.play()
            }
          }
        }

        val chunk = chunks[chunkIdx]
        val availableFrames = chunk.totalFrames()

        // Wait until the first small slice of audio (~80ms) arrives for instant start,
        // or until the chunk synthesis finishes.
        if (frameOffset >= availableFrames) {
          if (chunk.isSynthesisComplete) {
            chunkIdx++
            frameOffset = 0
            currentChunkIndex = chunkIdx
            currentFrameOffset = 0
            continue
          }
          synchronized(wakeupLock) {
            if (
              activeSessionId.get() == sessionId &&
                pendingSeek == null &&
                !isPaused.get() &&
                frameOffset >= chunk.totalFrames() &&
                !chunk.isSynthesisComplete
            ) {
              wakeupLock.wait(25)
            }
          }
          continue
        }

        // Wait briefly only at the very start of chunk 0 for smooth initial buffering (~60ms)
        val desiredPrebuffer = (chunk.sampleRateHz * 0.06f).toInt()
        if (
          !notifiedPlaying &&
            !chunk.isSynthesisComplete &&
            (availableFrames - frameOffset) < desiredPrebuffer
        ) {
          synchronized(wakeupLock) {
            if (activeSessionId.get() == sessionId && !chunk.isSynthesisComplete) {
              wakeupLock.wait(15)
            }
          }
          continue
        }

        // Create/recreate AudioTrack + Sonic whenever audio format changes
        val sr = chunk.sampleRateHz
        val ch = chunk.channelCount

        // Male voice: listen to about a second of audio before playing to decide how much to lower it.
        if (voiceFactor == null && maleRequest != null) {
          val wanted = (sr * 1.5f).toInt()
          if (!chunk.isSynthesisComplete && availableFrames - frameOffset < wanted) {
            synchronized(wakeupLock) {
              if (activeSessionId.get() == sessionId && !chunk.isSynthesisComplete) {
                wakeupLock.wait(15)
              }
            }
            continue
          }
          val sample = ShortArray(wanted * ch)
          val read = chunk.readFrames(frameOffset, sample, wanted)
          val measuredHz =
            MaleVoiceShaper.estimatePitchHz(sample.copyOf(read.coerceAtLeast(0) * ch), sr, ch)
          voiceFactor =
            if (measuredHz != null) {
              // Ignore the user's own tone slider so that it keeps working.
              MaleVoiceShaper.factorFor(measuredHz / maleRequest.userPitch)
            } else {
              maleRequest.factorIfUnmeasured
            }
        }
        if (track == null || sonic == null || sr != activeSampleRate || ch != activeChannels) {
          track?.let { oldTrack ->
            runCatching {
              oldTrack.stop()
              oldTrack.release()
            }
          }
          activeSampleRate = sr
          activeChannels = ch
          val channelMask =
            if (ch == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
          val minBufBytes =
            AudioTrack.getMinBufferSize(sr, channelMask, AudioFormat.ENCODING_PCM_16BIT)
              .coerceAtLeast(4096)
          // Compact ~180ms buffer so live speed changes and pause/seek feel immediate
          val targetBufBytes = maxOf(minBufBytes, (sr * ch * 2 * 0.18f).toInt())
          maxTrackBufSec = targetBufBytes.toDouble() / (sr * ch * 2).coerceAtLeast(1)
          val newTrack =
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setSampleRate(sr)
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setChannelMask(channelMask)
                  .build()
              )
              .setBufferSizeInBytes(targetBufBytes)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()
          newTrack.play()
          writtenOutputFrames = 0L
          headBaseline = runCatching { newTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(0L)
          audioTrack = newTrack
          track = newTrack
          sonic = SonicTimeStretcher(sr, ch, initialSpeed = targetSpeed, initialPitch = voiceFactor ?: 1.0f)
          if (inputBuf.size < INPUT_CHUNK_FRAMES * ch) {
            inputBuf = ShortArray(INPUT_CHUNK_FRAMES * ch)
          }
          if (outputBuf.size < OUTPUT_CHUNK_FRAMES * ch) {
            outputBuf = ShortArray(OUTPUT_CHUNK_FRAMES * ch)
          }
        }

        val currentSonic = sonic
        val currentTrack = track
        val speedNow = targetSpeed
        currentSonic.setSpeed(speedNow)

        // Small frame slice (~35–46ms) gives ultra-fast response to live speed slider drags
        val framesRead = chunk.readFrames(frameOffset, inputBuf, INPUT_CHUNK_FRAMES)
        if (framesRead > 0) {
          if (!notifiedPlaying) {
            notifiedPlaying = true
            callbacks.onPlaybackStarted(chunkIdx, chunk.startCharOffset, activeSeekGen)
          }
          currentSonic.queueInput(inputBuf, 0, framesRead)
          frameOffset += framesRead
          currentChunkIndex = chunkIdx
          currentFrameOffset = frameOffset

          val wroteFrames =
            drainSonicToTrack(currentSonic, currentTrack, outputBuf, ch, sessionId)
          writtenOutputFrames += wroteFrames

          val headPos =
            runCatching { currentTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL }
              .getOrDefault(headBaseline)
          val playedFrames = (headPos - headBaseline).coerceAtLeast(0L)
          val unplayedFrames = (writtenOutputFrames - playedFrames).coerceAtLeast(0L)
          val unplayedSec =
            (unplayedFrames.toDouble() / sr.toDouble()).coerceIn(0.0, maxTrackBufSec)
          lastUnplayedOutputSec = unplayedSec

          val nowMs = System.currentTimeMillis()
          if (pendingSeek == null && nowMs - lastProgressUpdateMs >= 35L) {
            lastProgressUpdateMs = nowMs
            callbacks.onProgress(chunkIdx, frameOffset, unplayedSec, speedNow, activeSeekGen)
          }
        }
      }

      // Flush remaining Sonic tail so the final syllables play out cleanly
      if (activeSessionId.get() == sessionId) {
        val finalSonic = sonic
        val finalTrack = track
        if (finalSonic != null && finalTrack != null) {
          finalSonic.queueEndOfStream()
          drainSonicToTrack(finalSonic, finalTrack, outputBuf, activeChannels, sessionId)
          // Brief drain pause so hardware finishes speaking the last buffered frames
          runCatching { Thread.sleep(140L) }
        }
        if (activeSessionId.get() == sessionId) {
          callbacks.onCompleted(sessionId)
        }
      }
    } catch (e: Exception) {
      if (activeSessionId.get() == sessionId) {
        callbacks.onError("Error al reproducir el audio.")
      }
    } finally {
      if (audioTrack === track) {
        audioTrack = null
      }
      runCatching {
        track?.pause()
        track?.flush()
        track?.release()
      }
    }
  }

  private fun drainSonicToTrack(
    sonic: SonicTimeStretcher,
    track: AudioTrack,
    outputBuf: ShortArray,
    channels: Int,
    sessionId: Long,
  ): Long {
    val safeChannels = channels.coerceAtLeast(1)
    val maxFrames = outputBuf.size / safeChannels
    var totalWrittenFrames = 0L
    while (sonic.getOutputSizeFrames() > 0 && activeSessionId.get() == sessionId) {
      if (isPaused.get() || pendingSeek != null) return totalWrittenFrames
      val producedFrames = sonic.getOutput(outputBuf, maxFrames)
      if (producedFrames <= 0) break
      val sampleCount = producedFrames * safeChannels
      var written = 0
      while (written < sampleCount && activeSessionId.get() == sessionId) {
        if (isPaused.get() || pendingSeek != null) return totalWrittenFrames
        val result = track.write(outputBuf, written, sampleCount - written, AudioTrack.WRITE_BLOCKING)
        if (result <= 0) break
        written += result
      }
      totalWrittenFrames += (written / safeChannels)
    }
    return totalWrittenFrames
  }

  companion object {
    // ~960 frames ≈ 43ms at 22050Hz (gives snappy real-time speed updates without overhead)
    private const val INPUT_CHUNK_FRAMES = 960
    private const val OUTPUT_CHUNK_FRAMES = 2048
  }
}
