package com.example.multiagent

import android.graphics.Bitmap
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.guard.CommandLoopGuardrailEngine
import com.example.multiagent.guard.GuardrailPreset
import com.example.multiagent.guard.LoopGuardrailDecision
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentGuardConfigTest {
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun normalizedClampsOutOfRangeValues() {
    val raw =
      AgentGuardConfig(
        maxConsecutiveIdentical = 999,
        maxBurstCommands = 0,
        burstWindowSeconds = 100,
        minFeedbackIntervalMs = 5,
        maxQuickReentries = 99,
        maxLoopTurns = -1,
        maxActionsPerSession = 500,
        actionCooldownMs = 10,
        maxRetryCount = 20,
        retryBackoffMs = 50,
        commandTimeoutSeconds = 999,
        visionTimeoutSeconds = 1,
      )
    val n = raw.normalized()
    assertEquals(AgentGuardConfig.MAX_CONSECUTIVE, n.maxConsecutiveIdentical)
    assertEquals(AgentGuardConfig.MIN_BURST_COMMANDS, n.maxBurstCommands)
    assertEquals(AgentGuardConfig.MAX_BURST_WINDOW_SEC, n.burstWindowSeconds)
    assertEquals(AgentGuardConfig.MIN_FEEDBACK_INTERVAL_MS, n.minFeedbackIntervalMs)
    assertEquals(AgentGuardConfig.MAX_QUICK_REENTRIES, n.maxQuickReentries)
    assertEquals(AgentGuardConfig.MIN_LOOP_TURNS, n.maxLoopTurns)
    assertEquals(AgentGuardConfig.MAX_SESSION_ACTIONS, n.maxActionsPerSession)
    assertEquals(AgentGuardConfig.MIN_ACTION_COOLDOWN_MS, n.actionCooldownMs)
    assertEquals(AgentGuardConfig.MAX_RETRY_COUNT, n.maxRetryCount)
    assertEquals(AgentGuardConfig.MIN_RETRY_BACKOFF_MS, n.retryBackoffMs)
    assertEquals(AgentGuardConfig.MAX_COMMAND_TIMEOUT_SEC, n.commandTimeoutSeconds)
    assertEquals(AgentGuardConfig.MIN_VISION_TIMEOUT_SEC, n.visionTimeoutSeconds)
  }

  @Test
  fun presetsMatchAndStrictnessOrderingHolds() {
    assertEquals(GuardrailPreset.STRICT, GuardrailPreset.matching(AgentGuardConfig.STRICT))
    assertEquals(GuardrailPreset.BALANCED, GuardrailPreset.matching(AgentGuardConfig.BALANCED))
    assertEquals(
      GuardrailPreset.HIGH_THROUGHPUT,
      GuardrailPreset.matching(AgentGuardConfig.HIGH_THROUGHPUT),
    )
    assertNull(GuardrailPreset.matching(AgentGuardConfig.BALANCED.copy(maxRetryCount = 4)))
    assertTrue(
      AgentGuardConfig.STRICT.strictnessScore() > AgentGuardConfig.BALANCED.strictnessScore()
    )
    assertTrue(
      AgentGuardConfig.BALANCED.strictnessScore() >
        AgentGuardConfig.HIGH_THROUGHPUT.strictnessScore()
    )
  }

  @Test
  fun loopEngineAppliesDynamicThresholds() {
    var nowMs = 1_000L
    val engine = CommandLoopGuardrailEngine(clockMs = { nowMs })
    engine.updateConfig(AgentGuardConfig.BALANCED.copy(maxConsecutiveIdentical = 2), logAudit = false)

    val first = engine.evaluateAndRecord("status")
    assertTrue(first is LoopGuardrailDecision.Allowed)
    nowMs += 1_000L
    val second = engine.evaluateAndRecord("status")
    assertTrue(second is LoopGuardrailDecision.BlockedRequiresOverride)
  }

  @Test
  fun viewModelRetriesTransientFailureAndSucceeds() = runTest {
    var attempts = 0
    val gateway =
      object : GeminiAgentGateway {
        override suspend fun streamReply(
          userMessage: String,
          persona: AgentPersona,
          userName: String,
          pinnedMemory: String,
          currentPackage: String?,
          busyModeEnabled: Boolean,
          onPartialText: (String) -> Unit,
        ): String {
          attempts++
          if (attempts == 1) throw IOException("503 unavailable")
          return "Recovered reply"
        }

        override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String = ""
        override fun clearHistory() {}
      }

    val vm =
      MultiAgentViewModel(
        actionGuard = ActionGuard(clockMs = { 10_000L }),
        loopGuardrail = CommandLoopGuardrailEngine(clockMs = { 10_000L }),
        geminiGateway = gateway,
      )
    vm.applyGuardConfig(
      AgentGuardConfig.BALANCED.copy(maxRetryCount = 2, retryBackoffMs = 200),
      logAudit = false,
    )
    vm.sendAgentPrompt("hello")
    advanceUntilIdle()

    assertEquals(2, attempts)
    val aiState = vm.uiState.value.aiState
    assertTrue(aiState is AiResponseState.Success)
    assertEquals("Recovered reply", (aiState as AiResponseState.Success).text)
  }

  @Test
  fun viewModelEnforcesCommandTimeout() = runTest {
    val gateway =
      object : GeminiAgentGateway {
        override suspend fun streamReply(
          userMessage: String,
          persona: AgentPersona,
          userName: String,
          pinnedMemory: String,
          currentPackage: String?,
          busyModeEnabled: Boolean,
          onPartialText: (String) -> Unit,
        ): String {
          delay(10_000L)
          return "too late"
        }

        override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String = ""
        override fun clearHistory() {}
      }

    val vm =
      MultiAgentViewModel(
        actionGuard = ActionGuard(clockMs = { 10_000L }),
        loopGuardrail = CommandLoopGuardrailEngine(clockMs = { 10_000L }),
        geminiGateway = gateway,
      )
    vm.applyGuardConfig(
      AgentGuardConfig.BALANCED.copy(commandTimeoutSeconds = 3, maxRetryCount = 0),
      logAudit = false,
    )
    vm.sendAgentPrompt("slow")
    advanceUntilIdle()

    val aiState = vm.uiState.value.aiState as? AiResponseState.Error
    assertNotNull(aiState)
    assertTrue(aiState!!.message.contains("timed out"))
  }
}
