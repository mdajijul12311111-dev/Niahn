package com.example.multiagent.console

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.multiagent.AgentPersona
import com.example.multiagent.persona.PersonaOverride
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ConsoleTtsStatus {
  INITIALIZING,
  READY,
  FALLBACK,
  UNAVAILABLE,
}

data class ConsoleTtsState(
  val status: ConsoleTtsStatus = ConsoleTtsStatus.INITIALIZING,
  val isSpeaking: Boolean = false,
)

internal fun sanitizeTextForSpeech(raw: String, maxChars: Int = 280): String {
  val cleaned =
    raw.replace(Regex("[*#`~_]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  return if (cleaned.length <= maxChars) cleaned
  else cleaned.take(maxChars).trimEnd() + "…"
}

/**
 * Lifecycle-safe wrapper around Android [TextToSpeech] that configures bn-BD
 * with automatic device-default fallback and applies persona pitch/rate tuning.
 */
class ConsoleTtsController(
  private val context: Context,
  private val isHostActive: () -> Boolean,
) {
  private var textToSpeech: TextToSpeech? = null
  private var isReady = false
  private val _state = MutableStateFlow(ConsoleTtsState())
  val state: StateFlow<ConsoleTtsState> = _state.asStateFlow()

  fun initialize() {
    runCatching {
      textToSpeech =
        TextToSpeech(context.applicationContext) { status ->
          if (!isHostActive()) return@TextToSpeech
          if (status != TextToSpeech.SUCCESS) {
            isReady = false
            _state.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
            return@TextToSpeech
          }
          val engine = textToSpeech ?: return@TextToSpeech
          val resolvedStatus =
            runCatching {
              val bnResult = engine.setLanguage(Locale.forLanguageTag("bn-BD"))
              if (
                bnResult == TextToSpeech.LANG_MISSING_DATA ||
                  bnResult == TextToSpeech.LANG_NOT_SUPPORTED
              ) {
                val fallbackResult = engine.setLanguage(Locale.getDefault())
                if (
                  fallbackResult == TextToSpeech.LANG_MISSING_DATA ||
                    fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                  ConsoleTtsStatus.UNAVAILABLE
                } else {
                  ConsoleTtsStatus.FALLBACK
                }
              } else {
                ConsoleTtsStatus.READY
              }
            }.getOrDefault(ConsoleTtsStatus.UNAVAILABLE)

          if (resolvedStatus == ConsoleTtsStatus.UNAVAILABLE) {
            isReady = false
            _state.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
            return@TextToSpeech
          }

          runCatching {
            engine.setOnUtteranceProgressListener(
              object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                  _state.value = _state.value.copy(isSpeaking = true)
                }

                override fun onDone(utteranceId: String?) {
                  _state.value = _state.value.copy(isSpeaking = false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                  _state.value = _state.value.copy(isSpeaking = false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                  _state.value = _state.value.copy(isSpeaking = false)
                }
              }
            )
          }
          isReady = true
          _state.value = ConsoleTtsState(status = resolvedStatus, isSpeaking = false)
        }
    }.onFailure {
      isReady = false
      _state.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
    }
  }

  fun speakWithPersona(
    message: String,
    persona: AgentPersona,
    enabled: Boolean,
    forceSpeak: Boolean = false,
    pitchOverride: Float? = null,
    speechRateOverride: Float? = null,
  ) {
    if (!forceSpeak && !enabled) return
    val engine = textToSpeech
    if (engine == null || !isReady) return
    val cleanText = sanitizeTextForSpeech(message)
    if (cleanText.isEmpty()) return
    runCatching {
      val effectivePitch =
        (pitchOverride ?: persona.pitch).coerceIn(PersonaOverride.MIN_PITCH, PersonaOverride.MAX_PITCH)
      val effectiveRate =
        (speechRateOverride ?: persona.speechRate)
          .coerceIn(PersonaOverride.MIN_SPEECH_RATE, PersonaOverride.MAX_SPEECH_RATE)
      engine.setPitch(effectivePitch)
      engine.setSpeechRate(effectiveRate)
      val utteranceId = "console_cmd_${System.currentTimeMillis()}"
      val queued = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
      if (queued == TextToSpeech.ERROR) {
        _state.value = _state.value.copy(isSpeaking = false)
      }
    }.onFailure {
      _state.value = _state.value.copy(isSpeaking = false)
    }
  }

  fun stop() {
    runCatching { textToSpeech?.stop() }
    _state.value = _state.value.copy(isSpeaking = false)
  }

  fun shutdown() {
    isReady = false
    runCatching {
      textToSpeech?.stop()
      textToSpeech?.shutdown()
    }
    textToSpeech = null
  }
}
