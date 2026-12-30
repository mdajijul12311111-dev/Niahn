package com.example.multiagent.character

import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class CharacterIdentity(
  val banglaName: String,
  val englishName: String,
  val gender: VoiceGender,
) {
  ELENA(
    banglaName = "Elena",
    englishName = "Elena",
    gender = VoiceGender.FEMALE,
  ),
  ETHAN(
    banglaName = "Ethan",
    englishName = "Ethan",
    gender = VoiceGender.MALE,
  );

  companion object {
    fun fromGender(gender: VoiceGender): CharacterIdentity {
      return if (gender == VoiceGender.MALE) ETHAN else ELENA
    }
  }
}

object ElenaEthanWakeMatcher {
  private val elenaAliases = listOf(
    "hey elena",
    "hi elena",
    "elena-কে",
    "elena",
    "এলেনাকে",
    "এলেনা",
  )
  private val ethanAliases = listOf(
    "hey ethan",
    "hi ethan",
    "ethan-কে",
    "ethan",
    "ইথানকে",
    "ইথান",
  )

  fun detectCalledIdentity(rawText: String): CharacterIdentity? {
    val lower = rawText.trim().lowercase()
    if (lower.isEmpty()) return null
    return when {
      ethanAliases.any { lower.contains(it.lowercase()) } -> CharacterIdentity.ETHAN
      elenaAliases.any { lower.contains(it.lowercase()) } -> CharacterIdentity.ELENA
      else -> null
    }
  }

  fun isCallingEither(rawText: String): Boolean = detectCalledIdentity(rawText) != null

  fun stripCharacterName(rawText: String): String {
    var cleaned = rawText.trim()
    val sortedAliases = (elenaAliases + ethanAliases).sortedByDescending { it.length }
    for (alias in sortedAliases) {
      cleaned = cleaned.replace(alias, "", ignoreCase = true).trim()
    }
    return cleaned.removePrefix(",").removePrefix("।").trim()
  }
}

@Composable
fun ElenaEthanStage(
  gender: VoiceGender,
  activity: CharacterActivity,
  tier: RenderTier,
  isSpeaking: Boolean,
  modifier: Modifier = Modifier,
  @RawRes femaleVideoResId: Int = 0,
  @RawRes maleVideoResId: Int = 0,
) {
  ElenaEthanVideoStage(
    gender = gender,
    activity = activity,
    tier = tier,
    isSpeaking = isSpeaking,
    femaleVideoResId = femaleVideoResId,
    maleVideoResId = maleVideoResId,
    modifier = modifier,
  )
}
