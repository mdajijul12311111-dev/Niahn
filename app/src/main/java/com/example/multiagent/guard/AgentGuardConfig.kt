package com.example.multiagent.guard

/**
 * Runtime-configurable thresholds for infinite-loop detection, retry policy,
 * and agent command execution timeouts. All fields are clamped via [normalized].
 */
data class AgentGuardConfig(
  val maxConsecutiveIdentical: Int = 4,
  val maxBurstCommands: Int = 10,
  val burstWindowSeconds: Int = 5,
  val minFeedbackIntervalMs: Int = 350,
  val maxQuickReentries: Int = 2,
  val maxLoopTurns: Int = 6,
  val maxActionsPerSession: Int = 15,
  val actionCooldownMs: Int = 600,
  val maxRetryCount: Int = 2,
  val retryBackoffMs: Int = 800,
  val commandTimeoutSeconds: Int = 25,
  val visionTimeoutSeconds: Int = 35,
) {
  fun normalized(): AgentGuardConfig =
    copy(
      maxConsecutiveIdentical = maxConsecutiveIdentical.coerceIn(MIN_CONSECUTIVE, MAX_CONSECUTIVE),
      maxBurstCommands = maxBurstCommands.coerceIn(MIN_BURST_COMMANDS, MAX_BURST_COMMANDS),
      burstWindowSeconds = burstWindowSeconds.coerceIn(MIN_BURST_WINDOW_SEC, MAX_BURST_WINDOW_SEC),
      minFeedbackIntervalMs =
        minFeedbackIntervalMs.coerceIn(MIN_FEEDBACK_INTERVAL_MS, MAX_FEEDBACK_INTERVAL_MS),
      maxQuickReentries = maxQuickReentries.coerceIn(MIN_QUICK_REENTRIES, MAX_QUICK_REENTRIES),
      maxLoopTurns = maxLoopTurns.coerceIn(MIN_LOOP_TURNS, MAX_LOOP_TURNS),
      maxActionsPerSession = maxActionsPerSession.coerceIn(MIN_SESSION_ACTIONS, MAX_SESSION_ACTIONS),
      actionCooldownMs = actionCooldownMs.coerceIn(MIN_ACTION_COOLDOWN_MS, MAX_ACTION_COOLDOWN_MS),
      maxRetryCount = maxRetryCount.coerceIn(MIN_RETRY_COUNT, MAX_RETRY_COUNT),
      retryBackoffMs = retryBackoffMs.coerceIn(MIN_RETRY_BACKOFF_MS, MAX_RETRY_BACKOFF_MS),
      commandTimeoutSeconds =
        commandTimeoutSeconds.coerceIn(MIN_COMMAND_TIMEOUT_SEC, MAX_COMMAND_TIMEOUT_SEC),
      visionTimeoutSeconds =
        visionTimeoutSeconds.coerceIn(MIN_VISION_TIMEOUT_SEC, MAX_VISION_TIMEOUT_SEC),
    )

  /**
   * Computes a normalized strictness score in `[0f, 1f]` where `1f` is tightest protection
   * and `0f` is most permissive, used by the configuration screen gauge.
   */
  fun strictnessScore(): Float {
    val n = normalized()
    val consecScore =
      1f - ((n.maxConsecutiveIdentical - MIN_CONSECUTIVE).toFloat() / (MAX_CONSECUTIVE - MIN_CONSECUTIVE))
    val burstScore =
      1f - ((n.maxBurstCommands - MIN_BURST_COMMANDS).toFloat() / (MAX_BURST_COMMANDS - MIN_BURST_COMMANDS))
    val turnsScore =
      1f - ((n.maxLoopTurns - MIN_LOOP_TURNS).toFloat() / (MAX_LOOP_TURNS - MIN_LOOP_TURNS))
    val retryScore =
      1f - ((n.maxRetryCount - MIN_RETRY_COUNT).toFloat() / (MAX_RETRY_COUNT - MIN_RETRY_COUNT))
    val timeoutScore =
      1f - ((n.commandTimeoutSeconds - MIN_COMMAND_TIMEOUT_SEC).toFloat() /
        (MAX_COMMAND_TIMEOUT_SEC - MIN_COMMAND_TIMEOUT_SEC))
    val actionsScore =
      1f - ((n.maxActionsPerSession - MIN_SESSION_ACTIONS).toFloat() /
        (MAX_SESSION_ACTIONS - MIN_SESSION_ACTIONS))
    return ((consecScore + burstScore + turnsScore + retryScore + timeoutScore + actionsScore) / 6f)
      .coerceIn(0f, 1f)
  }

  companion object {
    const val MIN_CONSECUTIVE = 2
    const val MAX_CONSECUTIVE = 10
    const val MIN_BURST_COMMANDS = 4
    const val MAX_BURST_COMMANDS = 25
    const val MIN_BURST_WINDOW_SEC = 2
    const val MAX_BURST_WINDOW_SEC = 20
    const val MIN_FEEDBACK_INTERVAL_MS = 100
    const val MAX_FEEDBACK_INTERVAL_MS = 1_500
    const val MIN_QUICK_REENTRIES = 1
    const val MAX_QUICK_REENTRIES = 5
    const val MIN_LOOP_TURNS = 1
    const val MAX_LOOP_TURNS = 20
    const val MIN_SESSION_ACTIONS = 5
    const val MAX_SESSION_ACTIONS = 60
    const val MIN_ACTION_COOLDOWN_MS = 100
    const val MAX_ACTION_COOLDOWN_MS = 2_500
    const val MIN_RETRY_COUNT = 0
    const val MAX_RETRY_COUNT = 5
    const val MIN_RETRY_BACKOFF_MS = 200
    const val MAX_RETRY_BACKOFF_MS = 3_000
    const val MIN_COMMAND_TIMEOUT_SEC = 3
    const val MAX_COMMAND_TIMEOUT_SEC = 60
    const val MIN_VISION_TIMEOUT_SEC = 10
    const val MAX_VISION_TIMEOUT_SEC = 90

    val BALANCED = AgentGuardConfig()

    val STRICT =
      AgentGuardConfig(
        maxConsecutiveIdentical = 3,
        maxBurstCommands = 6,
        burstWindowSeconds = 8,
        minFeedbackIntervalMs = 500,
        maxQuickReentries = 1,
        maxLoopTurns = 4,
        maxActionsPerSession = 10,
        actionCooldownMs = 1_000,
        maxRetryCount = 1,
        retryBackoffMs = 600,
        commandTimeoutSeconds = 15,
        visionTimeoutSeconds = 25,
      )

    val HIGH_THROUGHPUT =
      AgentGuardConfig(
        maxConsecutiveIdentical = 6,
        maxBurstCommands = 16,
        burstWindowSeconds = 4,
        minFeedbackIntervalMs = 200,
        maxQuickReentries = 3,
        maxLoopTurns = 12,
        maxActionsPerSession = 30,
        actionCooldownMs = 300,
        maxRetryCount = 3,
        retryBackoffMs = 1_000,
        commandTimeoutSeconds = 45,
        visionTimeoutSeconds = 60,
      )
  }
}

enum class GuardrailPreset(val config: AgentGuardConfig) {
  STRICT(AgentGuardConfig.STRICT),
  BALANCED(AgentGuardConfig.BALANCED),
  HIGH_THROUGHPUT(AgentGuardConfig.HIGH_THROUGHPUT);

  companion object {
    fun matching(config: AgentGuardConfig): GuardrailPreset? {
      val normalized = config.normalized()
      return entries.firstOrNull { it.config == normalized }
    }
  }
}
