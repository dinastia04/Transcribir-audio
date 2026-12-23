package com.example.data.tts

/**
 * Guarantees that the "male" option actually sounds male, whatever the installed TTS voice is.
 *
 * Voice names are not a reliable hint of gender, so the synthesized audio itself is measured. If it
 * is still high-pitched, the returned factor is applied as Sonic pitch, which lowers both the pitch
 * and the formants (the vocal tract "size") without changing the duration.
 */
object MaleVoiceShaper {
  private const val MIN_HZ = 70
  private const val MAX_HZ = 350
  private const val HIGH_VOICE_HZ = 165f
  private const val TARGET_HZ = 125f
  private const val MIN_FACTOR = 0.65f
  private const val MAX_FACTOR = 0.85f
  private const val ANALYSIS_RATE_HZ = 8000
  private const val VOICED_CORRELATION = 0.6f
  private const val MIN_VOICED_WINDOWS = 5

  /** Returns 1.0 when a voice at [pitchHz] already sounds male. */
  fun factorFor(pitchHz: Float): Float =
    if (pitchHz <= HIGH_VOICE_HZ) 1.0f
    else (TARGET_HZ / pitchHz).coerceIn(MIN_FACTOR, MAX_FACTOR)

  /** Median fundamental frequency of the voiced parts, or null when there is not enough speech. */
  fun estimatePitchHz(samples: ShortArray, sampleRateHz: Int, channelCount: Int): Float? {
    val channels = channelCount.coerceAtLeast(1)
    val step = (sampleRateHz / ANALYSIS_RATE_HZ).coerceAtLeast(1)
    val rate = sampleRateHz / step
    val mono =
      FloatArray(samples.size / channels / step) { i ->
        var sum = 0f
        for (j in 0 until step) sum += samples[(i * step + j) * channels]
        sum / step
      }

    val window = rate * 40 / 1000
    val minLag = rate / MAX_HZ
    val maxLag = rate / MIN_HZ
    val correlation = FloatArray(maxLag + 1)
    val pitches = ArrayList<Float>()

    var start = 0
    while (start + window + maxLag <= mono.size) {
      var energy = 0f
      for (i in start until start + window) energy += mono[i] * mono[i]
      // Skip silence and very quiet breaths.
      if (energy / window > 250f * 250f) {
        var best = 0f
        for (lag in minLag..maxLag) {
          var cross = 0f
          var lagEnergy = 0f
          for (i in start until start + window) {
            cross += mono[i] * mono[i + lag]
            lagEnergy += mono[i + lag] * mono[i + lag]
          }
          correlation[lag] =
            if (lagEnergy > 0f) cross / kotlin.math.sqrt(energy * lagEnergy) else 0f
          if (correlation[lag] > best) best = correlation[lag]
        }
        if (best >= VOICED_CORRELATION) {
          // First strong peak, not the highest one: avoids reporting half the real pitch.
          var lag = minLag
          while (lag < maxLag && correlation[lag] < best * 0.9f) lag++
          while (lag < maxLag && correlation[lag + 1] > correlation[lag]) lag++
          pitches.add(rate.toFloat() / lag)
        }
      }
      start += window / 2
    }

    if (pitches.size < MIN_VOICED_WINDOWS) return null
    pitches.sort()
    return pitches[pitches.size / 2]
  }
}
