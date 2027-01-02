package com.example.multiagent

import android.graphics.Bitmap
import com.example.multiagent.guard.CommandLoopGuardrailEngine
import com.example.multiagent.persona.PersonaOverride
import com.example.multiagent.persona.TonePreset
import com.example.multiagent.persona.defaultToneDirective
import com.example.multiagent.persona.resolve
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PersonaOverrideTest {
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
  fun normalizedClampsVoiceParametersAndTextLengths() {
    val raw =
      PersonaOverride(
        pitch = 9.9f,
        speechRate = 0.05f,
        prefix = "P".repeat(300),
        tagline = "  " + "T".repeat(120) + "  ",
        toneDirective = "  " + "D".repeat(400) + "  ",
        sampleLine = "  " + "S".repeat(300) + "  ",
      )
    val n = raw.normalized()
    assertEquals(PersonaOverride.MAX_PITCH, n.pitch, 0.0001f)
    assertEquals(PersonaOverride.MIN_SPEECH_RATE, n.speechRate, 0.0001f)
    assertEquals(PersonaOverride.MAX_PREFIX_LENGTH, n.prefix.length)
    assertEquals(PersonaOverride.MAX_TAGLINE_LENGTH, n.tagline.length)
    assertEquals(PersonaOverride.MAX_TONE_LENGTH, n.toneDirective.length)
    assertEquals(PersonaOverride.MAX_SAMPLE_LENGTH, n.sampleLine.length)
  }

  @Test
  fun resolveDistinguishesDefaultsFromCustomizedOverrides() {
    val persona = AgentPersona.CALM_STRATEGIST
    val resolvedDefault = persona.resolve(null)
    assertFalse(resolvedDefault.isCustomized)
    assertEquals(persona.pitch, resolvedDefault.pitch, 0.0001f)
    assertEquals(persona.speechRate, resolvedDefault.speechRate, 0.0001f)
    assertEquals(defaultToneDirective(persona), resolvedDefault.toneDirective)

    val matchingDefaults = PersonaOverride.fromDefaults(persona)
    assertFalse(persona.resolve(matchingDefaults).isCustomized)

    val custom =
      matchingDefaults.copy(
        pitch = 1.35f,
        prefix = "Alpha: ",
        tagline = "   ",
        toneDirective = TonePreset.CONCISE.directive,
      )
    val resolvedCustom = persona.resolve(custom)
    assertTrue(resolvedCustom.isCustomized)
    assertEquals(1.35f, resolvedCustom.pitch, 0.0001f)
    assertEquals("Alpha: ", resolvedCustom.prefix)
    assertEquals(persona.tagline, resolvedCustom.tagline)
    assertEquals(TonePreset.CONCISE.directive, resolvedCustom.toneDirective)
  }

  @Test
  fun viewModelForwardsCustomTuningToGeminiGatewayAndResetsCleanly() = runTest {
    var capturedTone: String? = null
    var capturedPrefix: String? = null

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
        ): String = "default"

        override suspend fun streamReplyWithTuning(
          userMessage: String,
          persona: AgentPersona,
          userName: String,
          pinnedMemory: String,
          currentPackage: String?,
          busyModeEnabled: Boolean,
          toneDirectiveOverride: String?,
          promptPrefixOverride: String?,
          onPartialText: (String) -> Unit,
        ): String {
          capturedTone = toneDirectiveOverride
          capturedPrefix = promptPrefixOverride
          return "tuned reply"
        }

        override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String = ""
        override fun clearHistory() {}
      }

    val vm =
      MultiAgentViewModel(
        actionGuard = ActionGuard(clockMs = { 50_000L }),
        loopGuardrail = CommandLoopGuardrailEngine(clockMs = { 50_000L }),
        geminiGateway = gateway,
      )

    val custom =
      PersonaOverride.fromDefaults(AgentPersona.CALM_STRATEGIST).copy(
        pitch = 1.12f,
        speechRate = 1.24f,
        prefix = "Commander Elena: ",
        toneDirective = TonePreset.COMMANDING.directive,
      )
    vm.savePersonaOverride(AgentPersona.CALM_STRATEGIST, custom)
    vm.sendAgentPrompt("status check")
    advanceUntilIdle()

    assertEquals(TonePreset.COMMANDING.directive, capturedTone)
    assertEquals("Commander Elena: ", capturedPrefix)

    vm.resetPersonaOverride(AgentPersona.CALM_STRATEGIST)
    vm.sendAgentPrompt("status check two")
    advanceUntilIdle()

    assertNull(capturedTone)
    assertNull(capturedPrefix)
  }
}
