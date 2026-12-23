package com.example

import com.example.data.tts.VoiceSelector
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.model.VoiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSelectorTest {

  private fun voice(
    name: String,
    localeTag: String,
    isNetwork: Boolean = false,
    quality: Int = 400,
    features: Set<String> = emptySet(),
  ): VoiceInfo =
    VoiceInfo(
      name = name,
      localeTag = localeTag,
      displayLanguage = localeTag,
      isNetworkConnectionRequired = isNetwork,
      qualityScore = quality,
      gender = VoiceSelector.classifyGender(name, features),
    )

  @Test
  fun classifiesSamsungSmtMaleAndFemaleVoices() {
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("com.samsung.SMT.lang_es_es_m00"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("com.samsung.SMT.lang_es_us_f00"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("spa-ESP-m00"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("spa-USA-f00"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es_mx_m01"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es_es_f01"))
  }

  @Test
  fun classifiesGoogleSpanishMaleAndFemaleVoices() {
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-es-x-eea-local"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-es-x-eec-local"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-es-x-eee-local"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-es-x-eed-local"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-es-x-eef-local"))

    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-us-x-sfb-local"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-us-x-esc-local"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-us-x-esd-local"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-us-x-esf-local"))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-us-x-esg-local"))
  }

  @Test
  fun classifiesExplicitFeatureAndHashTags() {
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("custom_voice", setOf("gender=female")))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("custom_voice", setOf("gender=male")))
    assertEquals(VoiceGender.MALE, VoiceSelector.classifyGender("es-es-voice#male_1"))
    assertEquals(VoiceGender.FEMALE, VoiceSelector.classifyGender("es-es-voice#female_2"))
  }

  @Test
  fun crossLocaleFallbackSelectsOfflineSpanishMaleWhenExactLocaleOnlyHasFemale() {
    val voices =
      listOf(
        voice("es-es-x-eea-local", "es-ES", quality = 500),
        voice("es-es-x-eec-local", "es-ES", quality = 450),
        voice("es-us-x-esd-local", "es-US", quality = 400),
      )

    val result =
      VoiceSelector.selectBestVoice(
        voices = voices,
        languageTag = "es-ES",
        voiceName = null,
        voiceGender = VoiceGenderPreference.MALE,
      )

    assertNotNull(result.voice)
    assertEquals("es-us-x-esd-local", result.voice?.name)
    assertTrue(result.matchedRequestedGenderNatively)
  }

  @Test
  fun prefersOfflineMatchInExactLocaleOverOtherLocaleAndNetwork() {
    val voices =
      listOf(
        voice("es-es-x-eed-network", "es-ES", isNetwork = true, quality = 500),
        voice("es-us-x-esd-local", "es-US", isNetwork = false, quality = 500),
        voice("es-es-x-eef-local", "es-ES", isNetwork = false, quality = 400),
      )

    val result =
      VoiceSelector.selectBestVoice(
        voices = voices,
        languageTag = "es-ES",
        voiceName = null,
        voiceGender = VoiceGenderPreference.MALE,
      )

    assertEquals("es-es-x-eef-local", result.voice?.name)
    assertTrue(result.matchedRequestedGenderNatively)
  }

  @Test
  fun switchingBetweenMaleAndFemaleSelectsDistinctVoices() {
    val voices =
      listOf(
        voice("com.samsung.SMT.lang_es_es_f00", "es-ES"),
        voice("com.samsung.SMT.lang_es_es_m00", "es-ES"),
      )

    val maleResult =
      VoiceSelector.selectBestVoice(voices, "es-ES", null, VoiceGenderPreference.MALE)
    val femaleResult =
      VoiceSelector.selectBestVoice(voices, "es-ES", null, VoiceGenderPreference.FEMALE)

    assertEquals("com.samsung.SMT.lang_es_es_m00", maleResult.voice?.name)
    assertEquals("com.samsung.SMT.lang_es_es_f00", femaleResult.voice?.name)
    assertTrue(maleResult.matchedRequestedGenderNatively)
    assertTrue(femaleResult.matchedRequestedGenderNatively)
    assertNotEquals(maleResult.voice?.name, femaleResult.voice?.name)
  }

  @Test
  fun femaleOnlyDeviceSignalsPitchAdaptationFallbackForMaleRequest() {
    val voices = listOf(voice("es-es-x-eea-local", "es-ES"))

    val result =
      VoiceSelector.selectBestVoice(
        voices = voices,
        languageTag = "es-ES",
        voiceName = null,
        voiceGender = VoiceGenderPreference.MALE,
      )

    assertEquals("es-es-x-eea-local", result.voice?.name)
    assertFalse(result.matchedRequestedGenderNatively)
  }
}
