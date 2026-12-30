package com.example.multiagent

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.example.multiagent.guard.CommandLoopGuardrailEngine
import com.example.multiagent.guard.LoopGuardrailStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MultiAgentViewModelTest {

  private val testDispatcher = StandardTestDispatcher()
  private val viewModelStore = ViewModelStore()
  private var fakeClockMs = 1_000L

  private class FakeGeminiGateway(
    var replyText: String = "Hello from Gemini",
    var throwError: Throwable? = null,
  ) : GeminiAgentGateway {
    var callCount = 0
    var cleared = false

    override suspend fun streamReply(
      userMessage: String,
      persona: AgentPersona,
      userName: String,
      pinnedMemory: String,
      currentPackage: String?,
      busyModeEnabled: Boolean,
      onPartialText: (String) -> Unit,
    ): String {
      callCount++
      throwError?.let { throw it }
      onPartialText(replyText.take(5))
      onPartialText(replyText)
      return replyText
    }

    override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String {
      callCount++
      throwError?.let { throw it }
      return "Image analysis result"
    }

    override fun clearHistory() {
      cleared = true
    }
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    fakeClockMs = 1_000L
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
    Dispatchers.resetMain()
  }

  private fun buildVm(
    gateway: FakeGeminiGateway = FakeGeminiGateway(),
    maxLoopTurns: Int = 3,
  ): MultiAgentViewModel {
    val guard = ActionGuard(clockMs = { fakeClockMs })
    val loop =
      CommandLoopGuardrailEngine(
        clockMs = { fakeClockMs },
        maxConsecutiveIdentical = 3,
        minFeedbackIntervalMs = 200L,
      )
    val factory =
      MultiAgentViewModel.provideFactory(
        actionGuard = guard,
        loopGuardrail = loop,
        geminiGateway = gateway,
        maxLoopTurnsDefault = maxLoopTurns,
      )
    return ViewModelProvider(viewModelStore, factory)["vm_${System.nanoTime()}", MultiAgentViewModel::class.java]
  }

  @Test
  fun sendAgentPrompt_streamsReplyAndUpdatesLoopCounter() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway(replyText = "Gemini verified reply")
    val vm = buildVm(gateway = gateway)

    vm.sendAgentPrompt("Status check")
    advanceUntilIdle()

    val state = vm.uiState.value
    assertEquals(1, gateway.callCount)
    assertEquals(1, state.activeLoopTurnCount)
    assertFalse(state.isLoopRunning)
    assertEquals(AiResponseState.Success("Gemini verified reply"), state.aiState)
    assertEquals(2, state.chatTurns.size)
    assertEquals("Gemini verified reply", state.chatTurns.last().text)
  }

  @Test
  fun sendAgentPrompt_blockedWhenMaxLoopTurnsReached() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway(replyText = "ok")
    val vm = buildVm(gateway = gateway, maxLoopTurns = 2)

    vm.sendAgentPrompt("First turn")
    advanceUntilIdle()
    fakeClockMs += 1_000L
    vm.sendAgentPrompt("Second turn")
    advanceUntilIdle()
    fakeClockMs += 1_000L
    vm.sendAgentPrompt("Third turn should halt")
    advanceUntilIdle()

    assertEquals(2, gateway.callCount)
    assertTrue(vm.uiState.value.aiState is AiResponseState.Error)
  }

  @Test
  fun sendAgentPrompt_tripsLoopGuardOnRepeatedCommands_andUnlocksWithManualOverride() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway(replyText = "ack")
    val vm = buildVm(gateway = gateway, maxLoopTurns = 10)

    repeat(3) {
      fakeClockMs += 1_000L
      vm.sendAgentPrompt("repeat same command")
      advanceUntilIdle()
    }

    assertEquals(LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED, vm.uiState.value.loopGuardrailState.status)
    assertEquals(2, gateway.callCount)

    vm.applyLoopManualOverride("Test override")
    advanceUntilIdle()

    assertEquals(LoopGuardrailStatus.MONITORING, vm.uiState.value.loopGuardrailState.status)
    assertEquals(0, vm.uiState.value.activeLoopTurnCount)
  }

  @Test
  fun engageKillSwitch_blocksActionsAndAiCalls() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway()
    val vm = buildVm(gateway = gateway)

    vm.engageKillSwitch("Unit test emergency")
    advanceUntilIdle()

    val actionDecision = vm.dispatchSafeAction(SafeAction.HOME)
    assertTrue(actionDecision is GuardDecision.Denied)
    assertEquals(GuardRule.KILL_SWITCH, (actionDecision as GuardDecision.Denied).rule)

    vm.sendAgentPrompt("Try Gemini")
    advanceUntilIdle()
    assertEquals(0, gateway.callCount)
    assertTrue(vm.uiState.value.aiState is AiResponseState.Error)

    vm.resetKillSwitch()
    advanceUntilIdle()
    assertFalse(vm.uiState.value.killSwitchEngaged)
  }

  @Test
  fun sendAgentPrompt_surfacesRealGeminiErrorWithoutMockFallback() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway(throwError = IllegalStateException("HTTP 403 App Check failed"))
    val vm = buildVm(gateway = gateway)

    vm.sendAgentPrompt("Hello")
    advanceUntilIdle()

    val aiState = vm.uiState.value.aiState
    assertTrue(aiState is AiResponseState.Error)
    assertEquals("HTTP 403 App Check failed", (aiState as AiResponseState.Error).message)
    assertFalse(vm.uiState.value.isLoopRunning)
  }

  @Test
  fun emergencyStopCommand_engagesKillSwitchImmediately() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway()
    val vm = buildVm(gateway = gateway)

    vm.sendAgentPrompt("stop")
    advanceUntilIdle()

    assertTrue(vm.uiState.value.killSwitchEngaged)
    assertEquals(0, gateway.callCount)
  }

  @Test
  fun clearSession_clearsHistoryAndResetsTurnCounter() = runTest(testDispatcher) {
    val gateway = FakeGeminiGateway()
    val vm = buildVm(gateway = gateway)

    vm.sendAgentPrompt("Hello")
    advanceUntilIdle()
    vm.clearSession()
    advanceUntilIdle()

    assertTrue(gateway.cleared)
    assertEquals(0, vm.uiState.value.activeLoopTurnCount)
    assertTrue(vm.uiState.value.chatTurns.isEmpty())
    assertEquals(AiResponseState.Idle, vm.uiState.value.aiState)
  }
}
