package com.example.data.tts

import android.media.AudioFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PcmAudioData(
  val sampleRateHz: Int,
  val channelCount: Int,
  val samples: ShortArray,
)

object WavParser {

  /**
   * Parses a RIFF/WAVE file into 16-bit PCM samples, gracefully skipping non-`data`
   * metadata chunks (such as `LIST`, `JUNK`, or `fact`).
   */
  fun parseFile(file: File): PcmAudioData? {
    if (!file.exists() || file.length() < 44) return null
    return runCatching {
        val bytes = file.readBytes()
        parseBytes(bytes)
      }
      .getOrNull()
  }

  fun parseBytes(bytes: ByteArray): PcmAudioData? {
    if (bytes.size < 44) return null
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    if (readTag(bytes, 0) != "RIFF" || readTag(bytes, 8) != "WAVE") return null

    var sampleRate = 22050
    var channelCount = 1
    var bitsPerSample = 16
    var audioFormatCode = 1 // 1 = PCM, 3 = IEEE float
    var dataOffset = -1
    var dataSize = 0

    var offset = 12
    while (offset + 8 <= bytes.size) {
      val chunkId = readTag(bytes, offset)
      val chunkSize = buf.getInt(offset + 4)
      if (chunkSize < 0) break
      val payloadOffset = offset + 8
      when (chunkId) {
        "fmt " -> {
          if (payloadOffset + 16 <= bytes.size) {
            audioFormatCode = buf.getShort(payloadOffset).toInt() and 0xFFFF
            channelCount = (buf.getShort(payloadOffset + 2).toInt() and 0xFFFF).coerceAtLeast(1)
            sampleRate = buf.getInt(payloadOffset + 4).coerceAtLeast(8000)
            bitsPerSample = buf.getShort(payloadOffset + 14).toInt() and 0xFFFF
          }
        }
        "data" -> {
          dataOffset = payloadOffset
          dataSize = chunkSize.coerceAtMost(bytes.size - payloadOffset)
          break
        }
      }
      // WAV chunks are word-aligned (padded to even byte boundary)
      val paddedSize = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
      offset = payloadOffset + paddedSize
    }

    if (dataOffset < 0 || dataSize <= 0) return null

    val encoding =
      when {
        audioFormatCode == 3 && bitsPerSample == 32 -> AudioFormat.ENCODING_PCM_FLOAT
        bitsPerSample == 8 -> AudioFormat.ENCODING_PCM_8BIT
        else -> AudioFormat.ENCODING_PCM_16BIT
      }
    val shorts = decodeToPcm16(bytes, dataOffset, dataSize, encoding)
    if (shorts.isEmpty()) return null
    return PcmAudioData(
      sampleRateHz = sampleRate,
      channelCount = channelCount,
      samples = shorts,
    )
  }

  /**
   * Decodes PCM bytes from Android TTS (`onAudioAvailable` or WAV `data` chunk)
   * into little-endian 16-bit signed shorts.
   */
  fun decodeToPcm16(
    bytes: ByteArray,
    offset: Int = 0,
    length: Int = bytes.size - offset,
    audioFormat: Int = AudioFormat.ENCODING_PCM_16BIT,
  ): ShortArray {
    if (length <= 0 || offset >= bytes.size) return ShortArray(0)
    val safeLength = length.coerceAtMost(bytes.size - offset)
    return when (audioFormat) {
      AudioFormat.ENCODING_PCM_8BIT -> {
        val out = ShortArray(safeLength)
        for (i in 0 until safeLength) {
          val unsigned = bytes[offset + i].toInt() and 0xFF
          out[i] = ((unsigned - 128) shl 8).toShort()
        }
        out
      }
      AudioFormat.ENCODING_PCM_FLOAT -> {
        val sampleCount = safeLength / 4
        val out = ShortArray(sampleCount)
        val floatBuf =
          ByteBuffer.wrap(bytes, offset, sampleCount * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
        for (i in 0 until sampleCount) {
          val f = floatBuf.get(i).coerceIn(-1.0f, 1.0f)
          out[i] = (f * 32767.0f).toInt().toShort()
        }
        out
      }
      else -> {
        val sampleCount = safeLength / 2
        val out = ShortArray(sampleCount)
        ByteBuffer.wrap(bytes, offset, sampleCount * 2)
          .order(ByteOrder.LITTLE_ENDIAN)
          .asShortBuffer()
          .get(out)
        out
      }
    }
  }

  private fun readTag(bytes: ByteArray, offset: Int): String =
    String(bytes, offset, 4, Charsets.US_ASCII)
}
