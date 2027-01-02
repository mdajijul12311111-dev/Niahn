package com.example.multiagent.persona

import com.example.multiagent.AgentPersona

/**
 * Operator-customized voice synthesis parameters, prompt/vocal prefix, sample line,
 * tagline, and system response tone directive for an [AgentPersona].
 */
data class PersonaOverride(
  val pitch: Float,
  val speechRate: Float,
  val prefix: String,
  val tagline: String,
  val toneDirective: String,
  val sampleLine: String,
) {
  fun normalized(): PersonaOverride =
    copy(
      pitch = pitch.coerceIn(MIN_PITCH, MAX_PITCH),
      speechRate = speechRate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE),
      prefix = prefix.take(MAX_PREFIX_LENGTH),
      tagline = tagline.trim().take(MAX_TAGLINE_LENGTH),
      toneDirective = toneDirective.trim().take(MAX_TONE_LENGTH),
      sampleLine = sampleLine.trim().take(MAX_SAMPLE_LENGTH),
    )

  companion object {
    const val MIN_PITCH = 0.50f
    const val MAX_PITCH = 1.80f
    const val MIN_SPEECH_RATE = 0.60f
    const val MAX_SPEECH_RATE = 1.60f
    const val MAX_PREFIX_LENGTH = 120
    const val MAX_TAGLINE_LENGTH = 60
    const val MAX_TONE_LENGTH = 280
    const val MAX_SAMPLE_LENGTH = 200

    fun fromDefaults(persona: AgentPersona): PersonaOverride =
      PersonaOverride(
        pitch = persona.pitch,
        speechRate = persona.speechRate,
        prefix = persona.prefix,
        tagline = persona.tagline,
        toneDirective = defaultToneDirective(persona),
        sampleLine = persona.sampleLine,
      )
  }
}

data class ResolvedPersonaConfig(
  val persona: AgentPersona,
  val pitch: Float,
  val speechRate: Float,
  val prefix: String,
  val tagline: String,
  val toneDirective: String,
  val sampleLine: String,
  val isCustomized: Boolean,
) {
  fun toOverride(): PersonaOverride =
    PersonaOverride(
      pitch = pitch,
      speechRate = speechRate,
      prefix = prefix,
      tagline = tagline,
      toneDirective = toneDirective,
      sampleLine = sampleLine,
    ).normalized()
}

fun defaultToneDirective(persona: AgentPersona): String =
  when (persona) {
    AgentPersona.VILLAIN ->
      "Adopt a dramatic, commanding villain-style flair (keep answers helpful and safe)."
    AgentPersona.CUTE_ROMANTIC ->
      "Adopt a warm, gentle, affectionate tone."
    AgentPersona.CALM_STRATEGIST ->
      "Adopt a calm, steady, analytical tone."
    AgentPersona.ENERGETIC_SCOUT ->
      "Adopt a bright, upbeat, enthusiastic tone."
  }

fun AgentPersona.resolve(override: PersonaOverride?): ResolvedPersonaConfig {
  val defaults = PersonaOverride.fromDefaults(this)
  val effective = override?.normalized() ?: defaults
  val customized = override != null && effective != defaults.normalized()
  return ResolvedPersonaConfig(
    persona = this,
    pitch = effective.pitch,
    speechRate = effective.speechRate,
    prefix = effective.prefix,
    tagline = effective.tagline.ifBlank { defaults.tagline },
    toneDirective = effective.toneDirective.ifBlank { defaults.toneDirective },
    sampleLine = effective.sampleLine.ifBlank { defaults.sampleLine },
    isCustomized = customized,
  )
}

enum class TonePreset(val label: String, val directive: String) {
  COMMANDING("Commanding", "Adopt a crisp, authoritative, commanding tone with decisive action summaries."),
  WARM("Warm", "Adopt a warm, supportive, empathetic tone while staying clear and helpful."),
  ANALYTICAL("Analytical", "Adopt a calm, structured, analytical tone focused on facts and safety."),
  ENERGETIC("Energetic", "Adopt an upbeat, high-energy, motivating tone with punchy responses."),
  CONCISE("Concise", "Reply with extreme brevity—bullet points and direct confirmations only."),
  PLAYFUL("Playful", "Adopt a light, witty, playful tone while keeping every command safe."),
}
