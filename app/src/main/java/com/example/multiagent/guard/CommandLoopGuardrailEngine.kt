package com.example.multiagent.guard

import com.example.multiagent.AuditLogger
import com.example.multiagent.AuditSeverity
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LoopPatternType(val labelBn: String, val codeEn: String) {
  IDENTICAL_CONSECUTIVE("একই কমান্ডের অবিরাম পুনরাবৃত্তি", "CONSECUTIVE_REPEAT"),
  ALTERNATING_CYCLE("চক্রাকার (Ping-Pong) কমান্ড লুপ", "ALTERNATING_CYCLE"),
  RUNAWAY_BURST("অতি দ্রুত ও অবিরাম কমান্ড বার্স্ট", "RUNAWAY_BURST"),
  SELF_FEEDBACK_REENTRY("প্রতিধ্বনি বা স্বয়ংক্রিয় পুনঃপ্রবেশ লুপ", "SELF_FEEDBACK_LOOP"),
}

enum class LoopGuardrailStatus {
  MONITORING,
  LOCKED_OVERRIDE_REQUIRED,
}

data class CommandExecutionTrace(
  val signature: String,
  val displayCommand: String,
  val source: String,
  val timestampMs: Long,
)

data class LoopDetectionIncident(
  val id: String,
  val pattern: LoopPatternType,
  val offendingSignature: String,
  val offendingDisplay: String,
  val repeatCount: Int,
  val detectedAtMs: Long,
  val reasonBn: String,
  val recentSequence: List<String>,
)

data class LoopGuardrailUiState(
  val status: LoopGuardrailStatus = LoopGuardrailStatus.MONITORING,
  val activeIncident: LoopDetectionIncident? = null,
  val totalLoopsPrevented: Int = 0,
  val totalOverridesApplied: Int = 0,
  val windowCommandCount: Int = 0,
  val lastCheckedSignature: String? = null,
  val lastOverrideAtMs: Long? = null,
  val lastOverrideNoteBn: String? = null,
) {
  val isLocked: Boolean
    get() = status == LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED
}

sealed class LoopGuardrailDecision {
  data class Allowed(
    val normalizedSignature: String,
    val consecutiveCount: Int,
    val windowCount: Int,
  ) : LoopGuardrailDecision()

  data class BlockedRequiresOverride(
    val incident: LoopDetectionIncident,
    val isNewlyTripped: Boolean,
  ) : LoopGuardrailDecision()
}

/**
 * Unified guardrail engine that detects infinite command execution loops
 * (consecutive repeats, A->B->A->B / A->B->C oscillating cycles, rapid runaway bursts,
 * and sub-second self-feedback re-entries) and latches execution into a locked state
 * requiring an explicit manual UI override.
 */
class CommandLoopGuardrailEngine(
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private var maxConsecutiveIdentical: Int = 4,
  private val consecutiveWindowMs: Long = 20_000L,
  private val cycleWindowMs: Long = 30_000L,
  private var maxBurstCommands: Int = 10,
  private var burstWindowMs: Long = 5_000L,
  private var minFeedbackIntervalMs: Long = 350L,
  private var maxQuickReentries: Int = 2,
  private val auditSink: ((source: String, message: String, severity: String) -> Unit)? = null,
) {
  companion object {
    val shared: CommandLoopGuardrailEngine by lazy { CommandLoopGuardrailEngine() }

    private val EMERGENCY_STOP_TOKENS =
      setOf("stop", "থামো", "kill", "terminate", "সব বন্ধ")

    fun normalizeSignature(rawCommand: String, category: String = "CMD"): String {
      val clean =
        rawCommand
          .trim()
          .lowercase(Locale.ROOT)
          .replace(Regex("[।,?!.;:\"'`]+"), " ")
          .replace(Regex("\\s+"), " ")
          .trim()
      val prefix = category.trim().uppercase(Locale.ROOT).ifBlank { "CMD" }
      return "$prefix:$clean"
    }

    fun isEmergencyStopCommand(rawCommand: String): Boolean {
      val lower = rawCommand.trim().lowercase(Locale.ROOT)
      return lower in EMERGENCY_STOP_TOKENS ||
        lower.contains("সব বন্ধ") ||
        lower.contains("kill switch")
    }
  }

  private val history = ArrayDeque<CommandExecutionTrace>()
  private var quickReentryCount = 0
  private var externalAuditCallback:
    ((source: String, message: String, severity: String) -> Unit)? =
    null

  private val _uiState = MutableStateFlow(LoopGuardrailUiState())
  val uiState: StateFlow<LoopGuardrailUiState> = _uiState.asStateFlow()

  @Synchronized
  fun setAuditCallback(
    callback: ((source: String, message: String, severity: String) -> Unit)?
  ) {
    externalAuditCallback = callback
  }

  @Synchronized
  fun updateConfig(config: AgentGuardConfig, logAudit: Boolean = false) {
    val n = config.normalized()
    maxConsecutiveIdentical = n.maxConsecutiveIdentical
    maxBurstCommands = n.maxBurstCommands
    burstWindowMs = n.burstWindowSeconds * 1_000L
    minFeedbackIntervalMs = n.minFeedbackIntervalMs.toLong()
    maxQuickReentries = n.maxQuickReentries
    if (logAudit) {
      emitAudit(
        source = "LoopGuardrail",
        message =
          "Thresholds updated: consecutive=${n.maxConsecutiveIdentical}, burst=${n.maxBurstCommands}/${n.burstWindowSeconds}s, feedback=${n.minFeedbackIntervalMs}ms, reentries=${n.maxQuickReentries}",
        severity = AuditSeverity.INFO,
      )
    }
  }

  @Synchronized
  fun evaluateAndRecord(
    rawCommand: String,
    category: String = "CMD",
    source: String = "USER",
  ): LoopGuardrailDecision {
    val trimmed = rawCommand.trim()
    if (trimmed.isEmpty()) {
      return LoopGuardrailDecision.Allowed(
        normalizedSignature = "${category.uppercase(Locale.ROOT)}:",
        consecutiveCount = 0,
        windowCount = history.size,
      )
    }

    // Emergency Stop / Kill Switch is never blocked by the loop guardrail.
    if (isEmergencyStopCommand(trimmed)) {
      return LoopGuardrailDecision.Allowed(
        normalizedSignature = normalizeSignature(trimmed, category),
        consecutiveCount = 0,
        windowCount = history.size,
      )
    }

    val currentState = _uiState.value
    if (currentState.status == LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED) {
      val existingIncident =
        currentState.activeIncident
          ?: LoopDetectionIncident(
            id = UUID.randomUUID().toString(),
            pattern = LoopPatternType.IDENTICAL_CONSECUTIVE,
            offendingSignature = normalizeSignature(trimmed, category),
            offendingDisplay = trimmed,
            repeatCount = maxConsecutiveIdentical,
            detectedAtMs = clockMs(),
            reasonBn =
              "অবিরাম কমান্ড লুপ শনাক্ত হওয়ায় সিস্টেম লকড। এগিয়ে যেতে Manual Override প্রয়োজন।",
            recentSequence = history.takeLast(6).map { it.displayCommand },
          )
      return LoopGuardrailDecision.BlockedRequiresOverride(
        incident = existingIncident,
        isNewlyTripped = false,
      )
    }

    val now = clockMs()
    val maxRetentionWindow = maxOf(consecutiveWindowMs, cycleWindowMs, burstWindowMs)
    while (history.isNotEmpty() && (now - history.first().timestampMs) > maxRetentionWindow) {
      history.removeFirst()
    }

    val signature = normalizeSignature(trimmed, category)
    val trace =
      CommandExecutionTrace(
        signature = signature,
        displayCommand = trimmed,
        source = source,
        timestampMs = now,
      )

    // 1. Sub-second self-feedback re-entry detection (e.g., TTS feedback re-triggering mic STT)
    val previousSame = history.lastOrNull()
    if (
      previousSame != null &&
        previousSame.signature == signature &&
        (now - previousSame.timestampMs) in 0L until minFeedbackIntervalMs
    ) {
      quickReentryCount++
      if (quickReentryCount >= maxQuickReentries) {
        val incident =
          tripLock(
            pattern = LoopPatternType.SELF_FEEDBACK_REENTRY,
            signature = signature,
            displayCommand = trimmed,
            repeatCount = quickReentryCount + 1,
            nowMs = now,
            reasonBn =
              "অতি স্বল্প সময়ে (${minFeedbackIntervalMs}ms-এর কমে) একই কমান্ড '$trimmed' বারবার পুনঃপ্রবেশ করছে। অসীম ফিডব্যাক লুপ ঠেকাতে Manual Override প্রয়োজন।",
            candidateTrace = trace,
          )
        return LoopGuardrailDecision.BlockedRequiresOverride(
          incident = incident,
          isNewlyTripped = true,
        )
      }
    } else {
      quickReentryCount = 0
    }

    // 2. Consecutive identical command loop detection
    var consecutiveSame = 1
    for (i in history.indices.reversed()) {
      val item = history[i]
      if (now - item.timestampMs > consecutiveWindowMs) break
      if (item.signature == signature) {
        consecutiveSame++
      } else {
        break
      }
    }
    if (consecutiveSame >= maxConsecutiveIdentical) {
      val incident =
        tripLock(
          pattern = LoopPatternType.IDENTICAL_CONSECUTIVE,
          signature = signature,
          displayCommand = trimmed,
          repeatCount = consecutiveSame,
          nowMs = now,
          reasonBn =
            "'$trimmed' কমান্ডটি পরপর $consecutiveSame বার পুনরাবৃত্তি হয়েছে। অসীম লুপ থামাতে Manual Override প্রয়োজন।",
          candidateTrace = trace,
        )
      return LoopGuardrailDecision.BlockedRequiresOverride(
        incident = incident,
        isNewlyTripped = true,
      )
    }

    // 3. Oscillating / alternating cycle detection (e.g. A -> B -> A -> B or A -> B -> C -> A -> B -> C)
    val recentCycleWindow =
      history.filter { (now - it.timestampMs) <= cycleWindowMs } + trace
    val detectedCyclePeriod = detectRepeatingCyclePeriod(recentCycleWindow)
    if (detectedCyclePeriod != null) {
      val cycleLabels =
        recentCycleWindow
          .takeLast(detectedCyclePeriod)
          .joinToString(" -> ") { it.displayCommand }
      val incident =
        tripLock(
          pattern = LoopPatternType.ALTERNATING_CYCLE,
          signature = recentCycleWindow.takeLast(detectedCyclePeriod).joinToString("|") { it.signature },
          displayCommand = cycleLabels,
          repeatCount = 2,
          nowMs = now,
          reasonBn =
            "চক্রাকার কমান্ড লুপ শনাক্ত হয়েছে ($cycleLabels)। স্বয়ংক্রিয় লুপ বন্ধ করতে Manual Override প্রয়োজন।",
          candidateTrace = trace,
        )
      return LoopGuardrailDecision.BlockedRequiresOverride(
        incident = incident,
        isNewlyTripped = true,
      )
    }

    // 4. Rapid runaway burst detection (many commands fired within burstWindowMs)
    val burstCount = history.count { (now - it.timestampMs) <= burstWindowMs } + 1
    if (burstCount >= maxBurstCommands) {
      val incident =
        tripLock(
          pattern = LoopPatternType.RUNAWAY_BURST,
          signature = signature,
          displayCommand = trimmed,
          repeatCount = burstCount,
          nowMs = now,
          reasonBn =
            "${burstWindowMs / 1000} সেকেন্ডের মধ্যে $burstCount টি দ্রুত কমান্ড শনাক্ত হয়েছে। Runaway লুপ থামাতে Manual Override প্রয়োজন।",
          candidateTrace = trace,
        )
      return LoopGuardrailDecision.BlockedRequiresOverride(
        incident = incident,
        isNewlyTripped = true,
      )
    }

    history.addLast(trace)
    _uiState.value =
      currentState.copy(
        windowCommandCount = history.size,
        lastCheckedSignature = signature,
      )
    return LoopGuardrailDecision.Allowed(
      normalizedSignature = signature,
      consecutiveCount = consecutiveSame,
      windowCount = history.size,
    )
  }

  /**
   * Explicitly unlocks the guardrail after an infinite loop detection.
   * Must only be invoked by deliberate human UI interaction (not automated/voice loops).
   */
  @Synchronized
  fun applyManualOverride(
    operatorNoteBn: String = "ব্যবহারকারী নিজে Manual Override দিয়ে লুপ গার্ড আনলক করেছেন।",
  ) {
    val prev = _uiState.value
    val now = clockMs()
    val resolvedIncident = prev.activeIncident
    history.clear()
    quickReentryCount = 0

    _uiState.value =
      prev.copy(
        status = LoopGuardrailStatus.MONITORING,
        activeIncident = null,
        totalOverridesApplied = prev.totalOverridesApplied + 1,
        windowCommandCount = 0,
        lastOverrideAtMs = now,
        lastOverrideNoteBn = operatorNoteBn,
      )

    val auditMsg =
      if (resolvedIncident != null) {
        "[LOOP_OVERRIDE] Manual Override applied for ${resolvedIncident.pattern.codeEn} (${resolvedIncident.offendingDisplay}): $operatorNoteBn"
      } else {
        "[LOOP_OVERRIDE] Manual Override & loop window reset: $operatorNoteBn"
      }
    emitAudit("LoopGuardrail", auditMsg, AuditSeverity.INFO)
  }

  /**
   * Clears rolling command tracking while keeping Monitoring active.
   */
  @Synchronized
  fun resetWindowOnly() {
    history.clear()
    quickReentryCount = 0
    _uiState.value =
      _uiState.value.copy(
        windowCommandCount = 0,
        lastCheckedSignature = null,
      )
  }

  private fun detectRepeatingCyclePeriod(traces: List<CommandExecutionTrace>): Int? {
    for (period in 2..3) {
      val needed = period * 2
      if (traces.size >= needed) {
        val tail = traces.takeLast(needed)
        val firstHalf = tail.subList(0, period).map { it.signature }
        val secondHalf = tail.subList(period, needed).map { it.signature }
        if (firstHalf == secondHalf && firstHalf.distinct().size > 1) {
          return period
        }
      }
    }
    return null
  }

  private fun tripLock(
    pattern: LoopPatternType,
    signature: String,
    displayCommand: String,
    repeatCount: Int,
    nowMs: Long,
    reasonBn: String,
    candidateTrace: CommandExecutionTrace,
  ): LoopDetectionIncident {
    val recentSeq = (history.takeLast(5) + candidateTrace).map { it.displayCommand }
    val incident =
      LoopDetectionIncident(
        id = UUID.randomUUID().toString(),
        pattern = pattern,
        offendingSignature = signature,
        offendingDisplay = displayCommand,
        repeatCount = repeatCount,
        detectedAtMs = nowMs,
        reasonBn = reasonBn,
        recentSequence = recentSeq,
      )
    val prev = _uiState.value
    _uiState.value =
      prev.copy(
        status = LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED,
        activeIncident = incident,
        totalLoopsPrevented = prev.totalLoopsPrevented + 1,
        windowCommandCount = history.size,
        lastCheckedSignature = signature,
      )
    emitAudit(
      source = "LoopGuardrail",
      message = "[LOOP_GUARD] ${pattern.codeEn} detected — $reasonBn",
      severity = AuditSeverity.CRITICAL,
    )
    return incident
  }

  private fun emitAudit(source: String, message: String, severity: AuditSeverity) {
    AuditLogger.log(source = source, message = message, severity = severity)
    auditSink?.invoke(source, message, severity.name)
    externalAuditCallback?.invoke(source, message, severity.name)
  }
}
