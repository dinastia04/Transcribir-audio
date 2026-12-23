package com.example

import com.example.data.tts.AudioTimelineCalculator
import com.example.data.tts.ChunkTimelineEntry
import com.example.data.tts.SeekTarget
import com.example.domain.model.PlaybackState
import com.example.domain.model.SpeechSettings
import com.example.presentation.screens.speak.SpeakUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTimelineCalculatorTest {

  private val sampleRate = 22050

  private fun chunk(
    index: Int,
    startChar: Int,
    endChar: Int,
    durationSecAt1x: Double,
    complete: Boolean = true,
  ): ChunkTimelineEntry =
    ChunkTimelineEntry(
      chunkIndex = index,
      startCharOffset = startChar,
      endCharOffset = endChar,
      totalFrames = (durationSecAt1x * sampleRate).toInt(),
      sampleRateHz = sampleRate,
      isSynthesisComplete = complete,
    )

  @Test
  fun rewind10SecondsAt1xIsExactAcrossChunkBoundaries() {
    // 3 chunks of 20s each (60s total at 1.0x)
    val chunks =
      listOf(
        chunk(0, 0, 200, 20.0),
        chunk(1, 200, 400, 20.0),
        chunk(2, 400, 600, 20.0),
      )

    // Currently at chunk 1, 5.0s in => 25.0s total elapsed
    val target =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 600,
        currentChunkIndex = 1,
        currentFrameInChunk = 5 * sampleRate,
        unplayedOutputSec = 0.0,
        secondsDelta = -10,
        speed = 1.0f,
        charsPerSecondAt1x = 10.0f,
      )

    assertTrue(target is SeekTarget.InMemory)
    val inMem = target as SeekTarget.InMemory
    // Expected: 25.0 - 10.0 = 15.0s => chunk 0 at 15.0s
    assertEquals(0, inMem.chunkIndex)
    assertEquals(15.0, inMem.exactAudioSecAt1x, 0.01)
  }

  @Test
  fun rewindAndForward10SecondsAt2_5xMoveExactly10WallClockSeconds() {
    // Very slow Spanish voice (~10 chars/sec) — previously caused massive overshoot!
    val chunks =
      listOf(
        chunk(0, 0, 300, 30.0),
        chunk(1, 300, 600, 30.0),
        chunk(2, 600, 900, 30.0),
        chunk(3, 900, 1200, 30.0),
      )
    // Total = 120s at 1x => 48s real playback time at 2.5x

    // Currently at 62.5s at 1x => 25.0s playback time at 2.5x (chunk 2 at 2.5s)
    val rewindTarget =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 1200,
        currentChunkIndex = 2,
        currentFrameInChunk = (2.5 * sampleRate).toInt(),
        unplayedOutputSec = 0.0,
        secondsDelta = -10,
        speed = 2.5f,
        charsPerSecondAt1x = 10.0f,
      ) as SeekTarget.InMemory

    // 25.0s - 10.0s = 15.0s playback time => 37.5s at 1x (chunk 1 at 7.5s)
    assertEquals(1, rewindTarget.chunkIndex)
    assertEquals(37.5, rewindTarget.exactAudioSecAt1x, 0.01)
    assertEquals(15.0, rewindTarget.exactAudioSecAt1x / 2.5, 0.01)

    // Now forward +10s from that exact position => back to 25.0s playback time (62.5s at 1x)
    val forwardTarget =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 1200,
        currentChunkIndex = rewindTarget.chunkIndex,
        currentFrameInChunk = rewindTarget.frameOffset,
        unplayedOutputSec = 0.0,
        secondsDelta = 10,
        speed = 2.5f,
        charsPerSecondAt1x = 10.0f,
      ) as SeekTarget.InMemory

    assertEquals(2, forwardTarget.chunkIndex)
    assertEquals(62.5, forwardTarget.exactAudioSecAt1x, 0.01)
    assertEquals(25.0, forwardTarget.exactAudioSecAt1x / 2.5, 0.01)
  }

  @Test
  fun rapidDoubleRewindClampsCleanlyAtZero() {
    val chunks = listOf(chunk(0, 0, 200, 15.0))

    val first =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 200,
        currentChunkIndex = 0,
        currentFrameInChunk = 12 * sampleRate,
        unplayedOutputSec = 0.0,
        secondsDelta = -10,
        speed = 1.0f,
        charsPerSecondAt1x = 13.3f,
      ) as SeekTarget.InMemory
    assertEquals(2.0, first.exactAudioSecAt1x, 0.01)

    val second =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 200,
        currentChunkIndex = first.chunkIndex,
        currentFrameInChunk = first.frameOffset,
        unplayedOutputSec = 0.0,
        secondsDelta = -10,
        speed = 1.0f,
        charsPerSecondAt1x = 13.3f,
      ) as SeekTarget.InMemory
    assertEquals(0, second.chunkIndex)
    assertEquals(0, second.frameOffset)
    assertEquals(0.0, second.exactAudioSecAt1x, 0.001)
  }

  @Test
  fun snapshotSubtractsUnplayedHardwareBufferSeconds() {
    val chunks = listOf(chunk(0, 0, 200, 20.0))

    val snapshot =
      AudioTimelineCalculator.computeSnapshot(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 200,
        currentChunkIndex = 0,
        currentFrameInChunk = 10 * sampleRate,
        unplayedOutputSec = 0.16,
        speed = 2.5f,
        charsPerSecondAt1x = 10.0f,
      )

    // Written = 10.0s at 1x, buffered ahead = 0.16s * 2.5 = 0.40s at 1x => heard = 9.60s
    assertEquals(9.60, snapshot.elapsedAudioSecAt1x, 0.01)
    assertEquals(20.0, snapshot.totalAudioSecAt1x, 0.001)
    assertTrue(snapshot.isTotalExact)
  }

  @Test
  fun seekByFractionUsesRealPcmDurationEvenWithUnevenSpeakingSpeeds() {
    // Chunk 0 has 100 chars taking 30s (e.g., numbers/pauses); chunk 1 has 100 chars taking 10s
    // Total real duration = 40s, so 50% MUST be 20s (inside chunk 0!), NOT chunk 1.
    val chunks =
      listOf(
        chunk(0, 0, 100, 30.0),
        chunk(1, 100, 200, 10.0),
      )

    val target =
      AudioTimelineCalculator.computeSeekByFraction(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 200,
        fraction = 0.5f,
        charsPerSecondAt1x = 13.5f,
      ) as SeekTarget.InMemory

    assertEquals(0, target.chunkIndex)
    assertEquals(20.0, target.exactAudioSecAt1x, 0.01)
    assertEquals(0.5f, target.progressFraction, 0.005f)
  }

  @Test
  fun unsynthesizedFutureChunkFallsBackToMeasuredCpsResynthesis() {
    val chunks =
      listOf(
        chunk(0, 0, 110, 10.0, complete = true),
        chunk(1, 110, 440, 0.0, complete = false),
      )

    val measuredCps = AudioTimelineCalculator.computeMeasuredCharsPerSecond(chunks)!!
    assertEquals(11.0f, measuredCps, 0.01f)

    val target =
      AudioTimelineCalculator.computeSeekBySeconds(
        chunks = chunks,
        baseStartCharOffset = 0,
        totalTextLength = 440,
        currentChunkIndex = 0,
        currentFrameInChunk = 5 * sampleRate,
        unplayedOutputSec = 0.0,
        secondsDelta = 15,
        speed = 1.0f,
        charsPerSecondAt1x = measuredCps,
      )

    assertTrue(target is SeekTarget.Resynthesize)
    val resynth = target as SeekTarget.Resynthesize
    // Target = 20s total => 10s into chunk 1 => ~110 chars into chunk 1 => ~220 chars total
    assertEquals(220, resynth.charOffset)
    assertFalse(chunks.all { it.isSynthesisComplete })
  }

  @Test
  fun speakUiStateDisplaysExactRealTimeSecondsAtSpeed() {
    val text = "a".repeat(500)
    val uiState =
      SpeakUiState(
        text = text,
        settings = SpeechSettings(speechRate = 2.5f),
        playback =
          PlaybackState(
            totalChars = text.length,
            elapsedAudioSecAt1x = 49.99, // ~20.0s playback at 2.5x
            totalAudioSecAt1x = 125.0,   // 50.0s playback at 2.5x
            isTotalDurationExact = true,
          ),
      )

    assertEquals(50, uiState.estimatedTotalSeconds)
    assertEquals(20, uiState.estimatedElapsedSeconds)
  }
}
