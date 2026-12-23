package com.example

import com.example.data.tts.MaleVoiceShaper
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaleVoiceShaperTest {

  private fun tone(hz: Int, sampleRate: Int = 24000): ShortArray =
    ShortArray(sampleRate) { (8000 * sin(2 * PI * hz * it / sampleRate)).toInt().toShort() }

  @Test
  fun `estimates the pitch of a tone`() {
    val pitch = MaleVoiceShaper.estimatePitchHz(tone(210), 24000, 1)!!
    assertEquals(210f, pitch, 6f)
  }

  @Test
  fun `silence has no pitch`() {
    assertNull(MaleVoiceShaper.estimatePitchHz(ShortArray(24000), 24000, 1))
  }

  @Test
  fun `only high voices are lowered`() {
    assertEquals(1.0f, MaleVoiceShaper.factorFor(120f), 0.001f)
    assertTrue(MaleVoiceShaper.factorFor(210f) < 0.75f)
  }
}
