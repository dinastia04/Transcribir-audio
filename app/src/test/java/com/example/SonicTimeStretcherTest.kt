package com.example

import com.example.data.tts.SonicTimeStretcher
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SonicTimeStretcherTest {

  private fun generateVoiceLikeWave(sampleRate: Int, durationSec: Float): ShortArray {
    val totalFrames = (sampleRate * durationSec).toInt()
    val samples = ShortArray(totalFrames)
    // Composite harmonic wave (~140 Hz fundamental typical of male speech)
    for (i in 0 until totalFrames) {
      val t = i.toDouble() / sampleRate
      val value =
        0.55 * sin(2.0 * PI * 140.0 * t) +
          0.30 * sin(2.0 * PI * 280.0 * t) +
          0.15 * sin(2.0 * PI * 420.0 * t)
      samples[i] = (value * 18000.0).toInt().toShort()
    }
    return samples
  }

  @Test
  fun speedScaling_isMathematicallyFaithfulFromHalfToFiveX() {
    val sampleRate = 22050
    val input = generateVoiceLikeWave(sampleRate = sampleRate, durationSec = 4.0f)
    val targetSpeeds = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 4.0f, 5.0f)

    targetSpeeds.forEach { speed ->
      val sonic = SonicTimeStretcher(sampleRate, channelCount = 1, initialSpeed = speed)
      val output = sonic.processAll(input)
      val actualRatio = input.size.toDouble() / output.size.toDouble()
      val relativeError = abs(actualRatio - speed) / speed
      assertTrue(
        "Expected speed=${speed}x but measured actualRatio=${"%.3f".format(actualRatio)}x (error=${"%.2f".format(relativeError * 100)}%)",
        relativeError <= 0.05,
      )
    }
  }

  @Test
  fun speedScaling_fiveXIsFiveTimesFasterThanOneX() {
    val sampleRate = 22050
    val input = generateVoiceLikeWave(sampleRate = sampleRate, durationSec = 5.0f)

    val out1x = SonicTimeStretcher(sampleRate, 1, initialSpeed = 1.0f).processAll(input)
    val out2x = SonicTimeStretcher(sampleRate, 1, initialSpeed = 2.0f).processAll(input)
    val out3x = SonicTimeStretcher(sampleRate, 1, initialSpeed = 3.0f).processAll(input)
    val out5x = SonicTimeStretcher(sampleRate, 1, initialSpeed = 5.0f).processAll(input)

    assertEquals(1.0, out1x.size.toDouble() / input.size, 0.02)
    assertEquals(2.0, out1x.size.toDouble() / out2x.size, 0.08)
    assertEquals(3.0, out1x.size.toDouble() / out3x.size, 0.12)
    assertEquals(5.0, out1x.size.toDouble() / out5x.size, 0.22)
  }

  @Test
  fun liveSpeedChange_midStreamAdaptsOutputLengthImmediately() {
    val sampleRate = 22050
    val input = generateVoiceLikeWave(sampleRate = sampleRate, durationSec = 4.0f)
    val half = input.size / 2

    val sonic = SonicTimeStretcher(sampleRate, channelCount = 1, initialSpeed = 1.0f)
    sonic.queueInput(input, offset = 0, frameCount = half)
    sonic.setSpeed(4.0f)
    sonic.queueInput(input, offset = half, frameCount = input.size - half)
    sonic.queueEndOfStream()

    // First half (~2.0s) at 1.0x = ~2.0s; second half (~2.0s) at 4.0x = ~0.5s => total ~2.5s
    val expectedFrames = sampleRate * 2.5
    val actualFrames = sonic.getOutputSizeFrames().toDouble()
    val relativeError = abs(actualFrames - expectedFrames) / expectedFrames
    assertTrue(
      "Expected ~$expectedFrames frames after 1x->4x live shift, got $actualFrames",
      relativeError <= 0.08,
    )
  }
}
