package com.example.multiagent

import android.graphics.Bitmap
import com.example.multiagent.console.ExecutionTelemetrySample
import com.example.multiagent.firebase.ConsoleOperatorConfigDoc
import com.example.multiagent.firebase.OperatorConfigMapper
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.guard.CommandLoopGuardrailEngine
import com.example.multiagent.persona.PersonaOverride
import com.example.multiagent.persona.TonePreset
import com.example.multiagent.settings.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OperatorSyncAndTelemetryTest {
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
  fun operatorConfigMapperRoundTripsGuardAndPersonaOverrides() {
    val guard = AgentGuardConfig.STRICT.copy(commandTimeoutSeconds = 42, maxRetryCount = 4)
    val overrides =
      mapOf(
        AgentPersona.VILLAIN to
          PersonaOverride.fromDefaults(AgentPersona.VILLAIN).copy(
            pitch = 0.62f,
            speechRate = 1.33f,
            prefix = "Lord Elena: ",
            tagline = "Ruthless precision",
            toneDirective = TonePreset.COMMANDING.directive,
            sampleLine = "Execute immediately.",
          )
      )

    val doc =
      ConsoleOperatorConfigDoc(
        userId = "uid_1",
        activePersona = AgentPersona.VILLAIN.name,
        guardConfig = OperatorConfigMapper.guardConfigToMap(guard),
        personaOverrides = OperatorConfigMapper.personaOverridesToMap(overrides),
      )

    val decoded = OperatorConfigMapper.decode(doc)
    assertEquals(AgentPersona.VILLAIN, decoded.activePersona)
    assertEquals(guard.normalized(), decoded.guardConfig)
    val decodedVillain = decoded.personaOverrides[AgentPersona.VILLAIN]!!
    assertEquals(0.62f, decodedVillain.pitch, 0.001f)
    assertEquals(1.33f, decodedVillain.speechRate, 0.001f)
    assertEquals("Lord Elena: ", decodedVillain.prefix)
    assertEquals("Ruthless precision", decodedVillain.tagline)
    assertEquals(TonePreset.COMMANDING.directive, decodedVillain.toneDirective)
    assertEquals("Execute immediately.", decodedVillain.sampleLine)
  }

  @Test
  fun appLanguageParsesAndTogglesCleanly() {
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
    assertEquals(AppLanguage.BENGALI, AppLanguage.fromTag("bn-BD"))
    assertEquals(AppLanguage.BENGALI, AppLanguage.fromTag(null))
    assertEquals(AppLanguage.BENGALI, AppLanguage.ENGLISH.toggled())
    assertEquals(AppLanguage.ENGLISH, AppLanguage.BENGALI.toggled())
  }

  @Test
  fun viewModelHydratesPersistsAndClearsTelemetrySamples() = runTest {
    val persisted = mutableListOf<ExecutionTelemetrySample>()
    var clearCalls = 0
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
        ): String = "ok"

        override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String = ""
        override fun clearHistory() {}
      }

    val vm =
      MultiAgentViewModel(
        actionGuard = ActionGuard(clockMs = { 100_000L }),
        loopGuardrail = CommandLoopGuardrailEngine(clockMs = { 100_000L }),
        geminiGateway = gateway,
      )
    vm.attachTelemetrySink(
      onPersist = { persisted.add(it) },
      onClear = { clearCalls++ },
    )

    val restored =
      listOf(
        ExecutionTelemetrySample(
          id = -1L,
          timestampMs = 1_000L,
          latencyMs = 240L,
          succeeded = true,
          source = "RESTORED",
        )
      )
    vm.hydrateTelemetrySamples(restored)
    assertEquals(1, vm.uiState.value.telemetrySamples.size)

    vm.sendAgentPrompt("ping")
    advanceUntilIdle()

    assertEquals(1, persisted.size)
    assertEquals(2, vm.uiState.value.telemetrySamples.size)

    vm.clearTelemetryHistory()
    assertEquals(1, clearCalls)
    assertTrue(vm.uiState.value.telemetrySamples.isEmpty())
  }
}
