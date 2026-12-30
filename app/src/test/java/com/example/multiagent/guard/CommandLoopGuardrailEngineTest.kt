package com.example.multiagent.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandLoopGuardrailEngineTest {

  @Test
  fun consecutiveIdenticalCommands_tripLockAndRequireManualOverride() {
    var now = 10_000L
    val recordedAudits = mutableListOf<Triple<String, String, String>>()
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 4,
        consecutiveWindowMs = 20_000L,
        auditSink = { s, m, sev -> recordedAudits.add(Triple(s, m, sev)) },
      )

    repeat(3) { idx ->
      now += 1_000L
      val res = engine.evaluateAndRecord("scroll down", category = "CMD")
      assertTrue(res is LoopGuardrailDecision.Allowed)
      assertEquals(idx + 1, (res as LoopGuardrailDecision.Allowed).consecutiveCount)
    }

    now += 1_000L
    val fourth = engine.evaluateAndRecord("Scroll Down!", category = "CMD")
    assertTrue(fourth is LoopGuardrailDecision.BlockedRequiresOverride)
    val blocked = fourth as LoopGuardrailDecision.BlockedRequiresOverride
    assertTrue(blocked.isNewlyTripped)
    assertEquals(LoopPatternType.IDENTICAL_CONSECUTIVE, blocked.incident.pattern)
    assertTrue(engine.uiState.value.isLocked)
    assertEquals(1, engine.uiState.value.totalLoopsPrevented)

    // Waiting or switching to another voice command (even 'resume') stays blocked until manual override.
    now += 60_000L
    val afterWait = engine.evaluateAndRecord("resume", category = "CMD")
    assertTrue(afterWait is LoopGuardrailDecision.BlockedRequiresOverride)
    assertFalse((afterWait as LoopGuardrailDecision.BlockedRequiresOverride).isNewlyTripped)

    // Emergency STOP is never blocked.
    val stopRes = engine.evaluateAndRecord("stop", category = "CMD")
    assertTrue(stopRes is LoopGuardrailDecision.Allowed)

    // Explicit manual override unlocks and resets window.
    engine.applyManualOverride("Operator verified safe state")
    assertFalse(engine.uiState.value.isLocked)
    assertNull(engine.uiState.value.activeIncident)
    assertEquals(1, engine.uiState.value.totalOverridesApplied)
    assertTrue(recordedAudits.any { it.second.contains("[LOOP_GUARD]") })
    assertTrue(recordedAudits.any { it.second.contains("[LOOP_OVERRIDE]") })

    now += 1_000L
    val postOverride = engine.evaluateAndRecord("scroll down", category = "CMD")
    assertTrue(postOverride is LoopGuardrailDecision.Allowed)
  }

  @Test
  fun alternatingPingPongCycle_detectsInfiniteOscillation() {
    var now = 1_000L
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 5,
        maxBurstCommands = 20,
      )

    assertTrue(engine.evaluateAndRecord("open youtube") is LoopGuardrailDecision.Allowed)
    now += 1_000L
    assertTrue(engine.evaluateAndRecord("go back") is LoopGuardrailDecision.Allowed)
    now += 1_000L
    assertTrue(engine.evaluateAndRecord("open youtube") is LoopGuardrailDecision.Allowed)
    now += 1_000L

    val fourth = engine.evaluateAndRecord("go back")
    assertTrue(fourth is LoopGuardrailDecision.BlockedRequiresOverride)
    val incident = (fourth as LoopGuardrailDecision.BlockedRequiresOverride).incident
    assertEquals(LoopPatternType.ALTERNATING_CYCLE, incident.pattern)
    assertEquals(4, incident.recentSequence.size)
    assertTrue(engine.uiState.value.isLocked)
  }

  @Test
  fun threeStepCycle_detectsRepeatingSequence() {
    var now = 1_000L
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 6,
        maxBurstCommands = 20,
      )

    val sequence = listOf("open settings", "scroll down", "go back", "open settings", "scroll down")
    sequence.forEach { cmd ->
      now += 1_000L
      assertTrue(engine.evaluateAndRecord(cmd) is LoopGuardrailDecision.Allowed)
    }

    now += 1_000L
    val sixth = engine.evaluateAndRecord("go back")
    assertTrue(sixth is LoopGuardrailDecision.BlockedRequiresOverride)
    assertEquals(
      LoopPatternType.ALTERNATING_CYCLE,
      (sixth as LoopGuardrailDecision.BlockedRequiresOverride).incident.pattern,
    )
  }

  @Test
  fun rapidBurstOfDifferentCommands_tripsRunawayBurstLock() {
    var now = 1_000L
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 10,
        maxBurstCommands = 6,
        burstWindowMs = 5_000L,
      )

    val commands = listOf("cmd1", "cmd2", "cmd3", "cmd4", "cmd5")
    commands.forEach { cmd ->
      now += 500L
      assertTrue(engine.evaluateAndRecord(cmd) is LoopGuardrailDecision.Allowed)
    }

    now += 500L
    val sixth = engine.evaluateAndRecord("cmd6")
    assertTrue(sixth is LoopGuardrailDecision.BlockedRequiresOverride)
    val incident = (sixth as LoopGuardrailDecision.BlockedRequiresOverride).incident
    assertEquals(LoopPatternType.RUNAWAY_BURST, incident.pattern)
    assertNotNull(engine.uiState.value.activeIncident)
  }

  @Test
  fun subSecondSelfFeedbackReentry_tripsFeedbackLoopLock() {
    var now = 1_000L
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 10,
        minFeedbackIntervalMs = 350L,
        maxQuickReentries = 2,
      )

    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
    now += 100L
    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
    now += 100L
    val third = engine.evaluateAndRecord("hello elena")
    assertTrue(third is LoopGuardrailDecision.BlockedRequiresOverride)
    assertEquals(
      LoopPatternType.SELF_FEEDBACK_REENTRY,
      (third as LoopGuardrailDecision.BlockedRequiresOverride).incident.pattern,
    )
  }

  @Test
  fun spacedSameCommand_resetsQuickReentryCounter() {
    var now = 1_000L
    val engine =
      CommandLoopGuardrailEngine(
        clockMs = { now },
        maxConsecutiveIdentical = 10,
        minFeedbackIntervalMs = 350L,
        maxQuickReentries = 2,
      )

    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
    now += 100L
    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
    now += 1_000L
    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
    now += 100L
    assertTrue(engine.evaluateAndRecord("hello elena") is LoopGuardrailDecision.Allowed)
  }
}
