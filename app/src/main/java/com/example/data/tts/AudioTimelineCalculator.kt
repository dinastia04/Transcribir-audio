package com.example.data.tts

import kotlin.math.abs

/**
 * Snapshot of a synthesized or synthesizing chunk used for exact timeline math.
 */
data class ChunkTimelineEntry(
  val chunkIndex: Int,
  val startCharOffset: Int,
  val endCharOffset: Int,
  val totalFrames: Int,
  val sampleRateHz: Int,
  val isSynthesisComplete: Boolean,
) {
  val charCount: Int
    get() = (endCharOffset - startCharOffset).coerceAtLeast(0)

  val safeSampleRate: Int
    get() = sampleRateHz.coerceAtLeast(8000)

  val bufferedDurationSec: Double
    get() = totalFrames.toDouble() / safeSampleRate.toDouble()
}

data class TimelineSnapshot(
  val elapsedAudioSecAt1x: Double,
  val totalAudioSecAt1x: Double,
  val isTotalExact: Boolean,
  val currentCharOffset: Int,
  val progressFraction: Float,
)

sealed interface SeekTarget {
  data class InMemory(
    val chunkIndex: Int,
    val frameOffset: Int,
    val exactAudioSecAt1x: Double,
    val charOffset: Int,
    val progressFraction: Float,
  ) : SeekTarget

  data class Resynthesize(
    val charOffset: Int,
    val targetAudioSecAt1x: Double,
    val progressFraction: Float,
  ) : SeekTarget
}

/**
 * Pure-Kotlin calculator mapping between real PCM audio frames, 1.0x audio seconds,
 * wall-clock playback seconds at any speed, and raw character offsets.
 */
object AudioTimelineCalculator {

  const val DEFAULT_CHARS_PER_SECOND_AT_1X = 13.5f

  fun estimateChunkDurationSec(entry: ChunkTimelineEntry, charsPerSecondAt1x: Float): Double {
    val safeCps = charsPerSecondAt1x.coerceIn(4f, 30f).toDouble()
    return when {
      entry.isSynthesisComplete -> entry.bufferedDurationSec
      else -> maxOf(entry.bufferedDurationSec, entry.charCount.toDouble() / safeCps)
    }
  }

  fun computeTotalDurationSec(
    chunks: List<ChunkTimelineEntry>,
    baseStartCharOffset: Int,
    charsPerSecondAt1x: Float,
  ): Pair<Double, Boolean> {
    val safeCps = charsPerSecondAt1x.coerceIn(4f, 30f).toDouble()
    val leadingSec = baseStartCharOffset.coerceAtLeast(0).toDouble() / safeCps
    var total = leadingSec
    for (entry in chunks) {
      total += estimateChunkDurationSec(entry, charsPerSecondAt1x)
    }
    val isExact =
      baseStartCharOffset == 0 && chunks.isNotEmpty() && chunks.all { it.isSynthesisComplete }
    return total to isExact
  }

  fun computeSnapshot(
    chunks: List<ChunkTimelineEntry>,
    baseStartCharOffset: Int,
    totalTextLength: Int,
    currentChunkIndex: Int,
    currentFrameInChunk: Int,
    unplayedOutputSec: Double,
    speed: Float,
    charsPerSecondAt1x: Float,
  ): TimelineSnapshot {
    if (chunks.isEmpty() || totalTextLength <= 0) {
      return TimelineSnapshot(
        elapsedAudioSecAt1x = 0.0,
        totalAudioSecAt1x = 0.0,
        isTotalExact = false,
        currentCharOffset = 0,
        progressFraction = 0f,
      )
    }

    val safeCps = charsPerSecondAt1x.coerceIn(4f, 30f).toDouble()
    val leadingSec = baseStartCharOffset.coerceAtLeast(0).toDouble() / safeCps
    val (totalSec, isExact) = computeTotalDurationSec(chunks, baseStartCharOffset, charsPerSecondAt1x)

    if (currentChunkIndex >= chunks.size) {
      return TimelineSnapshot(
        elapsedAudioSecAt1x = totalSec,
        totalAudioSecAt1x = totalSec,
        isTotalExact = isExact,
        currentCharOffset = totalTextLength,
        progressFraction = 1f,
      )
    }

    val safeChunkIdx = currentChunkIndex.coerceIn(0, chunks.lastIndex)
    var playedBeforeCurrent = leadingSec
    for (i in 0 until safeChunkIdx) {
      playedBeforeCurrent += estimateChunkDurationSec(chunks[i], charsPerSecondAt1x)
    }

    val current = chunks[safeChunkIdx]
    val clampedFrame = currentFrameInChunk.coerceIn(0, current.totalFrames.coerceAtLeast(0))
    val writtenSecInChunk = clampedFrame.toDouble() / current.safeSampleRate.toDouble()
    val bufferedAheadAudioSec =
      unplayedOutputSec.coerceAtLeast(0.0) * speed.coerceIn(0.5f, 5.0f).toDouble()
    val heardSecInChunk = (writtenSecInChunk - bufferedAheadAudioSec).coerceAtLeast(0.0)

    val elapsedSec = (playedBeforeCurrent + heardSecInChunk).coerceIn(0.0, totalSec.coerceAtLeast(0.0))
    val chunkDur = estimateChunkDurationSec(current, charsPerSecondAt1x)
    val fracInChunk = if (chunkDur > 0.0) (heardSecInChunk / chunkDur).coerceIn(0.0, 1.0) else 0.0
    val charOffset =
      (current.startCharOffset + (current.charCount * fracInChunk).toInt())
        .coerceIn(0, totalTextLength)
    val progress =
      if (totalSec > 0.0) (elapsedSec / totalSec).toFloat().coerceIn(0f, 1f) else 0f

    return TimelineSnapshot(
      elapsedAudioSecAt1x = elapsedSec,
      totalAudioSecAt1x = totalSec,
      isTotalExact = isExact,
      currentCharOffset = charOffset,
      progressFraction = progress,
    )
  }

  fun computeSeekBySeconds(
    chunks: List<ChunkTimelineEntry>,
    baseStartCharOffset: Int,
    totalTextLength: Int,
    currentChunkIndex: Int,
    currentFrameInChunk: Int,
    unplayedOutputSec: Double,
    secondsDelta: Int,
    speed: Float,
    charsPerSecondAt1x: Float,
  ): SeekTarget? {
    if (chunks.isEmpty() || totalTextLength <= 0) return null
    val snapshot =
      computeSnapshot(
        chunks = chunks,
        baseStartCharOffset = baseStartCharOffset,
        totalTextLength = totalTextLength,
        currentChunkIndex = currentChunkIndex,
        currentFrameInChunk = currentFrameInChunk,
        unplayedOutputSec = unplayedOutputSec,
        speed = speed,
        charsPerSecondAt1x = charsPerSecondAt1x,
      )
    val safeSpeed = speed.coerceIn(0.5f, 5.0f).toDouble()
    val targetAudioSec = snapshot.elapsedAudioSecAt1x + (secondsDelta.toDouble() * safeSpeed)
    return resolveTargetAudioSec(
      chunks = chunks,
      baseStartCharOffset = baseStartCharOffset,
      totalTextLength = totalTextLength,
      targetAudioSecAt1x = targetAudioSec,
      charsPerSecondAt1x = charsPerSecondAt1x,
    )
  }

  fun computeSeekByFraction(
    chunks: List<ChunkTimelineEntry>,
    baseStartCharOffset: Int,
    totalTextLength: Int,
    fraction: Float,
    charsPerSecondAt1x: Float,
  ): SeekTarget? {
    if (chunks.isEmpty() || totalTextLength <= 0) return null
    val (totalSec, _) = computeTotalDurationSec(chunks, baseStartCharOffset, charsPerSecondAt1x)
    val targetAudioSec = totalSec * fraction.coerceIn(0f, 1f).toDouble()
    return resolveTargetAudioSec(
      chunks = chunks,
      baseStartCharOffset = baseStartCharOffset,
      totalTextLength = totalTextLength,
      targetAudioSecAt1x = targetAudioSec,
      charsPerSecondAt1x = charsPerSecondAt1x,
    )
  }

  private fun resolveTargetAudioSec(
    chunks: List<ChunkTimelineEntry>,
    baseStartCharOffset: Int,
    totalTextLength: Int,
    targetAudioSecAt1x: Double,
    charsPerSecondAt1x: Float,
  ): SeekTarget {
    val safeCps = charsPerSecondAt1x.coerceIn(4f, 30f).toDouble()
    val leadingSec = baseStartCharOffset.coerceAtLeast(0).toDouble() / safeCps
    val (totalSec, _) = computeTotalDurationSec(chunks, baseStartCharOffset, charsPerSecondAt1x)
    val clampedTargetSec = targetAudioSecAt1x.coerceIn(0.0, totalSec.coerceAtLeast(0.0))
    val progress =
      if (totalSec > 0.0) (clampedTargetSec / totalSec).toFloat().coerceIn(0f, 1f) else 0f

    // Target lies before the start of the current mid-text synthesis session
    if (leadingSec > 0.0 && clampedTargetSec < leadingSec) {
      val frac = (clampedTargetSec / leadingSec).coerceIn(0.0, 1.0)
      val charOffset = (baseStartCharOffset * frac).toInt().coerceIn(0, baseStartCharOffset)
      return SeekTarget.Resynthesize(
        charOffset = charOffset,
        targetAudioSecAt1x = clampedTargetSec,
        progressFraction = progress,
      )
    }

    var cursorSec = leadingSec
    for (i in chunks.indices) {
      val entry = chunks[i]
      val chunkDur = estimateChunkDurationSec(entry, charsPerSecondAt1x)
      val chunkEndSec = cursorSec + chunkDur
      val isLast = i == chunks.lastIndex

      if (clampedTargetSec <= chunkEndSec + 1e-6 || isLast) {
        val secIntoChunk = (clampedTargetSec - cursorSec).coerceAtLeast(0.0)
        val sr = entry.safeSampleRate
        val desiredFrame = (secIntoChunk * sr.toDouble()).toInt().coerceAtLeast(0)

        if (entry.totalFrames > 0 && (desiredFrame < entry.totalFrames || entry.isSynthesisComplete)) {
          val safeFrame = desiredFrame.coerceIn(0, entry.totalFrames - 1)
          val exactSec = cursorSec + (safeFrame.toDouble() / sr.toDouble())
          val fracInChunk =
            if (entry.totalFrames > 1) safeFrame.toDouble() / entry.totalFrames.toDouble() else 0.0
          val charOffset =
            (entry.startCharOffset + (entry.charCount * fracInChunk).toInt())
              .coerceIn(0, totalTextLength)
          val exactProgress =
            if (totalSec > 0.0) (exactSec / totalSec).toFloat().coerceIn(0f, 1f) else 0f
          return SeekTarget.InMemory(
            chunkIndex = entry.chunkIndex,
            frameOffset = safeFrame,
            exactAudioSecAt1x = exactSec,
            charOffset = charOffset,
            progressFraction = exactProgress,
          )
        } else {
          // If this chunk is complete with 0 frames (empty/failed chunk), advance to next available chunk
          if (entry.isSynthesisComplete && i < chunks.lastIndex && chunks[i + 1].totalFrames > 0) {
            val next = chunks[i + 1]
            val charOffset = next.startCharOffset.coerceIn(0, totalTextLength)
            return SeekTarget.InMemory(
              chunkIndex = next.chunkIndex,
              frameOffset = 0,
              exactAudioSecAt1x = chunkEndSec,
              charOffset = charOffset,
              progressFraction = progress,
            )
          }
          val fracInChunk = if (chunkDur > 0.0) (secIntoChunk / chunkDur).coerceIn(0.0, 1.0) else 0.0
          val charOffset =
            (entry.startCharOffset + (entry.charCount * fracInChunk).toInt())
              .coerceIn(0, totalTextLength)
          return SeekTarget.Resynthesize(
            charOffset = charOffset,
            targetAudioSecAt1x = clampedTargetSec,
            progressFraction = progress,
          )
        }
      }
      cursorSec = chunkEndSec
    }

    return SeekTarget.Resynthesize(
      charOffset = 0,
      targetAudioSecAt1x = 0.0,
      progressFraction = 0f,
    )
  }

  /**
   * Computes a robust voice speaking pace (chars per second at 1.0x) from completed chunks.
   */
  fun computeMeasuredCharsPerSecond(chunks: List<ChunkTimelineEntry>): Float? {
    var totalChars = 0.0
    var totalSec = 0.0
    for (entry in chunks) {
      if (!entry.isSynthesisComplete || entry.totalFrames <= 0) continue
      val dur = entry.bufferedDurationSec
      if (dur < 0.25 || entry.charCount < 4) continue
      totalChars += entry.charCount.toDouble()
      totalSec += dur
    }
    if (totalSec < 0.35 || totalChars < 6.0) return null
    val raw = totalChars / totalSec
    return if (raw.isFinite() && abs(raw) > 0.0) {
      raw.toFloat().coerceIn(4f, 30f)
    } else {
      null
    }
  }
}
