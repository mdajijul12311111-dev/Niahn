package com.example.multiagent.settings

import android.content.Context
import com.example.multiagent.AgentPersona
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.persona.PersonaOverride

class AppPreferences(context: Context) {
  private val prefs =
    runCatching {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      }
      .getOrNull()

  fun isDarkTheme(): Boolean = prefs?.getBoolean(KEY_DARK_THEME, true) ?: true

  fun setDarkTheme(dark: Boolean) {
    prefs?.edit()?.putBoolean(KEY_DARK_THEME, dark)?.apply()
  }

  fun getLanguageTag(): String = prefs?.getString(KEY_LANGUAGE_TAG, "bn-BD") ?: "bn-BD"

  fun setLanguageTag(tag: String) {
    prefs?.edit()?.putString(KEY_LANGUAGE_TAG, tag)?.apply()
  }

  fun getSavedNotes(): List<String> {
    val raw = prefs?.getString(KEY_SAVED_NOTES, "").orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split(NOTE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }
  }

  fun saveNotes(notes: List<String>) {
    val encoded = notes.map { it.replace(NOTE_DELIMITER, " ").trim() }.filter { it.isNotEmpty() }
    prefs?.edit()?.putString(KEY_SAVED_NOTES, encoded.joinToString(NOTE_DELIMITER))?.apply()
  }

  fun getUserName(): String = prefs?.getString(KEY_USER_NAME, "").orEmpty()

  fun setUserName(name: String) {
    prefs?.edit()?.putString(KEY_USER_NAME, name.trim())?.apply()
  }

  fun getUserBirthday(): String = prefs?.getString(KEY_USER_BIRTHDAY, "").orEmpty()

  fun setUserBirthday(birthday: String) {
    prefs?.edit()?.putString(KEY_USER_BIRTHDAY, birthday.trim())?.apply()
  }

  fun getFavoriteFood(): String = prefs?.getString(KEY_FAVORITE_FOOD, "").orEmpty()

  fun setFavoriteFood(food: String) {
    prefs?.edit()?.putString(KEY_FAVORITE_FOOD, food.trim())?.apply()
  }

  fun getMemoryNote(): String = prefs?.getString(KEY_MEMORY_NOTE, "").orEmpty()

  fun setMemoryNote(note: String) {
    prefs?.edit()?.putString(KEY_MEMORY_NOTE, note.trim())?.apply()
  }

  fun buildMemorySummary(): String {
    return buildList {
        val name = getUserName()
        val birthday = getUserBirthday()
        val food = getFavoriteFood()
        val note = getMemoryNote()
        if (name.isNotBlank()) add("ইউজার নাম: $name")
        if (birthday.isNotBlank()) add("জন্মদিন: $birthday")
        if (food.isNotBlank()) add("পছন্দের খাবার: $food")
        if (note.isNotBlank()) add("বিশেষ তথ্য: $note")
      }
      .joinToString(" | ")
  }

  fun getVoiceProfileName(): String =
    prefs?.getString(KEY_VOICE_PROFILE, "FEMALE") ?: "FEMALE"

  fun setVoiceProfileName(profileName: String) {
    prefs?.edit()?.putString(KEY_VOICE_PROFILE, profileName)?.apply()
  }

  fun getVoiceSpeed(): Float =
    (prefs?.getFloat(KEY_VOICE_SPEED, 1.0f) ?: 1.0f).coerceIn(0.9f, 1.2f)

  fun setVoiceSpeed(speed: Float) {
    prefs?.edit()?.putFloat(KEY_VOICE_SPEED, speed.coerceIn(0.9f, 1.2f))?.apply()
  }

  fun getAmbienceMode(): String =
    prefs?.getString(KEY_AMBIENCE_MODE, "OFF") ?: "OFF"

  fun setAmbienceMode(mode: String) {
    prefs?.edit()?.putString(KEY_AMBIENCE_MODE, mode)?.apply()
  }

  fun getAssistantModeName(): String =
    prefs?.getString(KEY_ASSISTANT_MODE, "COMMAND_ONLY") ?: "COMMAND_ONLY"

  fun setAssistantModeName(modeName: String) {
    prefs?.edit()?.putString(KEY_ASSISTANT_MODE, modeName)?.apply()
  }

  fun getTtsProxyUrl(): String =
    prefs?.getString(KEY_TTS_PROXY_URL, "").orEmpty().trim()

  fun setTtsProxyUrl(url: String) {
    prefs?.edit()?.putString(KEY_TTS_PROXY_URL, url.trim())?.apply()
  }

  fun getCommandTimeoutSec(): Int =
    (prefs?.getInt(KEY_TIMEOUT_COMMAND_SEC, DEFAULT_COMMAND_TIMEOUT_SEC) ?: DEFAULT_COMMAND_TIMEOUT_SEC)
      .coerceIn(3, 30)

  fun setCommandTimeoutSec(seconds: Int) {
    prefs?.edit()?.putInt(KEY_TIMEOUT_COMMAND_SEC, seconds.coerceIn(3, 30))?.apply()
  }

  fun getHangoutTimeoutSec(): Int =
    (prefs?.getInt(KEY_TIMEOUT_HANGOUT_SEC, DEFAULT_HANGOUT_TIMEOUT_SEC) ?: DEFAULT_HANGOUT_TIMEOUT_SEC)
      .coerceIn(30, 600)

  fun setHangoutTimeoutSec(seconds: Int) {
    prefs?.edit()?.putInt(KEY_TIMEOUT_HANGOUT_SEC, seconds.coerceIn(30, 600))?.apply()
  }

  fun getLiveCallTimeoutSec(): Int =
    (prefs?.getInt(KEY_TIMEOUT_LIVE_SEC, DEFAULT_LIVE_TIMEOUT_SEC) ?: DEFAULT_LIVE_TIMEOUT_SEC)
      .coerceIn(60, 1_800)

  fun setLiveCallTimeoutSec(seconds: Int) {
    prefs?.edit()?.putInt(KEY_TIMEOUT_LIVE_SEC, seconds.coerceIn(60, 1_800))?.apply()
  }

  fun getHighTrustThreshold(): Float =
    (prefs?.getFloat(KEY_HIGH_TRUST_THRESHOLD, DEFAULT_HIGH_TRUST) ?: DEFAULT_HIGH_TRUST)
      .coerceIn(0.70f, 0.98f)

  fun setHighTrustThreshold(value: Float) {
    prefs?.edit()?.putFloat(KEY_HIGH_TRUST_THRESHOLD, value.coerceIn(0.70f, 0.98f))?.apply()
  }

  fun getMediumTrustThreshold(): Float =
    (prefs?.getFloat(KEY_MEDIUM_TRUST_THRESHOLD, DEFAULT_MEDIUM_TRUST) ?: DEFAULT_MEDIUM_TRUST)
      .coerceIn(0.50f, 0.90f)

  fun setMediumTrustThreshold(value: Float) {
    prefs?.edit()?.putFloat(KEY_MEDIUM_TRUST_THRESHOLD, value.coerceIn(0.50f, 0.90f))?.apply()
  }

  fun getVoiceLockTtlMinutes(): Int {
    val raw = prefs?.getInt(KEY_VOICE_LOCK_TTL_MIN, DEFAULT_VOICE_LOCK_TTL_MIN) ?: DEFAULT_VOICE_LOCK_TTL_MIN
    return if (raw in ALLOWED_VOICE_LOCK_TTL_MINUTES) raw else DEFAULT_VOICE_LOCK_TTL_MIN
  }

  fun setVoiceLockTtlMinutes(minutes: Int) {
    val safe = if (minutes in ALLOWED_VOICE_LOCK_TTL_MINUTES) minutes else DEFAULT_VOICE_LOCK_TTL_MIN
    prefs?.edit()?.putInt(KEY_VOICE_LOCK_TTL_MIN, safe)?.apply()
  }

  fun getOrbitGameHighScore(): Int =
    (prefs?.getInt(KEY_ORBIT_GAME_HIGH_SCORE, 0) ?: 0).coerceAtLeast(0)

  fun setOrbitGameHighScore(score: Int) {
    val current = getOrbitGameHighScore()
    if (score > current) {
      prefs?.edit()?.putInt(KEY_ORBIT_GAME_HIGH_SCORE, score)?.apply()
    }
  }

  fun getConsolePersonaName(defaultName: String): String =
    prefs?.getString(KEY_CONSOLE_PERSONA, defaultName) ?: defaultName

  fun setConsolePersonaName(personaName: String) {
    prefs?.edit()?.putString(KEY_CONSOLE_PERSONA, personaName)?.apply()
  }

  fun isConsoleVoiceFeedbackEnabled(): Boolean =
    prefs?.getBoolean(KEY_CONSOLE_VOICE_FEEDBACK, true) ?: true

  fun setConsoleVoiceFeedbackEnabled(enabled: Boolean) {
    prefs?.edit()?.putBoolean(KEY_CONSOLE_VOICE_FEEDBACK, enabled)?.apply()
  }

  fun getConsoleBlockedPackages(): Set<String>? {
    val stored = prefs?.getStringSet(KEY_CONSOLE_BLOCKED_PACKAGES, null) ?: return null
    return stored.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
  }

  fun setConsoleBlockedPackages(packages: Set<String>) {
    val clean = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    prefs?.edit()?.putStringSet(KEY_CONSOLE_BLOCKED_PACKAGES, HashSet(clean))?.apply()
  }

  fun getAgentGuardConfig(): AgentGuardConfig {
    val defaults = AgentGuardConfig.BALANCED
    val p = prefs ?: return defaults
    return AgentGuardConfig(
        maxConsecutiveIdentical =
          p.getInt(KEY_GUARD_MAX_CONSECUTIVE, defaults.maxConsecutiveIdentical),
        maxBurstCommands = p.getInt(KEY_GUARD_MAX_BURST, defaults.maxBurstCommands),
        burstWindowSeconds = p.getInt(KEY_GUARD_BURST_WINDOW_SEC, defaults.burstWindowSeconds),
        minFeedbackIntervalMs =
          p.getInt(KEY_GUARD_FEEDBACK_INTERVAL_MS, defaults.minFeedbackIntervalMs),
        maxQuickReentries = p.getInt(KEY_GUARD_MAX_REENTRIES, defaults.maxQuickReentries),
        maxLoopTurns = p.getInt(KEY_GUARD_MAX_LOOP_TURNS, defaults.maxLoopTurns),
        maxActionsPerSession = p.getInt(KEY_GUARD_MAX_SESSION_ACTIONS, defaults.maxActionsPerSession),
        actionCooldownMs = p.getInt(KEY_GUARD_ACTION_COOLDOWN_MS, defaults.actionCooldownMs),
        maxRetryCount = p.getInt(KEY_GUARD_MAX_RETRY_COUNT, defaults.maxRetryCount),
        retryBackoffMs = p.getInt(KEY_GUARD_RETRY_BACKOFF_MS, defaults.retryBackoffMs),
        commandTimeoutSeconds =
          p.getInt(KEY_GUARD_COMMAND_TIMEOUT_SEC, defaults.commandTimeoutSeconds),
        visionTimeoutSeconds =
          p.getInt(KEY_GUARD_VISION_TIMEOUT_SEC, defaults.visionTimeoutSeconds),
      )
      .normalized()
  }

  fun setAgentGuardConfig(config: AgentGuardConfig) {
    val n = config.normalized()
    prefs?.edit()
      ?.putInt(KEY_GUARD_MAX_CONSECUTIVE, n.maxConsecutiveIdentical)
      ?.putInt(KEY_GUARD_MAX_BURST, n.maxBurstCommands)
      ?.putInt(KEY_GUARD_BURST_WINDOW_SEC, n.burstWindowSeconds)
      ?.putInt(KEY_GUARD_FEEDBACK_INTERVAL_MS, n.minFeedbackIntervalMs)
      ?.putInt(KEY_GUARD_MAX_REENTRIES, n.maxQuickReentries)
      ?.putInt(KEY_GUARD_MAX_LOOP_TURNS, n.maxLoopTurns)
      ?.putInt(KEY_GUARD_MAX_SESSION_ACTIONS, n.maxActionsPerSession)
      ?.putInt(KEY_GUARD_ACTION_COOLDOWN_MS, n.actionCooldownMs)
      ?.putInt(KEY_GUARD_MAX_RETRY_COUNT, n.maxRetryCount)
      ?.putInt(KEY_GUARD_RETRY_BACKOFF_MS, n.retryBackoffMs)
      ?.putInt(KEY_GUARD_COMMAND_TIMEOUT_SEC, n.commandTimeoutSeconds)
      ?.putInt(KEY_GUARD_VISION_TIMEOUT_SEC, n.visionTimeoutSeconds)
      ?.apply()
  }

  fun getPersonaOverrides(): Map<AgentPersona, PersonaOverride> {
    val p = prefs ?: return emptyMap()
    val result = mutableMapOf<AgentPersona, PersonaOverride>()
    for (persona in AgentPersona.entries) {
      val base = "${KEY_PERSONA_OVERRIDE_PREFIX}${persona.name}_"
      if (!p.getBoolean("${base}enabled", false)) continue
      val defaults = PersonaOverride.fromDefaults(persona)
      val override =
        PersonaOverride(
            pitch = p.getFloat("${base}pitch", defaults.pitch),
            speechRate = p.getFloat("${base}rate", defaults.speechRate),
            prefix = p.getString("${base}prefix", defaults.prefix) ?: defaults.prefix,
            tagline = p.getString("${base}tagline", defaults.tagline) ?: defaults.tagline,
            toneDirective =
              p.getString("${base}tone", defaults.toneDirective) ?: defaults.toneDirective,
            sampleLine = p.getString("${base}sample", defaults.sampleLine) ?: defaults.sampleLine,
          )
          .normalized()
      result[persona] = override
    }
    return result
  }

  fun setPersonaOverride(persona: AgentPersona, override: PersonaOverride) {
    val n = override.normalized()
    val base = "${KEY_PERSONA_OVERRIDE_PREFIX}${persona.name}_"
    prefs?.edit()
      ?.putBoolean("${base}enabled", true)
      ?.putFloat("${base}pitch", n.pitch)
      ?.putFloat("${base}rate", n.speechRate)
      ?.putString("${base}prefix", n.prefix)
      ?.putString("${base}tagline", n.tagline)
      ?.putString("${base}tone", n.toneDirective)
      ?.putString("${base}sample", n.sampleLine)
      ?.apply()
  }

  fun clearPersonaOverride(persona: AgentPersona) {
    val base = "${KEY_PERSONA_OVERRIDE_PREFIX}${persona.name}_"
    prefs?.edit()
      ?.remove("${base}enabled")
      ?.remove("${base}pitch")
      ?.remove("${base}rate")
      ?.remove("${base}prefix")
      ?.remove("${base}tagline")
      ?.remove("${base}tone")
      ?.remove("${base}sample")
      ?.apply()
  }

  companion object {
    private const val PREFS_NAME = "elena_ui_preferences"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_LANGUAGE_TAG = "language_tag"
    private const val KEY_SAVED_NOTES = "saved_notes"
    private const val KEY_USER_NAME = "mem_user_name"
    private const val KEY_USER_BIRTHDAY = "mem_user_birthday"
    private const val KEY_FAVORITE_FOOD = "mem_favorite_food"
    private const val KEY_MEMORY_NOTE = "mem_note"
    private const val KEY_VOICE_PROFILE = "voice_profile"
    private const val KEY_VOICE_SPEED = "voice_speed"
    private const val KEY_AMBIENCE_MODE = "ambience_mode"
    private const val KEY_ASSISTANT_MODE = "assistant_mode"
    private const val KEY_TTS_PROXY_URL = "tts_proxy_url"
    private const val KEY_TIMEOUT_COMMAND_SEC = "timeout_command_sec"
    private const val KEY_TIMEOUT_HANGOUT_SEC = "timeout_hangout_sec"
    private const val KEY_TIMEOUT_LIVE_SEC = "timeout_live_sec"
    private const val KEY_HIGH_TRUST_THRESHOLD = "high_trust_threshold"
    private const val KEY_MEDIUM_TRUST_THRESHOLD = "medium_trust_threshold"
    private const val KEY_VOICE_LOCK_TTL_MIN = "voice_lock_ttl_min"
    private const val KEY_ORBIT_GAME_HIGH_SCORE = "orbit_game_high_score"
    private const val KEY_CONSOLE_PERSONA = "console_persona"
    private const val KEY_CONSOLE_VOICE_FEEDBACK = "console_voice_feedback_enabled"
    private const val KEY_CONSOLE_BLOCKED_PACKAGES = "console_blocked_packages"
    private const val KEY_GUARD_MAX_CONSECUTIVE = "guard_max_consecutive"
    private const val KEY_GUARD_MAX_BURST = "guard_max_burst"
    private const val KEY_GUARD_BURST_WINDOW_SEC = "guard_burst_window_sec"
    private const val KEY_GUARD_FEEDBACK_INTERVAL_MS = "guard_feedback_interval_ms"
    private const val KEY_GUARD_MAX_REENTRIES = "guard_max_reentries"
    private const val KEY_GUARD_MAX_LOOP_TURNS = "guard_max_loop_turns"
    private const val KEY_GUARD_MAX_SESSION_ACTIONS = "guard_max_session_actions"
    private const val KEY_GUARD_ACTION_COOLDOWN_MS = "guard_action_cooldown_ms"
    private const val KEY_GUARD_MAX_RETRY_COUNT = "guard_max_retry_count"
    private const val KEY_GUARD_RETRY_BACKOFF_MS = "guard_retry_backoff_ms"
    private const val KEY_GUARD_COMMAND_TIMEOUT_SEC = "guard_command_timeout_sec"
    private const val KEY_GUARD_VISION_TIMEOUT_SEC = "guard_vision_timeout_sec"
    private const val KEY_PERSONA_OVERRIDE_PREFIX = "persona_override_"
    const val DEFAULT_COMMAND_TIMEOUT_SEC = 6
    const val DEFAULT_HANGOUT_TIMEOUT_SEC = 180
    const val DEFAULT_LIVE_TIMEOUT_SEC = 600
    const val DEFAULT_HIGH_TRUST = 0.85f
    const val DEFAULT_MEDIUM_TRUST = 0.68f
    const val DEFAULT_VOICE_LOCK_TTL_MIN = 15
    val ALLOWED_VOICE_LOCK_TTL_MINUTES = setOf(0, 5, 15, 30)
    private const val NOTE_DELIMITER = "\u001F"
  }
}
