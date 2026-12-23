package com.example.data.tts

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure-Kotlin implementation of the Sonic (PICOLA/WSOLA) time-stretching algorithm.
 *
 * Unlike Android's vendor TextToSpeech.setSpeechRate() — which compresses and clamps
 * speeds above ~2.0x–2.5x — Sonic modifies PCM playback speed linearly from 0.5x up
 * to 5.0x+ while preserving voice pitch and allowing instantaneous live speed changes.
 */
class SonicTimeStretcher(
  private val inputSampleRateHz: Int,
  private val channelCount: Int,
  initialSpeed: Float = 1.0f,
  initialPitch: Float = 1.0f,
) {
  private val minPeriod: Int = (inputSampleRateHz / MAXIMUM_PITCH).coerceAtLeast(1)
  private val maxPeriod: Int = (inputSampleRateHz / MINIMUM_PITCH).coerceAtLeast(minPeriod + 1)
  private val maxRequiredFrameCount: Int = maxPeriod * 2
  private val downSampleBuffer = ShortArray(maxRequiredFrameCount)

  private var speed: Float = initialSpeed.coerceIn(0.25f, 8.0f)
  private var pitch: Float = initialPitch.coerceIn(0.5f, 2.0f)

  private var inputBuffer = ShortArray(maxRequiredFrameCount * channelCount)
  private var inputFrameCount: Int = 0

  private var outputBuffer = ShortArray(maxRequiredFrameCount * channelCount * 2)
  private var outputFrameCount: Int = 0

  private var pitchBuffer = ShortArray(maxRequiredFrameCount * channelCount)
  private var pitchFrameCount: Int = 0
  private var oldRatePosition: Int = 0
  private var newRatePosition: Int = 0

  private var remainingInputToCopyFrameCount: Int = 0
  private var prevPeriod: Int = 0
  private var prevMinDiff: Int = 0
  private var minDiff: Int = 0
  private var maxDiff: Int = 0

  /** Accumulates fractional frame error so long-run speed ratio stays exact even at 5.0x. */
  private var speedSkipRemainder: Double = 0.0

  fun setSpeed(newSpeed: Float) {
    val clamped = newSpeed.coerceIn(0.25f, 8.0f)
    if (abs(clamped - speed) > 0.001f) {
      speed = clamped
      speedSkipRemainder = 0.0
    }
  }

  fun setPitch(newPitch: Float) {
    pitch = newPitch.coerceIn(0.5f, 2.0f)
  }

  fun reset() {
    inputFrameCount = 0
    outputFrameCount = 0
    pitchFrameCount = 0
    oldRatePosition = 0
    newRatePosition = 0
    remainingInputToCopyFrameCount = 0
    prevPeriod = 0
    prevMinDiff = 0
    minDiff = 0
    maxDiff = 0
    speedSkipRemainder = 0.0
  }

  fun queueInput(samples: ShortArray, offset: Int = 0, frameCount: Int) {
    if (frameCount <= 0) return
    inputBuffer = ensureSpaceForAdditionalFrames(inputBuffer, inputFrameCount, frameCount)
    System.arraycopy(
      samples,
      offset * channelCount,
      inputBuffer,
      inputFrameCount * channelCount,
      frameCount * channelCount,
    )
    inputFrameCount += frameCount
    processStreamInput()
  }

  fun queueEndOfStream() {
    val remainingFrameCount = inputFrameCount
    val s = speed / pitch
    val expectedOutputFrames =
      outputFrameCount + ((remainingFrameCount / s + pitchFrameCount) / pitch + 0.5f).toInt()

    inputBuffer =
      ensureSpaceForAdditionalFrames(
        inputBuffer,
        inputFrameCount,
        remainingFrameCount + 2 * maxRequiredFrameCount,
      )
    for (i in 0 until 2 * maxRequiredFrameCount * channelCount) {
      inputBuffer[remainingFrameCount * channelCount + i] = 0
    }
    inputFrameCount += 2 * maxRequiredFrameCount
    processStreamInput()
    if (outputFrameCount > expectedOutputFrames) {
      outputFrameCount = expectedOutputFrames
    }
    inputFrameCount = 0
    remainingInputToCopyFrameCount = 0
    pitchFrameCount = 0
  }

  fun getOutputSizeFrames(): Int = outputFrameCount

  fun getOutput(destination: ShortArray, maxFrames: Int): Int {
    val framesToRead = min(outputFrameCount, maxFrames)
    if (framesToRead <= 0) return 0
    System.arraycopy(outputBuffer, 0, destination, 0, framesToRead * channelCount)
    outputFrameCount -= framesToRead
    if (outputFrameCount > 0) {
      System.arraycopy(
        outputBuffer,
        framesToRead * channelCount,
        outputBuffer,
        0,
        outputFrameCount * channelCount,
      )
    }
    return framesToRead
  }

  /** Convenience helper for tests and one-shot processing of a complete PCM array. */
  fun processAll(samples: ShortArray): ShortArray {
    val frameCount = samples.size / channelCount
    queueInput(samples, 0, frameCount)
    queueEndOfStream()
    val out = ShortArray(outputFrameCount * channelCount)
    getOutput(out, outputFrameCount)
    return out
  }

  private fun ensureSpaceForAdditionalFrames(
    buffer: ShortArray,
    frameCount: Int,
    additionalFrames: Int,
  ): ShortArray {
    val currentCapacityFrames = buffer.size / channelCount
    return if (frameCount + additionalFrames <= currentCapacityFrames) {
      buffer
    } else {
      val newCapacityFrames = currentCapacityFrames * 3 / 2 + additionalFrames
      buffer.copyOf(newCapacityFrames * channelCount)
    }
  }

  private fun removeProcessedInputFrames(positionFrames: Int) {
    val remainingFrames = inputFrameCount - positionFrames
    if (remainingFrames > 0) {
      System.arraycopy(
        inputBuffer,
        positionFrames * channelCount,
        inputBuffer,
        0,
        remainingFrames * channelCount,
      )
    }
    inputFrameCount = remainingFrames
  }

  private fun copyToOutput(samples: ShortArray, positionFrames: Int, frameCount: Int) {
    outputBuffer = ensureSpaceForAdditionalFrames(outputBuffer, outputFrameCount, frameCount)
    System.arraycopy(
      samples,
      positionFrames * channelCount,
      outputBuffer,
      outputFrameCount * channelCount,
      frameCount * channelCount,
    )
    outputFrameCount += frameCount
  }

  private fun copyInputToOutput(positionFrames: Int): Int {
    val frameCount = min(maxRequiredFrameCount, remainingInputToCopyFrameCount)
    copyToOutput(inputBuffer, positionFrames, frameCount)
    remainingInputToCopyFrameCount -= frameCount
    return frameCount
  }

  private fun downSampleInput(samples: ShortArray, position: Int, skip: Int) {
    val frameCount = maxRequiredFrameCount / skip
    val samplesPerValue = channelCount * skip
    val offset = position * channelCount
    for (i in 0 until frameCount) {
      var value = 0
      for (j in 0 until samplesPerValue) {
        value += samples[offset + i * samplesPerValue + j]
      }
      downSampleBuffer[i] = (value / samplesPerValue).toShort()
    }
  }

  private fun findPitchPeriodInRange(
    samples: ShortArray,
    position: Int,
    minPeriod: Int,
    maxPeriod: Int,
  ): Int {
    var bestPeriod = 0
    var worstPeriod = 255
    var minDiffLocal = 1
    var maxDiffLocal = 0
    val startOffset = position * channelCount
    for (period in minPeriod..maxPeriod) {
      var diff = 0
      for (i in 0 until period) {
        val sVal = samples[startOffset + i]
        val pVal = samples[startOffset + period + i]
        diff += abs(sVal - pVal)
      }
      // Compare diff / period < minDiff / bestPeriod using cross-multiplication
      if (diff * bestPeriod < minDiffLocal * period) {
        minDiffLocal = diff
        bestPeriod = period
      }
      if (diff * worstPeriod > maxDiffLocal * period) {
        maxDiffLocal = diff
        worstPeriod = period
      }
    }
    minDiff = minDiffLocal / bestPeriod.coerceAtLeast(1)
    maxDiff = maxDiffLocal / worstPeriod.coerceAtLeast(1)
    return bestPeriod
  }

  private fun previousPeriodBetter(minDiff: Int, maxDiff: Int): Boolean {
    if (minDiff == 0 || prevPeriod == 0) return false
    if (maxDiff > minDiff * 3) return false
    if (minDiff * 2 <= prevMinDiff * 3) return false
    return true
  }

  private fun findPitchPeriod(samples: ShortArray, position: Int): Int {
    val skip =
      if (inputSampleRateHz > AMDF_FREQUENCY) {
        inputSampleRateHz / AMDF_FREQUENCY
      } else {
        1
      }
    val period: Int
    if (channelCount == 1 && skip == 1) {
      period = findPitchPeriodInRange(samples, position, minPeriod, maxPeriod)
    } else {
      downSampleInput(samples, position, skip)
      val downSampledPeriod =
        findPitchPeriodInRange(downSampleBuffer, 0, minPeriod / skip, maxPeriod / skip)
      if (skip != 1) {
        val refinedMin = (downSampledPeriod * skip - skip * 4).coerceAtLeast(minPeriod)
        val refinedMax = (downSampledPeriod * skip + skip * 4).coerceAtMost(maxPeriod)
        period =
          if (channelCount == 1) {
            findPitchPeriodInRange(samples, position, refinedMin, refinedMax)
          } else {
            downSampleInput(samples, position, 1)
            findPitchPeriodInRange(downSampleBuffer, 0, refinedMin, refinedMax)
          }
      } else {
        period = downSampledPeriod
      }
    }
    val retPeriod = if (previousPeriodBetter(minDiff, maxDiff)) prevPeriod else period
    prevMinDiff = minDiff
    prevPeriod = period
    return retPeriod
  }

  private fun overlapAdd(
    frameCount: Int,
    out: ShortArray,
    outPosition: Int,
    rampDown: ShortArray,
    rampDownPosition: Int,
    rampUp: ShortArray,
    rampUpPosition: Int,
  ) {
    for (i in 0 until channelCount) {
      var o = outPosition * channelCount + i
      var u = rampUpPosition * channelCount + i
      var d = rampDownPosition * channelCount + i
      for (t in 0 until frameCount) {
        out[o] = ((rampDown[d] * (frameCount - t) + rampUp[u] * t) / frameCount).toShort()
        o += channelCount
        d += channelCount
        u += channelCount
      }
    }
  }

  private fun skipPitchPeriod(
    samples: ShortArray,
    position: Int,
    currentSpeed: Float,
    period: Int,
  ): Int {
    val newFrameCount: Int
    if (currentSpeed >= 2.0f) {
      // Exact fractional accumulator prevents rounding bias at high speeds like 3x–5x
      val exactNewFrames = period.toDouble() / (currentSpeed - 1.0) + speedSkipRemainder
      val rounded = exactNewFrames.toInt().coerceAtLeast(1)
      speedSkipRemainder = exactNewFrames - rounded
      newFrameCount = rounded
    } else {
      newFrameCount = period
      val exactCopy = period.toDouble() * (2.0 - currentSpeed) / (currentSpeed - 1.0) + speedSkipRemainder
      val roundedCopy = exactCopy.toInt().coerceAtLeast(0)
      speedSkipRemainder = exactCopy - roundedCopy
      remainingInputToCopyFrameCount = roundedCopy
    }
    outputBuffer = ensureSpaceForAdditionalFrames(outputBuffer, outputFrameCount, newFrameCount)
    val overlapFrames = min(newFrameCount, period)
    overlapAdd(
      frameCount = overlapFrames,
      out = outputBuffer,
      outPosition = outputFrameCount,
      rampDown = samples,
      rampDownPosition = position,
      rampUp = samples,
      rampUpPosition = position + period,
    )
    if (newFrameCount > overlapFrames) {
      val extra = newFrameCount - overlapFrames
      System.arraycopy(
        samples,
        (position + period + overlapFrames) * channelCount,
        outputBuffer,
        (outputFrameCount + overlapFrames) * channelCount,
        extra * channelCount,
      )
    }
    outputFrameCount += newFrameCount
    return newFrameCount
  }

  private fun insertPitchPeriod(
    samples: ShortArray,
    position: Int,
    currentSpeed: Float,
    period: Int,
  ): Int {
    val newFrameCount: Int
    if (currentSpeed < 0.5f) {
      val exactNewFrames = period.toDouble() * currentSpeed / (1.0 - currentSpeed) + speedSkipRemainder
      val rounded = exactNewFrames.toInt().coerceAtLeast(1)
      speedSkipRemainder = exactNewFrames - rounded
      newFrameCount = rounded
    } else {
      newFrameCount = period
      val exactCopy =
        period.toDouble() * (2.0 * currentSpeed - 1.0) / (1.0 - currentSpeed) + speedSkipRemainder
      val roundedCopy = exactCopy.toInt().coerceAtLeast(0)
      speedSkipRemainder = exactCopy - roundedCopy
      remainingInputToCopyFrameCount = roundedCopy
    }
    outputBuffer =
      ensureSpaceForAdditionalFrames(outputBuffer, outputFrameCount, period + newFrameCount)
    System.arraycopy(
      samples,
      position * channelCount,
      outputBuffer,
      outputFrameCount * channelCount,
      period * channelCount,
    )
    overlapAdd(
      frameCount = newFrameCount,
      out = outputBuffer,
      outPosition = outputFrameCount + period,
      rampDown = samples,
      rampDownPosition = position + period,
      rampUp = samples,
      rampUpPosition = position,
    )
    outputFrameCount += period + newFrameCount
    return newFrameCount
  }

  private fun changeSpeed(currentSpeed: Float) {
    if (inputFrameCount < maxRequiredFrameCount) {
      return
    }
    val frameCount = inputFrameCount
    var positionFrames = 0
    do {
      if (remainingInputToCopyFrameCount > 0) {
        positionFrames += copyInputToOutput(positionFrames)
      } else {
        val period = findPitchPeriod(inputBuffer, positionFrames)
        positionFrames +=
          if (currentSpeed > 1.0) {
            period + skipPitchPeriod(inputBuffer, positionFrames, currentSpeed, period)
          } else {
            insertPitchPeriod(inputBuffer, positionFrames, currentSpeed, period)
          }
      }
    } while (positionFrames + maxRequiredFrameCount <= frameCount)
    removeProcessedInputFrames(positionFrames)
  }

  private fun moveNewSamplesToPitchBuffer(originalOutputFrameCount: Int) {
    val frameCount = outputFrameCount - originalOutputFrameCount
    pitchBuffer = ensureSpaceForAdditionalFrames(pitchBuffer, pitchFrameCount, frameCount)
    System.arraycopy(
      outputBuffer,
      originalOutputFrameCount * channelCount,
      pitchBuffer,
      pitchFrameCount * channelCount,
      frameCount * channelCount,
    )
    outputFrameCount = originalOutputFrameCount
    pitchFrameCount += frameCount
  }

  private fun removePitchFrames(frameCount: Int) {
    if (frameCount <= 0) return
    val remaining = pitchFrameCount - frameCount
    if (remaining > 0) {
      System.arraycopy(
        pitchBuffer,
        frameCount * channelCount,
        pitchBuffer,
        0,
        remaining * channelCount,
      )
    }
    pitchFrameCount = remaining
  }

  private fun interpolate(
    inBuf: ShortArray,
    inPosition: Int,
    oldSampleRate: Int,
    newSampleRate: Int,
  ): Short {
    val left = inBuf[inPosition]
    val right = inBuf[inPosition + channelCount]
    val position = newRatePosition * oldSampleRate
    val leftPosition = oldRatePosition * newSampleRate
    val rightPosition = (oldRatePosition + 1) * newSampleRate
    val ratio = rightPosition - position
    val width = rightPosition - leftPosition
    return ((ratio * left + (width - ratio) * right) / width).toShort()
  }

  private fun adjustRate(rate: Float, originalOutputFrameCount: Int) {
    if (outputFrameCount == originalOutputFrameCount) return
    var newSampleRate = (inputSampleRateHz / rate).toInt().coerceAtLeast(1)
    var oldSampleRate = inputSampleRateHz
    while (newSampleRate > (1 shl 14) || oldSampleRate > (1 shl 14)) {
      newSampleRate /= 2
      oldSampleRate /= 2
    }
    moveNewSamplesToPitchBuffer(originalOutputFrameCount)
    for (position in 0 until pitchFrameCount - 1) {
      while ((oldRatePosition + 1) * newSampleRate > newRatePosition * oldSampleRate) {
        outputBuffer = ensureSpaceForAdditionalFrames(outputBuffer, outputFrameCount, 1)
        for (i in 0 until channelCount) {
          outputBuffer[outputFrameCount * channelCount + i] =
            interpolate(pitchBuffer, position * channelCount + i, oldSampleRate, newSampleRate)
        }
        newRatePosition++
        outputFrameCount++
      }
      oldRatePosition++
      if (oldRatePosition == oldSampleRate) {
        oldRatePosition = 0
        newRatePosition = 0
      }
    }
    removePitchFrames(pitchFrameCount - 1)
  }

  private fun processStreamInput() {
    val originalOutputFrameCount = outputFrameCount
    val s = speed / pitch
    if (s > 1.00001f || s < 0.99999f) {
      changeSpeed(s)
    } else {
      copyToOutput(inputBuffer, 0, inputFrameCount)
      inputFrameCount = 0
    }
    if (abs(pitch - 1.0f) > 0.00001f) {
      adjustRate(pitch, originalOutputFrameCount)
    }
  }

  companion object {
    private const val MINIMUM_PITCH = 65
    private const val MAXIMUM_PITCH = 400
    private const val AMDF_FREQUENCY = 4000

    fun pcmBytesToShorts(bytes: ByteArray, length: Int = bytes.size): ShortArray {
      val sampleCount = length / 2
      val out = ShortArray(sampleCount)
      ByteBuffer.wrap(bytes, 0, sampleCount * 2)
        .order(ByteOrder.LITTLE_ENDIAN)
        .asShortBuffer()
        .get(out)
      return out
    }
  }
}
