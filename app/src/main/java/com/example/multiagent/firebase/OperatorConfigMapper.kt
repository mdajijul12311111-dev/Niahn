package com.example.multiagent.firebase

import com.example.multiagent.AgentPersona
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.persona.PersonaOverride

data class DecodedOperatorConfig(
  val activePersona: AgentPersona,
  val guardConfig: AgentGuardConfig,
  val personaOverrides: Map<AgentPersona, PersonaOverride>,
)

/**
 * Pure mapper converting between strongly typed operator console config models
 * and the zero-trust Firestore map schema at `users/{userId}/console_config/operator`.
 */
object OperatorConfigMapper {

  fun guardConfigToMap(config: AgentGuardConfig): Map<String, Long> {
    val n = config.normalized()
    return mapOf(
      "maxConsecutiveIdentical" to n.maxConsecutiveIdentical.toLong(),
      "maxBurstCommands" to n.maxBurstCommands.toLong(),
      "burstWindowSeconds" to n.burstWindowSeconds.toLong(),
      "minFeedbackIntervalMs" to n.minFeedbackIntervalMs.toLong(),
      "maxQuickReentries" to n.maxQuickReentries.toLong(),
      "maxLoopTurns" to n.maxLoopTurns.toLong(),
      "maxActionsPerSession" to n.maxActionsPerSession.toLong(),
      "actionCooldownMs" to n.actionCooldownMs.toLong(),
      "maxRetryCount" to n.maxRetryCount.toLong(),
      "retryBackoffMs" to n.retryBackoffMs.toLong(),
      "commandTimeoutSeconds" to n.commandTimeoutSeconds.toLong(),
      "visionTimeoutSeconds" to n.visionTimeoutSeconds.toLong(),
    )
  }

  fun guardConfigFromMap(map: Map<String, Long>): AgentGuardConfig {
    val d = AgentGuardConfig.BALANCED
    return AgentGuardConfig(
        maxConsecutiveIdentical =
          (map["maxConsecutiveIdentical"] ?: d.maxConsecutiveIdentical.toLong()).toInt(),
        maxBurstCommands = (map["maxBurstCommands"] ?: d.maxBurstCommands.toLong()).toInt(),
        burstWindowSeconds = (map["burstWindowSeconds"] ?: d.burstWindowSeconds.toLong()).toInt(),
        minFeedbackIntervalMs =
          (map["minFeedbackIntervalMs"] ?: d.minFeedbackIntervalMs.toLong()).toInt(),
        maxQuickReentries = (map["maxQuickReentries"] ?: d.maxQuickReentries.toLong()).toInt(),
        maxLoopTurns = (map["maxLoopTurns"] ?: d.maxLoopTurns.toLong()).toInt(),
        maxActionsPerSession =
          (map["maxActionsPerSession"] ?: d.maxActionsPerSession.toLong()).toInt(),
        actionCooldownMs = (map["actionCooldownMs"] ?: d.actionCooldownMs.toLong()).toInt(),
        maxRetryCount = (map["maxRetryCount"] ?: d.maxRetryCount.toLong()).toInt(),
        retryBackoffMs = (map["retryBackoffMs"] ?: d.retryBackoffMs.toLong()).toInt(),
        commandTimeoutSeconds =
          (map["commandTimeoutSeconds"] ?: d.commandTimeoutSeconds.toLong()).toInt(),
        visionTimeoutSeconds =
          (map["visionTimeoutSeconds"] ?: d.visionTimeoutSeconds.toLong()).toInt(),
      )
      .normalized()
  }

  fun personaOverridesToMap(
    overrides: Map<AgentPersona, PersonaOverride>
  ): Map<String, Map<String, Any>> {
    val out = LinkedHashMap<String, Map<String, Any>>()
    for ((persona, raw) in overrides) {
      val n = raw.normalized()
      out[persona.name] =
        mapOf(
          "pitch" to n.pitch.toDouble(),
          "speechRate" to n.speechRate.toDouble(),
          "prefix" to n.prefix,
          "tagline" to n.tagline,
          "toneDirective" to n.toneDirective,
          "sampleLine" to n.sampleLine,
        )
    }
    return out
  }

  fun personaOverridesFromMap(
    rawMap: Map<String, Map<String, Any>>
  ): Map<AgentPersona, PersonaOverride> {
    val out = LinkedHashMap<AgentPersona, PersonaOverride>()
    for ((key, entry) in rawMap) {
      val persona = AgentPersona.entries.firstOrNull { it.name == key } ?: continue
      val defaults = PersonaOverride.fromDefaults(persona)
      val pitch = (entry["pitch"] as? Number)?.toFloat() ?: defaults.pitch
      val rate = (entry["speechRate"] as? Number)?.toFloat() ?: defaults.speechRate
      val prefix = (entry["prefix"] as? String) ?: defaults.prefix
      val tagline = (entry["tagline"] as? String) ?: defaults.tagline
      val tone = (entry["toneDirective"] as? String) ?: defaults.toneDirective
      val sample = (entry["sampleLine"] as? String) ?: defaults.sampleLine
      out[persona] =
        PersonaOverride(
            pitch = pitch,
            speechRate = rate,
            prefix = prefix,
            tagline = tagline,
            toneDirective = tone,
            sampleLine = sample,
          )
          .normalized()
    }
    return out
  }

  fun decode(doc: ConsoleOperatorConfigDoc): DecodedOperatorConfig =
    DecodedOperatorConfig(
      activePersona =
        AgentPersona.entries.firstOrNull { it.name == doc.activePersona }
          ?: AgentPersona.CALM_STRATEGIST,
      guardConfig = guardConfigFromMap(doc.guardConfig),
      personaOverrides = personaOverridesFromMap(doc.personaOverrides),
    )
}
