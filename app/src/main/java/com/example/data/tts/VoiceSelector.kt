package com.example.data.tts

import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.model.VoiceInfo
import java.util.Locale

data class VoiceSelectionResult(
  val voice: VoiceInfo?,
  val matchedRequestedGenderNatively: Boolean,
)

/**
 * Classifies Android TTS voice identifiers across Google Speech Services, Samsung SMT,
 * Vocalizer/Nuance, RHVoice, and generic engines, and selects the best matching offline
 * voice for a requested [VoiceGenderPreference] and locale.
 */
object VoiceSelector {

  private val samsungMaleRegex = Regex("(^|[-_./#])m0?\\d{1,2}($|[-_./#])")
  private val samsungFemaleRegex = Regex("(^|[-_./#])f0?\\d{1,2}($|[-_./#])")
  private val maleNumberTagRegex = Regex("#male[_-]?\\d*|\\bmale\\b|\\bmasc")
  private val femaleNumberTagRegex = Regex("#female[_-]?\\d*|\\bfemale\\b|\\bfem\\b")

  private val femaleTokens =
    listOf(
      "female",
      "mujer",
      "woman",
      "monica",
      "paulina",
      "lucia",
      "elena",
      "sofia",
      "laura",
      "carmen",
      "maria",
      "samantha",
      "karen",
      "julia",
      "lisa",
      "conchita",
      "penelope",
      "lupe",
      "mia",
      "camila",
      "valeria",
      "dalia",
      "elvira",
      "paloma",
      // Google TTS Android Spanish & English female speaker IDs
      "-eea-",
      "-eeb-",
      "-eec-",
      "-eee-",
      "-esb-",
      "-esc-",
      "-ese-",
      "-sfb-",
      "-sfg-",
      "-tpc-",
      "-tpf-",
      "-iob-",
      "-iol-",
      "-rjs-",
    )

  private val maleTokens =
    listOf(
      "male",
      "hombre",
      "-man-",
      "_man_",
      "-man",
      "_man",
      "diego",
      "jorge",
      "carlos",
      "pablo",
      "enrique",
      "alonso",
      "mateo",
      "antonio",
      "raul",
      "miguel",
      "david",
      "daniel",
      "sergio",
      "alvaro",
      "andres",
      "fernando",
      "luis",
      "pedro",
      "marcos",
      "alejandro",
      "hector",
      "tomas",
      // Google TTS Android Spanish & English male speaker IDs
      "-eed-",
      "-eef-",
      "-esd-",
      "-esf-",
      "-esg-",
      "-iom-",
      "-tpd-",
      "-tpe-",
      "-pte-",
      "-ptd-",
      "-gbd-",
      "-gbc-",
    )

  // Ensure known Google Spanish male/female IDs are unambiguous
  private val verifiedFemaleIds =
    listOf("-eea-", "-eeb-", "-eec-", "-eee-", "-esb-", "-esc-", "-ese-", "-sfb-", "-tpc-", "-tpf-", "-iob-")
  private val verifiedMaleIds =
    listOf("-eed-", "-eef-", "-esd-", "-esf-", "-esg-", "-iom-", "-tpd-", "-ptd-", "-pte-")

  fun classifyGender(voiceName: String, features: Set<String> = emptySet()): VoiceGender {
    val lower = voiceName.lowercase(Locale.US)
    val featureText = features.joinToString(" ").lowercase(Locale.US)

    // 1. Explicit feature metadata if exposed by an engine
    if (featureText.contains("female")) return VoiceGender.FEMALE
    if (featureText.contains("male")) return VoiceGender.MALE

    // 2. Verified Google TTS speaker codes (check before generic heuristics)
    if (verifiedFemaleIds.any { lower.contains(it) }) return VoiceGender.FEMALE
    if (verifiedMaleIds.any { lower.contains(it) }) return VoiceGender.MALE

    // 3. Samsung SMT naming convention: m00/m01 (male), f00/f01 (female)
    if (samsungFemaleRegex.containsMatchIn(lower)) return VoiceGender.FEMALE
    if (samsungMaleRegex.containsMatchIn(lower)) return VoiceGender.MALE

    // 4. Explicit #female / #male tags
    if (femaleNumberTagRegex.containsMatchIn(lower)) return VoiceGender.FEMALE
    if (maleNumberTagRegex.containsMatchIn(lower)) return VoiceGender.MALE

    // 5. Common speaker name tokens (check female first because "female" contains "male")
    if (femaleTokens.any { lower.contains(it) }) return VoiceGender.FEMALE
    if (maleTokens.any { lower.contains(it) }) return VoiceGender.MALE

    return VoiceGender.NEUTRAL
  }

  /**
   * Selects the best voice matching [voiceGender] and [languageTag].
   *
   * Priority for MALE / FEMALE:
   * 1. Offline native matching-gender voice in exact locale (e.g. es-ES).
   * 2. Offline native matching-gender voice in ANY locale of the same language (e.g. es-US, es-MX).
   * 3. Network native matching-gender voice in same language (only if no offline match exists).
   * 4. Best offline voice in exact locale / same language (caller applies acoustic pitch adaptation).
   */
  fun selectBestVoice(
    voices: List<VoiceInfo>,
    languageTag: String,
    voiceName: String?,
    voiceGender: VoiceGenderPreference,
  ): VoiceSelectionResult {
    if (voices.isEmpty()) {
      return VoiceSelectionResult(voice = null, matchedRequestedGenderNatively = false)
    }

    if (voiceGender == VoiceGenderPreference.CUSTOM) {
      val explicit =
        if (!voiceName.isNullOrBlank()) voices.firstOrNull { it.name == voiceName } else null
      return VoiceSelectionResult(
        voice = explicit,
        matchedRequestedGenderNatively = explicit != null,
      )
    }

    val targetLocale = Locale.forLanguageTag(languageTag)
    val targetLang = targetLocale.language.lowercase(Locale.US)
    val targetCountry = targetLocale.country.lowercase(Locale.US)

    val sameLanguage =
      voices.filter {
        Locale.forLanguageTag(it.localeTag).language.equals(targetLang, ignoreCase = true)
      }
    val exactLocale =
      if (targetCountry.isNotEmpty()) {
        sameLanguage.filter {
          Locale.forLanguageTag(it.localeTag).country.equals(targetCountry, ignoreCase = true)
        }
      } else {
        sameLanguage
      }

    val desiredGender =
      if (voiceGender == VoiceGenderPreference.MALE) VoiceGender.MALE else VoiceGender.FEMALE

    val ranker =
      compareBy<VoiceInfo> { it.isNetworkConnectionRequired }
        .thenByDescending {
          targetCountry.isNotEmpty() &&
            Locale.forLanguageTag(it.localeTag).country.equals(targetCountry, ignoreCase = true)
        }
        .thenByDescending { it.qualityScore }

    // 1. Offline native match in exact locale
    val offlineExactGender =
      exactLocale
        .filter { !it.isNetworkConnectionRequired && it.gender == desiredGender }
        .sortedWith(ranker)
        .firstOrNull()
    if (offlineExactGender != null) {
      return VoiceSelectionResult(offlineExactGender, matchedRequestedGenderNatively = true)
    }

    // 2. Offline native match in ANY locale of the same language (e.g. es-US male when es-ES only has female!)
    val offlineAnyLocaleGender =
      sameLanguage
        .filter { !it.isNetworkConnectionRequired && it.gender == desiredGender }
        .sortedWith(ranker)
        .firstOrNull()
    if (offlineAnyLocaleGender != null) {
      return VoiceSelectionResult(offlineAnyLocaleGender, matchedRequestedGenderNatively = true)
    }

    // 3. Network native match in same language (still real native gender rather than pitch-shifted fallback)
    val networkGender =
      sameLanguage
        .filter { it.gender == desiredGender }
        .sortedWith(ranker)
        .firstOrNull()
    if (networkGender != null) {
      return VoiceSelectionResult(networkGender, matchedRequestedGenderNatively = true)
    }

    // 4. Fallback: best offline voice in exact locale or same language (pitch fallback will be applied)
    val fallback =
      exactLocale.sortedWith(ranker).firstOrNull()
        ?: sameLanguage.sortedWith(ranker).firstOrNull()
    return VoiceSelectionResult(fallback, matchedRequestedGenderNatively = false)
  }
}
