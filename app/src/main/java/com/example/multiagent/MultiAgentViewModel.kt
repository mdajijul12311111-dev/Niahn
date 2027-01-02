package com.example.multiagent

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.multiagent.console.ExecutionTelemetrySample
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.guard.CommandLoopGuardrailEngine
import com.example.multiagent.guard.LoopGuardrailDecision
import com.example.multiagent.guard.LoopGuardrailStatus
import com.example.multiagent.guard.LoopGuardrailUiState
import com.example.multiagent.persona.PersonaOverride
import com.example.multiagent.persona.resolve
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "MultiAgentViewModel"
private const val DEFAULT_MAX_LOOP_TURNS = 6
private const val MAX_HISTORY_ENTRIES = 60
private const val MAX_TELEMETRY_SAMPLES = 120

enum class AgentChannelRole(val label: String) {
  USER("User"),
  PLANNER("Planner"),
  EXECUTOR("Executor"),
  GUARD("Guard"),
  ASSISTANT("Gemini"),
}

data class AgentLoopMessage(
  val id: Long,
  val role: AgentChannelRole,
  val content: String,
  val timestampMs: Long = System.currentTimeMillis(),
  val isBlocked: Boolean = false,
)

data class MultiAgentUiState(
  val activePersona: AgentPersona = AgentPersona.CALM_STRATEGIST,
  val userName: String = "",
  val pinnedMemory: String = "",
  val activePackage: String? = null,
  val busyModeEnabled: Boolean = false,
  val maxLoopTurns: Int = DEFAULT_MAX_LOOP_TURNS,
  val activeLoopTurnCount: Int = 0,
  val isLoopRunning: Boolean = false,
  val killSwitchEngaged: Boolean = false,
  val blockedPackages: Set<String> = ActionGuard.DEFAULT_BLOCKED_PACKAGES,
  val sessionActionCount: Int = 0,
  val loopGuardrailState: LoopGuardrailUiState = LoopGuardrailUiState(),
  val aiState: AiResponseState = AiResponseState.Idle,
  val chatTurns: List<AiChatTurn> = emptyList(),
  val communicationLog: List<AgentLoopMessage> = emptyList(),
  val lastGuardDecisionText: String? = null,
  val auditEntries: List<AuditLogEntry> = emptyList(),
  val guardConfig: AgentGuardConfig = AgentGuardConfig.BALANCED,
  val telemetrySamples: List<ExecutionTelemetrySample> = emptyList(),
  val personaOverrides: Map<AgentPersona, PersonaOverride> = emptyMap(),
)

/**
 * Abstraction over [FirebaseAiAssistant] so [MultiAgentViewModel] remains cleanly testable
 * without mocking static Firebase singletons.
 */
interface GeminiAgentGateway {
  suspend fun streamReply(
    userMessage: String,
    persona: AgentPersona,
    userName: String,
    pinnedMemory: String,
    currentPackage: String?,
    busyModeEnabled: Boolean,
    onPartialText: (String) -> Unit,
  ): String

  suspend fun streamReplyWithTuning(
    userMessage: String,
    persona: AgentPersona,
    userName: String,
    pinnedMemory: String,
    currentPackage: String?,
    busyModeEnabled: Boolean,
    toneDirectiveOverride: String?,
    promptPrefixOverride: String?,
    onPartialText: (String) -> Unit,
  ): String =
    streamReply(
      userMessage = userMessage,
      persona = persona,
      userName = userName,
      pinnedMemory = pinnedMemory,
      currentPackage = currentPackage,
      busyModeEnabled = busyModeEnabled,
      onPartialText = onPartialText,
    )

  suspend fun analyzeImage(
    bitmap: Bitmap,
    prompt: String,
  ): String

  fun clearHistory()
}

private class FirebaseGeminiAgentGateway(
  private val assistant: FirebaseAiAssistant = FirebaseAiAssistant(),
) : GeminiAgentGateway {
  override suspend fun streamReply(
    userMessage: String,
    persona: AgentPersona,
    userName: String,
    pinnedMemory: String,
    currentPackage: String?,
    busyModeEnabled: Boolean,
    onPartialText: (String) -> Unit,
  ): String =
    assistant.streamReply(
      userMessage = userMessage,
      persona = persona,
      userName = userName,
      pinnedMemory = pinnedMemory,
      currentPackage = currentPackage,
      busyModeEnabled = busyModeEnabled,
      onPartialText = onPartialText,
    )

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
  ): String =
    assistant.streamReply(
      userMessage = userMessage,
      persona = persona,
      userName = userName,
      pinnedMemory = pinnedMemory,
      currentPackage = currentPackage,
      busyModeEnabled = busyModeEnabled,
      toneDirectiveOverride = toneDirectiveOverride,
      promptPrefixOverride = promptPrefixOverride,
      onPartialText = onPartialText,
    )

  override suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String =
    assistant.analyzeImage(bitmap = bitmap, prompt = prompt)

  override fun clearHistory() {
    assistant.clearHistory()
  }
}

/**
 * Coordinates multi-agent communication loops, safety guardrails ([ActionGuard]),
 * infinite-loop protection ([CommandLoopGuardrailEngine]), and Firebase AI Logic Gemini calls.
 */
class MultiAgentViewModel(
  private val actionGuard: ActionGuard = ActionGuard.shared,
  private val loopGuardrail: CommandLoopGuardrailEngine = CommandLoopGuardrailEngine.shared,
  private val geminiGateway: GeminiAgentGateway = FirebaseGeminiAgentGateway(),
  private val maxLoopTurnsDefault: Int = DEFAULT_MAX_LOOP_TURNS,
) : ViewModel() {

  private val messageIdGen = AtomicLong(1L)
  private var activeAiJob: Job? = null
  @Volatile private var onPersistTelemetry: ((ExecutionTelemetrySample) -> Unit)? = null
  @Volatile private var onClearTelemetry: (() -> Unit)? = null

  private val _uiState =
    MutableStateFlow(
      MultiAgentUiState(
        maxLoopTurns = maxLoopTurnsDefault.coerceIn(1, 20),
        killSwitchEngaged = actionGuard.killSwitchEngaged.value,
        blockedPackages = actionGuard.blockedPackages.value,
        sessionActionCount = actionGuard.sessionActionCount.value,
        loopGuardrailState = loopGuardrail.uiState.value,
        auditEntries = AuditLogger.entries.value,
        guardConfig = AgentGuardConfig.BALANCED.copy(maxLoopTurns = maxLoopTurnsDefault.coerceIn(1, 20)),
      )
    )
  val uiState: StateFlow<MultiAgentUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      actionGuard.killSwitchEngaged.collect { engaged ->
        _uiState.update { it.copy(killSwitchEngaged = engaged) }
      }
    }
    viewModelScope.launch {
      actionGuard.blockedPackages.collect { packages ->
        _uiState.update { it.copy(blockedPackages = packages) }
      }
    }
    viewModelScope.launch {
      actionGuard.sessionActionCount.collect { count ->
        _uiState.update { it.copy(sessionActionCount = count) }
      }
    }
    viewModelScope.launch {
      loopGuardrail.uiState.collect { loopState ->
        _uiState.update { it.copy(loopGuardrailState = loopState) }
      }
    }
    viewModelScope.launch {
      AuditLogger.entries.collect { entries ->
        _uiState.update { it.copy(auditEntries = entries) }
      }
    }
    AuditLogger.setActivePersona(_uiState.value.activePersona)
  }

  fun updatePersona(persona: AgentPersona) {
    AuditLogger.setActivePersona(persona)
    _uiState.update { it.copy(activePersona = persona) }
  }

  fun hydratePersonaOverrides(overrides: Map<AgentPersona, PersonaOverride>) {
    _uiState.update {
      it.copy(personaOverrides = overrides.mapValues { (_, v) -> v.normalized() })
    }
  }

  fun savePersonaOverride(persona: AgentPersona, override: PersonaOverride) {
    val normalized = override.normalized()
    _uiState.update { state ->
      state.copy(personaOverrides = state.personaOverrides + (persona to normalized))
    }
    AuditLogger.log(
      source = "PersonaManager",
      message =
        "[${persona.name}] Updated voice/tone profile (pitch=${"%.2f".format(normalized.pitch)}, rate=${"%.2f".format(normalized.speechRate)})",
      severity = AuditSeverity.INFO,
      personaTag = persona.name,
    )
  }

  fun resetPersonaOverride(persona: AgentPersona) {
    _uiState.update { state ->
      state.copy(personaOverrides = state.personaOverrides - persona)
    }
    AuditLogger.log(
      source = "PersonaManager",
      message = "[${persona.name}] Reset persona voice & tone profile to defaults.",
      severity = AuditSeverity.INFO,
      personaTag = persona.name,
    )
  }

  fun updateUserContext(
    userName: String? = null,
    pinnedMemory: String? = null,
    activePackage: String? = _uiState.value.activePackage,
    busyModeEnabled: Boolean? = null,
  ) {
    _uiState.update { state ->
      state.copy(
        userName = userName?.trim() ?: state.userName,
        pinnedMemory = pinnedMemory?.trim() ?: state.pinnedMemory,
        activePackage = activePackage,
        busyModeEnabled = busyModeEnabled ?: state.busyModeEnabled,
      )
    }
  }

  fun setMaxLoopTurns(maxTurns: Int) {
    val clamped = maxTurns.coerceIn(AgentGuardConfig.MIN_LOOP_TURNS, AgentGuardConfig.MAX_LOOP_TURNS)
    _uiState.update {
      it.copy(
        maxLoopTurns = clamped,
        guardConfig = it.guardConfig.copy(maxLoopTurns = clamped),
      )
    }
  }

  fun applyGuardConfig(config: AgentGuardConfig, logAudit: Boolean = true) {
    val normalized = config.normalized()
    loopGuardrail.updateConfig(normalized, logAudit = logAudit)
    actionGuard.updateLimits(
      maxActionsPerSession = normalized.maxActionsPerSession,
      minCooldownMs = normalized.actionCooldownMs.toLong(),
      maxConsecutiveRepeats = normalized.maxConsecutiveIdentical,
    )
    _uiState.update {
      it.copy(
        maxLoopTurns = normalized.maxLoopTurns,
        guardConfig = normalized,
        lastGuardDecisionText =
          "Config updated: turns=${normalized.maxLoopTurns}, retries=${normalized.maxRetryCount}, timeout=${normalized.commandTimeoutSeconds}s",
      )
    }
    if (logAudit) {
      AuditLogger.log(
        source = "GuardConfig",
        message =
          "Applied config: loop=${normalized.maxConsecutiveIdentical}, burst=${normalized.maxBurstCommands}/${normalized.burstWindowSeconds}s, retries=${normalized.maxRetryCount}, timeout=${normalized.commandTimeoutSeconds}s",
        severity = AuditSeverity.INFO,
      )
      appendMessage(
        AgentChannelRole.GUARD,
        "Updated thresholds: max ${normalized.maxLoopTurns} turns, ${normalized.maxRetryCount} retries, ${normalized.commandTimeoutSeconds}s timeout.",
      )
    }
  }

  fun engageKillSwitch(reason: String = "Manual kill switch engaged from MultiAgentViewModel") {
    activeAiJob?.cancel()
    activeAiJob = null
    actionGuard.engageKillSwitch(reason)
    _uiState.update {
      it.copy(
        isLoopRunning = false,
        lastGuardDecisionText = "KILL_SWITCH: $reason",
      )
    }
    appendMessage(AgentChannelRole.GUARD, "Kill switch engaged: $reason", isBlocked = true)
  }

  fun resetKillSwitch() {
    actionGuard.resetKillSwitch()
    _uiState.update {
      it.copy(
        activeLoopTurnCount = 0,
        lastGuardDecisionText = "Guard armed and session reset.",
      )
    }
    appendMessage(AgentChannelRole.GUARD, "Kill switch reset. Guardrails are armed.")
  }

  fun blockPackage(packageName: String) {
    actionGuard.blockPackage(packageName)
  }

  fun unblockPackage(packageName: String) {
    actionGuard.unblockPackage(packageName)
  }

  fun resetBlockedPackagesToDefault() {
    actionGuard.replaceBlockedPackages(ActionGuard.DEFAULT_BLOCKED_PACKAGES, logAudit = true)
  }

  fun applyLoopManualOverride(
    operatorNoteBn: String = "ব্যবহারকারী নিজে Manual Override দিয়ে লুপ গার্ড আনলক করেছেন।",
  ) {
    loopGuardrail.applyManualOverride(operatorNoteBn)
    _uiState.update {
      it.copy(
        activeLoopTurnCount = 0,
        lastGuardDecisionText = "Manual override applied. Loop monitor reset.",
      )
    }
    appendMessage(AgentChannelRole.GUARD, "Manual override applied — loop protection unlocked.")
  }

  fun resetLoopWindow() {
    loopGuardrail.resetWindowOnly()
    _uiState.update {
      it.copy(
        activeLoopTurnCount = 0,
        lastGuardDecisionText = "Rolling loop window cleared.",
      )
    }
  }

  /**
   * Evaluates a [SafeAction] through both [CommandLoopGuardrailEngine] and [ActionGuard].
   * Emergency [SafeAction.STOP] always bypasses locks and engages the kill switch immediately.
   */
  fun dispatchSafeAction(action: SafeAction, source: String = "USER"): GuardDecision {
    val startNs = System.nanoTime()
    if (action == SafeAction.STOP) {
      engageKillSwitch("Emergency STOP action dispatched ($source)")
      recordTelemetry(
        latencyMs = (System.nanoTime() - startNs) / 1_000_000L,
        succeeded = true,
        source = "STOP",
      )
      return GuardDecision.Allowed(action, _uiState.value.activePackage)
    }

    val loopDecision =
      loopGuardrail.evaluateAndRecord(
        rawCommand = action.commandKeyword,
        category = "ACTION",
        source = source,
      )
    if (loopDecision is LoopGuardrailDecision.BlockedRequiresOverride) {
      val reason = loopDecision.incident.reasonBn
      recordTelemetry(
        latencyMs = (System.nanoTime() - startNs) / 1_000_000L,
        succeeded = false,
        source = action.displayName,
        isLoopTrigger = true,
      )
      _uiState.update { it.copy(lastGuardDecisionText = "LOOP_LOCK: $reason") }
      appendMessage(AgentChannelRole.GUARD, "Blocked action '${action.displayName}': $reason", isBlocked = true)
      return GuardDecision.Denied(GuardRule.REPEAT_LOOP, reason)
    }

    val guardDecision = actionGuard.evaluate(action, _uiState.value.activePackage)
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
    when (guardDecision) {
      is GuardDecision.Allowed -> {
        recordTelemetry(latencyMs = elapsedMs, succeeded = true, source = action.displayName)
        val personaName = _uiState.value.activePersona.name
        AuditLogger.log(
          source = "MultiAgentViewModel",
          message = "[$personaName] Action allowed: ${action.displayName} (pkg=${guardDecision.activePackage ?: "unknown"})",
          severity = AuditSeverity.SUCCESS,
          personaTag = personaName,
        )
        _uiState.update { it.copy(lastGuardDecisionText = "ALLOWED: ${action.displayName}") }
        appendMessage(AgentChannelRole.EXECUTOR, "Executed safe action: ${action.displayName}")
      }
      is GuardDecision.Denied -> {
        recordTelemetry(
          latencyMs = elapsedMs,
          succeeded = false,
          source = action.displayName,
          isLoopTrigger = guardDecision.rule == GuardRule.REPEAT_LOOP || guardDecision.rule == GuardRule.RATE_LIMIT,
        )
        _uiState.update { it.copy(lastGuardDecisionText = "${guardDecision.rule.name}: ${guardDecision.reason}") }
        appendMessage(AgentChannelRole.GUARD, "Denied '${action.displayName}': ${guardDecision.reason}", isBlocked = true)
      }
    }
    return guardDecision
  }

  /**
   * Runs a guarded communication loop turn with Gemini via Firebase AI Logic.
   * Blocks execution if the kill switch is active, loop protection is locked,
   * or the turn budget ([MultiAgentUiState.maxLoopTurns]) has been exceeded.
   */
  fun sendAgentPrompt(
    prompt: String,
    source: String = "USER",
  ) {
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty()) return

    if (CommandLoopGuardrailEngine.isEmergencyStopCommand(cleanPrompt)) {
      engageKillSwitch("Emergency stop command received: $cleanPrompt")
      return
    }

    val snapshot = _uiState.value
    if (snapshot.killSwitchEngaged) {
      val msg = "কিল সুইচ সক্রিয় আছে; Gemini কল স্থগিত করা হয়েছে।"
      _uiState.update {
        it.copy(
          aiState = AiResponseState.Error(msg),
          lastGuardDecisionText = "KILL_SWITCH: $msg",
        )
      }
      appendMessage(AgentChannelRole.GUARD, msg, isBlocked = true)
      return
    }

    if (snapshot.loopGuardrailState.status == LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED) {
      val reason =
        snapshot.loopGuardrailState.activeIncident?.reasonBn
          ?: "লুপ গার্ড লকড আছে। এগিয়ে যেতে Manual Override প্রয়োজন।"
      recordTelemetry(latencyMs = 0L, succeeded = false, source = "LoopGuard", isLoopTrigger = true)
      _uiState.update {
        it.copy(
          aiState = AiResponseState.Error(reason),
          lastGuardDecisionText = "LOOP_LOCK: $reason",
        )
      }
      appendMessage(AgentChannelRole.GUARD, reason, isBlocked = true)
      return
    }

    if (snapshot.activeLoopTurnCount >= snapshot.maxLoopTurns) {
      val msg =
        "এজেন্ট কমিউনিকেশন লুপের সর্বোচ্চ সীমা (${snapshot.maxLoopTurns} টার্ন) পূর্ণ হয়েছে। নতুন সেশন শুরু করতে রিসেট করুন।"
      recordTelemetry(latencyMs = 0L, succeeded = false, source = "TurnBudget", isLoopTrigger = true)
      AuditLogger.log("MultiAgentViewModel", msg, AuditSeverity.BLOCKED)
      _uiState.update {
        it.copy(
          aiState = AiResponseState.Error(msg),
          lastGuardDecisionText = "LOOP_BUDGET_EXCEEDED: $msg",
        )
      }
      appendMessage(AgentChannelRole.GUARD, msg, isBlocked = true)
      return
    }

    val loopDecision =
      loopGuardrail.evaluateAndRecord(
        rawCommand = cleanPrompt,
        category = "CHAT",
        source = source,
      )
    if (loopDecision is LoopGuardrailDecision.BlockedRequiresOverride) {
      val reason = loopDecision.incident.reasonBn
      recordTelemetry(latencyMs = 0L, succeeded = false, source = "LoopGuard", isLoopTrigger = true)
      _uiState.update {
        it.copy(
          aiState = AiResponseState.Error(reason),
          lastGuardDecisionText = "LOOP_LOCK: $reason",
        )
      }
      appendMessage(AgentChannelRole.GUARD, reason, isBlocked = true)
      return
    }

    val userTurnId = messageIdGen.getAndIncrement()
    val assistantTurnId = messageIdGen.getAndIncrement()
    appendMessage(AgentChannelRole.USER, cleanPrompt)
    appendMessage(AgentChannelRole.PLANNER, "Forwarding turn ${snapshot.activeLoopTurnCount + 1}/${snapshot.maxLoopTurns} to Gemini.")

    _uiState.update { state ->
      state.copy(
        activeLoopTurnCount = state.activeLoopTurnCount + 1,
        isLoopRunning = true,
        aiState = AiResponseState.Loading,
        lastGuardDecisionText = "ALLOWED: Gemini turn ${state.activeLoopTurnCount + 1}/${state.maxLoopTurns}",
        chatTurns =
          state.chatTurns +
            AiChatTurn(id = userTurnId, isUser = true, text = cleanPrompt) +
            AiChatTurn(id = assistantTurnId, isUser = false, text = ""),
      )
    }

    activeAiJob?.cancel()
    activeAiJob =
      viewModelScope.launch {
        val configSnapshot = _uiState.value.guardConfig.normalized()
        val maxAttempts = configSnapshot.maxRetryCount + 1
        val timeoutMs = configSnapshot.commandTimeoutSeconds * 1_000L
        val promptStartNs = System.nanoTime()

        for (attempt in 1..maxAttempts) {
          try {
            val latestState = _uiState.value
            if (latestState.killSwitchEngaged) {
              _uiState.update { it.copy(isLoopRunning = false) }
              return@launch
            }
            val resolvedPersona =
              latestState.activePersona.resolve(latestState.personaOverrides[latestState.activePersona])
            val reply =
              withTimeout(timeoutMs) {
                geminiGateway.streamReplyWithTuning(
                  userMessage = cleanPrompt,
                  persona = latestState.activePersona,
                  userName = latestState.userName,
                  pinnedMemory = latestState.pinnedMemory,
                  currentPackage = latestState.activePackage,
                  busyModeEnabled = latestState.busyModeEnabled,
                  toneDirectiveOverride =
                    if (resolvedPersona.isCustomized) resolvedPersona.toneDirective else null,
                  promptPrefixOverride =
                    if (resolvedPersona.isCustomized) resolvedPersona.prefix else null,
                  onPartialText = { partial ->
                    _uiState.update { state ->
                      state.copy(
                        aiState = AiResponseState.Streaming(partial),
                        chatTurns =
                          state.chatTurns.map { turn ->
                            if (turn.id == assistantTurnId) turn.copy(text = partial) else turn
                          },
                      )
                    }
                  },
                )
              }

            val totalElapsedMs = (System.nanoTime() - promptStartNs) / 1_000_000L
            if (reply.isNotBlank()) {
              recordTelemetry(latencyMs = totalElapsedMs, succeeded = true, source = "Gemini")
              _uiState.update { state ->
                state.copy(
                  isLoopRunning = false,
                  aiState = AiResponseState.Success(reply),
                  chatTurns =
                    state.chatTurns.map { turn ->
                      if (turn.id == assistantTurnId) turn.copy(text = reply) else turn
                    },
                )
              }
              appendMessage(AgentChannelRole.ASSISTANT, reply)
            } else {
              recordTelemetry(latencyMs = totalElapsedMs, succeeded = false, source = "Gemini")
              val emptyErr = "Model returned an empty response."
              _uiState.update { state ->
                state.copy(
                  isLoopRunning = false,
                  aiState = AiResponseState.Error(emptyErr),
                  chatTurns = state.chatTurns.filterNot { it.id == assistantTurnId && it.text.isBlank() },
                )
              }
            }
            return@launch
          } catch (e: TimeoutCancellationException) {
            if (attempt < maxAttempts && !_uiState.value.killSwitchEngaged) {
              val backoff = configSnapshot.retryBackoffMs.toLong() * attempt
              AuditLogger.log(
                source = "MultiAgentViewModel",
                message = "Command timed out after ${configSnapshot.commandTimeoutSeconds}s; retrying (${attempt + 1}/$maxAttempts) in ${backoff}ms.",
                severity = AuditSeverity.INFO,
              )
              appendMessage(
                AgentChannelRole.GUARD,
                "Timeout (${configSnapshot.commandTimeoutSeconds}s). Retrying attempt ${attempt + 1}/$maxAttempts…",
              )
              delay(backoff)
              continue
            }
            logError("Gemini streaming turn timed out", e)
            recordTelemetry(
              latencyMs = (System.nanoTime() - promptStartNs) / 1_000_000L,
              succeeded = false,
              source = "GeminiTimeout",
            )
            val msg = "Gemini request timed out after ${configSnapshot.commandTimeoutSeconds}s ($attempt/$maxAttempts attempts)."
            AuditLogger.log("MultiAgentViewModel", msg, AuditSeverity.BLOCKED)
            _uiState.update { state ->
              state.copy(
                isLoopRunning = false,
                aiState = AiResponseState.Error(msg),
                chatTurns = state.chatTurns.filterNot { it.id == assistantTurnId && it.text.isBlank() },
              )
            }
            appendMessage(AgentChannelRole.GUARD, msg, isBlocked = true)
            return@launch
          } catch (e: CancellationException) {
            _uiState.update { it.copy(isLoopRunning = false) }
            throw e
          } catch (e: Exception) {
            if (attempt < maxAttempts && isRetryableError(e) && !_uiState.value.killSwitchEngaged) {
              val backoff = configSnapshot.retryBackoffMs.toLong() * attempt
              AuditLogger.log(
                source = "MultiAgentViewModel",
                message = "Transient error (${e::class.java.simpleName}); retrying (${attempt + 1}/$maxAttempts) in ${backoff}ms.",
                severity = AuditSeverity.INFO,
              )
              appendMessage(
                AgentChannelRole.GUARD,
                "Transient failure. Retrying attempt ${attempt + 1}/$maxAttempts…",
              )
              delay(backoff)
              continue
            }
            logError("Gemini streaming turn failed", e)
            recordTelemetry(
              latencyMs = (System.nanoTime() - promptStartNs) / 1_000_000L,
              succeeded = false,
              source = "GeminiError",
            )
            val msg = e.localizedMessage ?: "Gemini request failed."
            _uiState.update { state ->
              state.copy(
                isLoopRunning = false,
                aiState = AiResponseState.Error(msg),
                chatTurns = state.chatTurns.filterNot { it.id == assistantTurnId && it.text.isBlank() },
              )
            }
            appendMessage(AgentChannelRole.GUARD, "Gemini error: $msg", isBlocked = true)
            return@launch
          }
        }
      }
  }

  private fun isRetryableError(error: Exception): Boolean {
    if (error is IOException) return true
    val msg = error.message.orEmpty().lowercase()
    return msg.contains("timeout") ||
      msg.contains("deadline") ||
      msg.contains("unavailable") ||
      msg.contains("rate limit") ||
      msg.contains("too many requests") ||
      msg.contains("503") ||
      msg.contains("504") ||
      msg.contains("429")
  }

  /**
   * Performs guarded multimodal image analysis using Firebase AI Logic Gemini.
   */
  fun analyzeImage(
    bitmap: Bitmap,
    prompt: String =
      "এই ছবিটি ভালোভাবে বিশ্লেষণ করো: ভেতরের মূল বস্তু, রঙ এবং কোনো লেখা (OCR) থাকলে তা পরিষ্কারভাবে বাংলায় সংক্ষেপে লিখো।",
  ) {
    if (_uiState.value.killSwitchEngaged) {
      _uiState.update {
        it.copy(aiState = AiResponseState.Error("কিল সুইচ সক্রিয় আছে; ভিশন বিশ্লেষণ বন্ধ।"))
      }
      return
    }
    activeAiJob?.cancel()
    activeAiJob =
      viewModelScope.launch {
        val visionTimeoutSec = _uiState.value.guardConfig.normalized().visionTimeoutSeconds
        _uiState.update { it.copy(isLoopRunning = true, aiState = AiResponseState.Loading) }
        try {
          val result =
            withTimeout(visionTimeoutSec * 1_000L) {
              geminiGateway.analyzeImage(bitmap, prompt)
            }
          if (result.isNotBlank()) {
            _uiState.update { it.copy(isLoopRunning = false, aiState = AiResponseState.Success(result)) }
            appendMessage(AgentChannelRole.ASSISTANT, result)
          } else {
            _uiState.update {
              it.copy(isLoopRunning = false, aiState = AiResponseState.Error("Model returned an empty image analysis."))
            }
          }
        } catch (e: TimeoutCancellationException) {
          logError("Vision analysis timed out", e)
          _uiState.update {
            it.copy(
              isLoopRunning = false,
              aiState = AiResponseState.Error("Image analysis timed out after ${visionTimeoutSec}s. Please try again."),
            )
          }
        } catch (e: CancellationException) {
          _uiState.update { it.copy(isLoopRunning = false) }
          throw e
        } catch (e: Exception) {
          logError("Vision analysis failed", e)
          _uiState.update {
            it.copy(
              isLoopRunning = false,
              aiState = AiResponseState.Error(e.localizedMessage ?: "Image analysis failed."),
            )
          }
        }
      }
  }

  private fun logError(message: String, error: Throwable) {
    runCatching { Log.e(TAG, message, error) }
  }

  fun clearSession() {
    activeAiJob?.cancel()
    activeAiJob = null
    geminiGateway.clearHistory()
    loopGuardrail.resetWindowOnly()
    _uiState.update { state ->
      state.copy(
        activeLoopTurnCount = 0,
        isLoopRunning = false,
        aiState = AiResponseState.Idle,
        chatTurns = emptyList(),
        communicationLog = emptyList(),
        lastGuardDecisionText = "Session cleared.",
      )
    }
  }

  fun attachTelemetrySink(
    onPersist: (ExecutionTelemetrySample) -> Unit,
    onClear: () -> Unit,
  ) {
    onPersistTelemetry = onPersist
    onClearTelemetry = onClear
  }

  fun detachTelemetrySink() {
    onPersistTelemetry = null
    onClearTelemetry = null
  }

  fun hydrateTelemetrySamples(samples: List<ExecutionTelemetrySample>) {
    if (samples.isEmpty()) return
    _uiState.update { state ->
      val combined =
        (samples + state.telemetrySamples)
          .distinctBy { "${it.timestampMs}|${it.source}|${it.latencyMs}|${it.succeeded}|${it.isLoopTrigger}" }
          .sortedBy { it.timestampMs }
          .takeLast(MAX_TELEMETRY_SAMPLES)
      state.copy(telemetrySamples = combined)
    }
  }

  fun clearTelemetryHistory() {
    _uiState.update { it.copy(telemetrySamples = emptyList()) }
    onClearTelemetry?.invoke()
  }

  private fun recordTelemetry(
    latencyMs: Long,
    succeeded: Boolean,
    source: String,
    isLoopTrigger: Boolean = false,
  ) {
    val sample =
      ExecutionTelemetrySample(
        id = messageIdGen.getAndIncrement(),
        timestampMs = System.currentTimeMillis(),
        latencyMs = latencyMs.coerceAtLeast(0L),
        succeeded = succeeded,
        source = source,
        isLoopTrigger = isLoopTrigger,
      )
    _uiState.update { state ->
      state.copy(telemetrySamples = (state.telemetrySamples + sample).takeLast(MAX_TELEMETRY_SAMPLES))
    }
    onPersistTelemetry?.invoke(sample)
  }

  private fun appendMessage(
    role: AgentChannelRole,
    content: String,
    isBlocked: Boolean = false,
  ) {
    val msg =
      AgentLoopMessage(
        id = messageIdGen.getAndIncrement(),
        role = role,
        content = content,
        isBlocked = isBlocked,
      )
    _uiState.update { state ->
      state.copy(communicationLog = (state.communicationLog + msg).takeLast(MAX_HISTORY_ENTRIES))
    }
  }

  companion object {
    fun provideFactory(
      actionGuard: ActionGuard = ActionGuard.shared,
      loopGuardrail: CommandLoopGuardrailEngine = CommandLoopGuardrailEngine.shared,
      geminiGateway: GeminiAgentGateway = FirebaseGeminiAgentGateway(),
      maxLoopTurnsDefault: Int = DEFAULT_MAX_LOOP_TURNS,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        MultiAgentViewModel(
          actionGuard = actionGuard,
          loopGuardrail = loopGuardrail,
          geminiGateway = geminiGateway,
          maxLoopTurnsDefault = maxLoopTurnsDefault,
        )
      }
    }
  }
}
