package com.example

import com.example.data.tts.WavParser
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WavParserTest {

  @Test
  fun parseBytes_handlesExtraMetadataChunksBeforeData() {
    val sampleRate = 24000
    val samples = shortArrayOf(0, 1200, -1200, 32000, -32000, 500)
    val dataBytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
      samples.forEach { putShort(it) }
    }.array()
    val junkPayload = byteArrayOf(1, 2, 3, 4, 5) // odd size to test word-alignment padding
    val paddedJunkSize = junkPayload.size + 1

    val totalSize = 12 + (8 + 16) + (8 + paddedJunkSize) + (8 + dataBytes.size)
    val wav = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
      put("RIFF".toByteArray(Charsets.US_ASCII))
      putInt(totalSize - 8)
      put("WAVE".toByteArray(Charsets.US_ASCII))

      put("fmt ".toByteArray(Charsets.US_ASCII))
      putInt(16)
      putShort(1) // PCM
      putShort(1) // Mono
      putInt(sampleRate)
      putInt(sampleRate * 2)
      putShort(2) // block align
      putShort(16) // bits per sample

      put("JUNK".toByteArray(Charsets.US_ASCII))
      putInt(junkPayload.size)
      put(junkPayload)
      put(0) // alignment pad byte

      put("data".toByteArray(Charsets.US_ASCII))
      putInt(dataBytes.size)
      put(dataBytes)
    }.array()

    val parsed = WavParser.parseBytes(wav)
    assertNotNull(parsed)
    assertEquals(sampleRate, parsed!!.sampleRateHz)
    assertEquals(1, parsed.channelCount)
    assertArrayEquals(samples, parsed.samples)
  }
}
