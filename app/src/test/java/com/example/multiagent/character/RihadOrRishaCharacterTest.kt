package com.example.multiagent.character

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElenaEthanCharacterTest {

  @Test
  fun identityMapsFromGenderCorrectly() {
    assertEquals(CharacterIdentity.ELENA, CharacterIdentity.fromGender(VoiceGender.FEMALE))
    assertEquals(CharacterIdentity.ETHAN, CharacterIdentity.fromGender(VoiceGender.MALE))
    assertEquals("Elena", CharacterIdentity.ELENA.banglaName)
    assertEquals("Elena", CharacterIdentity.ELENA.englishName)
    assertEquals("Ethan", CharacterIdentity.ETHAN.banglaName)
    assertEquals("Ethan", CharacterIdentity.ETHAN.englishName)
  }

  @Test
  fun wakeMatcherDetectsAndStripsElenaAndEthan() {
    assertEquals(
      CharacterIdentity.ETHAN,
      ElenaEthanWakeMatcher.detectCalledIdentity("Ethan, ইউটিউব খোলো"),
    )
    assertEquals(
      "ইউটিউব খোলো",
      ElenaEthanWakeMatcher.stripCharacterName("Ethan, ইউটিউব খোলো"),
    )
    assertEquals(
      CharacterIdentity.ETHAN,
      ElenaEthanWakeMatcher.detectCalledIdentity("ইথান, ইউটিউব খোলো"),
    )

    assertEquals(
      CharacterIdentity.ELENA,
      ElenaEthanWakeMatcher.detectCalledIdentity("Hey Elena, open settings"),
    )
    assertEquals(
      "open settings",
      ElenaEthanWakeMatcher.stripCharacterName("Hey Elena, open settings"),
    )

    assertTrue(ElenaEthanWakeMatcher.isCallingEither("এলেনাকে ডাকো"))
    assertEquals("ডাকো", ElenaEthanWakeMatcher.stripCharacterName("এলেনাকে ডাকো"))
    assertTrue(ElenaEthanWakeMatcher.isCallingEither("ইথানকে ডাকো"))
    assertEquals("ডাকো", ElenaEthanWakeMatcher.stripCharacterName("ইথানকে ডাকো"))
    assertFalse(ElenaEthanWakeMatcher.isCallingEither("কেমন আছো"))
    assertNull(ElenaEthanWakeMatcher.detectCalledIdentity("   "))
  }

  @Test
  fun stageHeightScalesWithRenderTier() {
    assertEquals(250.dp, stageHeightForTier(RenderTier.ULTRA_4K))
    assertEquals(225.dp, stageHeightForTier(RenderTier.HIGH_2K))
    assertEquals(195.dp, stageHeightForTier(RenderTier.LITE))
  }
}
