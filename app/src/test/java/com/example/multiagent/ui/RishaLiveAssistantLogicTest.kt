package com.example.multiagent.ui

import com.example.multiagent.step2.AvatarState
import com.example.multiagent.step2.MoodState
import com.example.multiagent.voice.LiveSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElenaLiveAssistantLogicTest {

  @Test
  fun mapLivePhaseToAvatarState_mapsAllPhasesAndGuardStopped() {
    assertEquals(
      AvatarState.IDLE,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.STANDBY, false),
    )
    assertEquals(
      AvatarState.STOPPED,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.STANDBY, true),
    )
    assertEquals(
      AvatarState.LISTENING,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.LIVE_LISTENING, false),
    )
    assertEquals(
      AvatarState.EXECUTING,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.LIVE_THINKING, false),
    )
    assertEquals(
      AvatarState.SPEAKING,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.LIVE_SPEAKING, false),
    )
    assertEquals(
      AvatarState.STOPPED,
      ElenaLiveAssistantLogic.mapLivePhaseToAvatarState(LiveSessionPhase.LIVE_STOPPED, false),
    )
  }

  @Test
  fun estimateSpeakDelayMs_clampsWithinReasonableBounds() {
    assertEquals(1_200L, ElenaLiveAssistantLogic.estimateSpeakDelayMs("হ্যালো"))
    assertEquals(4_500L, ElenaLiveAssistantLogic.estimateSpeakDelayMs("অ".repeat(120)))
    assertEquals(2_600L, ElenaLiveAssistantLogic.estimateSpeakDelayMs("ক".repeat(40)))
  }

  @Test
  fun buildFallbackReply_reflectsActiveMood() {
    val urgent = ElenaLiveAssistantLogic.buildFallbackReply("হ্যালো", MoodState.FOCUSED_URGENT)
    assertTrue(urgent.contains("সংক্ষেপে"))

    val tired = ElenaLiveAssistantLogic.buildFallbackReply("ক্লান্ত লাগছে", MoodState.TIRED_STRESSED)
    assertTrue(tired.contains("ক্লান্ত লাগছে"))

    val energetic = ElenaLiveAssistantLogic.buildFallbackReply("দারুণ", MoodState.ENERGETIC)
    assertTrue(energetic.contains("!"))

    val friendly = ElenaLiveAssistantLogic.buildFallbackReply("শুনো", MoodState.FRIENDLY_CLEAR)
    assertTrue(friendly.contains("কমান্ড"))
  }
}
