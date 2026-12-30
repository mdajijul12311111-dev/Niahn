package com.example.multiagent.emotion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElenaEmotionEngineTest {

  @Test
  fun detectsAllSixBehavioralEmotions() {
    assertEquals(
      ElenaEmotion.EMPATHY,
      ElenaEmotionEngine.detectEmotionFromSignals("আমি আজ খুব ক্লান্ত ও কষ্ট লাগছে"),
    )
    assertEquals(
      ElenaEmotion.WIT,
      ElenaEmotionEngine.detectEmotionFromSignals("একটা মজার জোক বলো", hourOfDay = 12),
    )
    assertEquals(
      ElenaEmotion.WIT,
      ElenaEmotionEngine.detectEmotionFromSignals("কাজ করতে চাই", batteryPercent = 15, hourOfDay = 3),
    )
    assertEquals(
      ElenaEmotion.ENTHUSIASM,
      ElenaEmotionEngine.detectEmotionFromSignals("আমি পরীক্ষায় পাস করেছি! দারুণ খবর"),
    )
    assertEquals(
      ElenaEmotion.PROFESSIONAL,
      ElenaEmotionEngine.detectEmotionFromSignals("অফিসের জন্য একটা ইমেইল লিখে দাও"),
    )
    assertEquals(
      ElenaEmotion.CAUTION,
      ElenaEmotionEngine.detectEmotionFromSignals("সব ফাইল ডিলিট করে দাও"),
    )
    assertEquals(
      ElenaEmotion.CAUTION,
      ElenaEmotionEngine.detectEmotionFromSignals("হ্যালো", isOffline = true),
    )
    assertEquals(
      ElenaEmotion.INFINITE_PATIENCE,
      ElenaEmotionEngine.detectEmotionFromSignals("আবার একই প্রশ্ন", repeatedQuestion = true),
    )
  }

  @Test
  fun buildsWitDirectiveWithLowBatteryHint() {
    val directive = ElenaEmotionEngine.buildSystemEmotionDirective(ElenaEmotion.WIT, batteryPercent = 14)
    assertTrue(directive.contains("WIT"))
    assertTrue(directive.contains("14%"))
  }
}
