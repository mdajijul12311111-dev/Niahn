package com.example.multiagent

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.VoiceChat
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.multiagent.firebase.CloudSyncViewModel
import com.example.multiagent.firebase.FirebaseAuthGate
import com.example.multiagent.firebase.FirebaseConfigErrorScreen
import com.example.multiagent.firebase.UserCloudRepository
import com.example.multiagent.guard.LoopGuardrailStatus
import com.example.multiagent.master.ElenaMasterApp
import com.example.multiagent.settings.AppPreferences
import com.example.ui.theme.MultiAgentTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

class MainActivity : ComponentActivity() {
  private var textToSpeech: TextToSpeech? = null
  private var isTtsReady = false
  private val _ttsState = MutableStateFlow(ConsoleTtsState())
  private val ttsState: StateFlow<ConsoleTtsState> = _ttsState.asStateFlow()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    initTextToSpeech()
    val appPrefs = AppPreferences(applicationContext)
    setContent {
      var isDarkTheme by remember { mutableStateOf(appPrefs.isDarkTheme()) }
      val currentTtsState by ttsState.collectAsStateWithLifecycle()
      var voiceFeedbackEnabled by rememberSaveable { mutableStateOf(true) }
      MultiAgentTheme(darkTheme = isDarkTheme) {
        FirebaseAuthGate { user, onSignOut ->
          val firestoreResult =
            remember(user.uid) {
              runCatching {
                val databaseId = getString(R.string.firestore_database_id).trim()
                check(databaseId.isNotBlank()) { "firestore_database_id resource is blank." }
                FirebaseFirestore.getInstance(databaseId)
              }
            }
          val db = firestoreResult.getOrNull()
          if (db == null) {
            val detail =
              firestoreResult.exceptionOrNull()?.let {
                "${it::class.java.simpleName}: ${it.message.orEmpty()}"
              } ?: "Unable to initialize Firestore"
            FirebaseConfigErrorScreen(
              title = stringResource(R.string.firestore_init_error_title),
              description = stringResource(R.string.firestore_init_error_desc),
              detail = detail,
              primaryActionLabel = stringResource(R.string.firebase_sign_out),
              onPrimaryAction = onSignOut,
            )
            return@FirebaseAuthGate
          }
          val cloudSyncViewModel: CloudSyncViewModel =
            viewModel(
              key = user.uid,
              factory =
                viewModelFactory {
                  initializer {
                    CloudSyncViewModel(
                      repository = UserCloudRepository(db, Firebase.auth),
                      currentUserId = user.uid,
                    )
                  }
                },
            )
          val agentViewModel: MultiAgentViewModel =
            viewModel(key = "console_${user.uid}", factory = MultiAgentViewModel.provideFactory())
          var showVoiceStudio by rememberSaveable { mutableStateOf(false) }

          if (showVoiceStudio) {
            BackHandler { showVoiceStudio = false }
            Box(modifier = Modifier.fillMaxSize()) {
              ElenaMasterApp(
                isDarkTheme = isDarkTheme,
                onToggleDarkTheme = { dark ->
                  isDarkTheme = dark
                  appPrefs.setDarkTheme(dark)
                  cloudSyncViewModel.pushPreferencesSnapshot(appPrefs, dark)
                },
                cloudSyncViewModel = cloudSyncViewModel,
                currentUserEmail = user.email.orEmpty(),
                currentUserDisplayName = user.displayName.orEmpty(),
                onSignOut = onSignOut,
              )
              Surface(
                onClick = { showVoiceStudio = false },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier =
                  Modifier.align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .heightIn(min = 48.dp)
                    .testTag("back_to_command_console_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = stringResource(R.string.console_back_to_dashboard),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = stringResource(R.string.console_back_to_dashboard),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          } else {
            MultiAgentCommandConsoleScreen(
              viewModel = agentViewModel,
              isDarkTheme = isDarkTheme,
              userEmail = user.email.orEmpty(),
              ttsState = currentTtsState,
              voiceFeedbackEnabled = voiceFeedbackEnabled,
              onToggleVoiceFeedback = {
                val next = !voiceFeedbackEnabled
                voiceFeedbackEnabled = next
                if (!next) stopSpeaking()
              },
              onSpeak = { message, persona, forceSpeak ->
                speakWithPersona(
                  message = message,
                  persona = persona,
                  enabled = voiceFeedbackEnabled,
                  forceSpeak = forceSpeak,
                )
              },
              onStopSpeaking = { stopSpeaking() },
              onToggleDarkTheme = { dark ->
                isDarkTheme = dark
                appPrefs.setDarkTheme(dark)
                cloudSyncViewModel.pushPreferencesSnapshot(appPrefs, dark)
              },
              onOpenVoiceStudio = {
                stopSpeaking()
                showVoiceStudio = true
              },
              onSignOut = {
                stopSpeaking()
                onSignOut()
              },
            )
          }
        }
      }
    }
  }

  private fun initTextToSpeech() {
    runCatching {
      textToSpeech =
        TextToSpeech(applicationContext) { status ->
          if (isDestroyed || isFinishing) return@TextToSpeech
          if (status != TextToSpeech.SUCCESS) {
            isTtsReady = false
            _ttsState.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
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
            isTtsReady = false
            _ttsState.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
            return@TextToSpeech
          }

          runCatching {
            engine.setOnUtteranceProgressListener(
              object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                  _ttsState.value = _ttsState.value.copy(isSpeaking = true)
                }

                override fun onDone(utteranceId: String?) {
                  _ttsState.value = _ttsState.value.copy(isSpeaking = false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                  _ttsState.value = _ttsState.value.copy(isSpeaking = false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                  _ttsState.value = _ttsState.value.copy(isSpeaking = false)
                }
              }
            )
          }
          isTtsReady = true
          _ttsState.value = ConsoleTtsState(status = resolvedStatus, isSpeaking = false)
        }
    }.onFailure {
      isTtsReady = false
      _ttsState.value = ConsoleTtsState(status = ConsoleTtsStatus.UNAVAILABLE)
    }
  }

  private fun speakWithPersona(
    message: String,
    persona: AgentPersona,
    enabled: Boolean,
    forceSpeak: Boolean = false,
  ) {
    if (!forceSpeak && !enabled) return
    val engine = textToSpeech
    if (engine == null || !isTtsReady) return
    val cleanText = sanitizeTextForSpeech(message)
    if (cleanText.isEmpty()) return
    runCatching {
      engine.setPitch(persona.pitch.coerceIn(0.65f, 1.45f))
      engine.setSpeechRate(persona.speechRate.coerceIn(0.70f, 1.40f))
      val utteranceId = "console_cmd_${System.currentTimeMillis()}"
      val queued = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
      if (queued == TextToSpeech.ERROR) {
        _ttsState.value = _ttsState.value.copy(isSpeaking = false)
      }
    }.onFailure {
      _ttsState.value = _ttsState.value.copy(isSpeaking = false)
    }
  }

  private fun stopSpeaking() {
    runCatching { textToSpeech?.stop() }
    _ttsState.value = _ttsState.value.copy(isSpeaking = false)
  }

  override fun onDestroy() {
    isTtsReady = false
    runCatching {
      textToSpeech?.stop()
      textToSpeech?.shutdown()
    }
    textToSpeech = null
    super.onDestroy()
  }
}

private enum class AuditFilter(val labelRes: Int) {
  ALL(R.string.console_filter_all),
  SUCCESS(R.string.console_filter_success),
  BLOCKED(R.string.console_filter_blocked),
  CRITICAL(R.string.console_filter_critical),
}

private data class AgentCardUi(
  val title: String,
  val statusLabel: String,
  val subtitle: String,
  val icon: ImageVector,
  val accentColor: Color,
  val testTag: String,
)

@Composable
fun MultiAgentCommandConsoleScreen(
  viewModel: MultiAgentViewModel,
  isDarkTheme: Boolean,
  userEmail: String,
  ttsState: ConsoleTtsState = ConsoleTtsState(),
  voiceFeedbackEnabled: Boolean = true,
  onToggleVoiceFeedback: () -> Unit = {},
  onSpeak: (String, AgentPersona, Boolean) -> Unit = { _, _, _ -> },
  onStopSpeaking: () -> Unit = {},
  onToggleDarkTheme: (Boolean) -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val serviceConnected by AgentAccessibilityService.isConnected.collectAsStateWithLifecycle()
  val activePackage by AgentAccessibilityService.currentPackage.collectAsStateWithLifecycle()

  var commandInput by rememberSaveable { mutableStateOf("") }
  var selectedFilter by rememberSaveable { mutableStateOf(AuditFilter.ALL) }
  var lastSpokenAiText by rememberSaveable { mutableStateOf<String?>(null) }
  var lastSpokenAiError by rememberSaveable { mutableStateOf<String?>(null) }

  LaunchedEffect(activePackage, userEmail) {
    viewModel.updateUserContext(
      userName = userEmail.substringBefore('@').ifBlank { null },
      activePackage = activePackage,
    )
  }

  LaunchedEffect(uiState.aiState, voiceFeedbackEnabled, ttsState.status) {
    when (val aiState = uiState.aiState) {
      AiResponseState.Loading -> {
        lastSpokenAiText = null
        lastSpokenAiError = null
      }
      is AiResponseState.Success -> {
        val ttsAvailable =
          ttsState.status == ConsoleTtsStatus.READY || ttsState.status == ConsoleTtsStatus.FALLBACK
        if (voiceFeedbackEnabled && ttsAvailable && aiState.text.isNotBlank() && aiState.text != lastSpokenAiText) {
          lastSpokenAiText = aiState.text
          lastSpokenAiError = null
          onSpeak("${uiState.activePersona.prefix}${aiState.text}", uiState.activePersona, false)
        }
      }
      is AiResponseState.Error -> {
        val ttsAvailable =
          ttsState.status == ConsoleTtsStatus.READY || ttsState.status == ConsoleTtsStatus.FALLBACK
        if (voiceFeedbackEnabled && ttsAvailable && aiState.message.isNotBlank() && aiState.message != lastSpokenAiError) {
          lastSpokenAiError = aiState.message
          onSpeak(
            "${uiState.activePersona.prefix}Error: ${aiState.message}",
            uiState.activePersona,
            false,
          )
        }
      }
      else -> Unit
    }
  }

  val isLoopLocked =
    uiState.loopGuardrailState.status == LoopGuardrailStatus.LOCKED_OVERRIDE_REQUIRED

  val filteredLogs =
    remember(uiState.auditEntries, selectedFilter) {
      when (selectedFilter) {
        AuditFilter.ALL -> uiState.auditEntries
        AuditFilter.SUCCESS -> uiState.auditEntries.filter { it.severity == AuditSeverity.SUCCESS }
        AuditFilter.BLOCKED -> uiState.auditEntries.filter { it.severity == AuditSeverity.BLOCKED }
        AuditFilter.CRITICAL -> uiState.auditEntries.filter { it.severity == AuditSeverity.CRITICAL }
      }
    }

  val dispatchSafeAction: (SafeAction) -> Unit = { action ->
    val persona = uiState.activePersona
    val service = AgentAccessibilityService.getInstance()
    if (service != null) {
      when (val result = service.performSafeAction(action)) {
        is SafeActionResult.Executed -> {
          val feedback =
            if (result.succeeded) "${action.displayName} command executed."
            else "${action.displayName} command was not completed."
          onSpeak("${persona.prefix}$feedback", persona, false)
        }
        is SafeActionResult.Denied -> {
          onSpeak("${persona.prefix}Action blocked. ${result.reason}", persona, false)
        }
      }
    } else {
      when (val decision = viewModel.dispatchSafeAction(action, source = "CONSOLE")) {
        is GuardDecision.Allowed -> {
          onSpeak("${persona.prefix}${action.displayName} approved by ActionGuard.", persona, false)
        }
        is GuardDecision.Denied -> {
          onSpeak("${persona.prefix}Action blocked. ${decision.reason}", persona, false)
        }
      }
    }
  }

  val handleResetKill: () -> Unit = {
    viewModel.resetKillSwitch()
    onSpeak("${uiState.activePersona.prefix}Kill switch reset. Systems ready.", uiState.activePersona, false)
  }

  val handleEngageKill: () -> Unit = {
    viewModel.engageKillSwitch("Console emergency stop")
    onSpeak("${uiState.activePersona.prefix}Emergency stop engaged. All actions halted.", uiState.activePersona, false)
  }

  val handleManualOverride: () -> Unit = {
    viewModel.applyLoopManualOverride()
    onSpeak("${uiState.activePersona.prefix}Manual override applied.", uiState.activePersona, false)
  }

  val handlePersonaSelected: (AgentPersona) -> Unit = { persona ->
    viewModel.updatePersona(persona)
    onSpeak(persona.sampleLine, persona, false)
  }

  val submitCommand: () -> Unit = {
    val clean = commandInput.trim()
    if (clean.isNotEmpty()) {
      commandInput = ""
      val matchedAction =
        SafeAction.entries.firstOrNull { it.commandKeyword.equals(clean, ignoreCase = true) }
      if (matchedAction != null) {
        dispatchSafeAction(matchedAction)
      } else {
        viewModel.sendAgentPrompt(clean, source = "CONSOLE")
      }
    }
  }

  val agentCards =
    buildList {
      add(
        AgentCardUi(
          title = stringResource(R.string.console_agent_planner),
          statusLabel =
            when {
              uiState.killSwitchEngaged -> stringResource(R.string.console_status_halted)
              uiState.isLoopRunning -> stringResource(R.string.console_status_running)
              else -> stringResource(R.string.console_status_standby)
            },
          subtitle = "Budget ${uiState.activeLoopTurnCount}/${uiState.maxLoopTurns} turns",
          icon = Icons.Filled.Memory,
          accentColor =
            if (uiState.killSwitchEngaged) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
          testTag = "agent_card_planner",
        )
      )
      add(
        AgentCardUi(
          title = stringResource(R.string.console_agent_executor),
          statusLabel =
            if (serviceConnected) stringResource(R.string.console_status_online)
            else stringResource(R.string.console_status_offline),
          subtitle = activePackage ?: stringResource(R.string.active_package_unknown),
          icon = Icons.Filled.SettingsAccessibility,
          accentColor =
            if (serviceConnected) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.secondary,
          testTag = "agent_card_executor",
        )
      )
      add(
        AgentCardUi(
          title = stringResource(R.string.console_agent_guard),
          statusLabel =
            when {
              uiState.killSwitchEngaged -> stringResource(R.string.console_status_halted)
              isLoopLocked -> stringResource(R.string.console_status_locked)
              else -> stringResource(R.string.console_status_armed)
            },
          subtitle =
            "${uiState.sessionActionCount} actions • ${uiState.blockedPackages.size} blocked pkgs",
          icon = Icons.Filled.Security,
          accentColor =
            if (uiState.killSwitchEngaged || isLoopLocked) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.tertiary,
          testTag = "agent_card_guard",
        )
      )
      add(
        AgentCardUi(
          title = stringResource(R.string.console_agent_gemini),
          statusLabel =
            when (uiState.aiState) {
              is AiResponseState.Loading,
              is AiResponseState.Streaming -> stringResource(R.string.console_status_streaming)
              is AiResponseState.Error -> stringResource(R.string.console_status_error)
              else -> stringResource(R.string.console_status_online)
            },
          subtitle = uiState.activePersona.displayName,
          icon = Icons.Filled.AutoAwesome,
          accentColor =
            if (uiState.aiState is AiResponseState.Error) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.secondary,
          testTag = "agent_card_gemini",
        )
      )
    }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface)
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      BoxWithConstraints(modifier = Modifier.fillMaxSize().widthIn(max = 960.dp)) {
        val isWide = maxWidth >= 700.dp
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            LazyColumn(
              modifier = Modifier.weight(1.15f),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(bottom = 24.dp),
            ) {
              item {
                ConsoleHeader(
                  killSwitchEngaged = uiState.killSwitchEngaged,
                  isLoopLocked = isLoopLocked,
                  isDarkTheme = isDarkTheme,
                  voiceFeedbackEnabled = voiceFeedbackEnabled,
                  onToggleVoiceFeedback = onToggleVoiceFeedback,
                  onToggleDarkTheme = { onToggleDarkTheme(!isDarkTheme) },
                  onOpenVoiceStudio = onOpenVoiceStudio,
                  onSignOut = onSignOut,
                )
              }
              item {
                GuardAlertAndMetrics(
                  uiState = uiState,
                  isLoopLocked = isLoopLocked,
                  serviceConnected = serviceConnected,
                  onResetKill = handleResetKill,
                  onEngageKill = handleEngageKill,
                  onManualOverride = handleManualOverride,
                  onOpenAccessibility = {
                    runCatching {
                      context.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      )
                    }
                  },
                )
              }
              item { AgentStatusGrid(cards = agentCards) }
              item {
                CommandInputSection(
                  commandInput = commandInput,
                  onCommandChange = { commandInput = it },
                  onSubmit = submitCommand,
                  onQuickAction = dispatchSafeAction,
                  aiState = uiState.aiState,
                  activePersona = uiState.activePersona,
                  ttsState = ttsState,
                  onPreviewVoice = {
                    onSpeak(uiState.activePersona.sampleLine, uiState.activePersona, true)
                  },
                  onStopSpeaking = onStopSpeaking,
                  onPersonaSelected = handlePersonaSelected,
                )
              }
            }
            Column(modifier = Modifier.weight(0.85f).fillMaxSize()) {
              AuditLogSection(
                logs = filteredLogs,
                totalCount = uiState.auditEntries.size,
                selectedFilter = selectedFilter,
                onSelectFilter = { selectedFilter = it },
                onClearLogs = { AuditLogger.clear() },
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
          ) {
            item {
              ConsoleHeader(
                killSwitchEngaged = uiState.killSwitchEngaged,
                isLoopLocked = isLoopLocked,
                isDarkTheme = isDarkTheme,
                voiceFeedbackEnabled = voiceFeedbackEnabled,
                onToggleVoiceFeedback = onToggleVoiceFeedback,
                onToggleDarkTheme = { onToggleDarkTheme(!isDarkTheme) },
                onOpenVoiceStudio = onOpenVoiceStudio,
                onSignOut = onSignOut,
              )
            }
            item {
              GuardAlertAndMetrics(
                uiState = uiState,
                isLoopLocked = isLoopLocked,
                serviceConnected = serviceConnected,
                onResetKill = handleResetKill,
                onEngageKill = handleEngageKill,
                onManualOverride = handleManualOverride,
                onOpenAccessibility = {
                  runCatching {
                    context.startActivity(
                      Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                  }
                },
              )
            }
            item { AgentStatusGrid(cards = agentCards) }
            item {
              CommandInputSection(
                commandInput = commandInput,
                onCommandChange = { commandInput = it },
                onSubmit = submitCommand,
                onQuickAction = dispatchSafeAction,
                aiState = uiState.aiState,
                activePersona = uiState.activePersona,
                ttsState = ttsState,
                onPreviewVoice = {
                  onSpeak(uiState.activePersona.sampleLine, uiState.activePersona, true)
                },
                onStopSpeaking = onStopSpeaking,
                onPersonaSelected = handlePersonaSelected,
              )
            }
            item {
              AuditLogHeader(
                totalCount = uiState.auditEntries.size,
                selectedFilter = selectedFilter,
                onSelectFilter = { selectedFilter = it },
                onClearLogs = { AuditLogger.clear() },
              )
            }
            if (filteredLogs.isEmpty()) {
              item { AuditLogEmptyState() }
            } else {
              items(items = filteredLogs, key = { it.id }) { entry -> AuditLogRow(entry) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ConsoleHeader(
  killSwitchEngaged: Boolean,
  isLoopLocked: Boolean,
  isDarkTheme: Boolean,
  voiceFeedbackEnabled: Boolean,
  onToggleVoiceFeedback: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  onOpenVoiceStudio: () -> Unit,
  onSignOut: () -> Unit,
) {
  val statusColor =
    if (killSwitchEngaged || isLoopLocked) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.tertiary
  val statusText =
    when {
      killSwitchEngaged -> stringResource(R.string.kill_switch_active)
      isLoopLocked -> stringResource(R.string.console_status_locked)
      else -> stringResource(R.string.kill_switch_ready)
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.console_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onToggleVoiceFeedback,
          modifier = Modifier.testTag("console_voice_toggle_button"),
        ) {
          Icon(
            imageVector =
              if (voiceFeedbackEnabled) Icons.AutoMirrored.Filled.VolumeUp
              else Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = stringResource(R.string.console_voice_toggle_cd),
            tint =
              if (voiceFeedbackEnabled) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onToggleDarkTheme,
          modifier = Modifier.testTag("console_theme_toggle_button"),
        ) {
          Icon(
            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            contentDescription = stringResource(R.string.console_toggle_theme_cd),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(
          onClick = onSignOut,
          modifier = Modifier.testTag("console_sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.Logout,
            contentDescription = stringResource(R.string.firebase_sign_out),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = statusColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
        modifier = Modifier.weight(1f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      OutlinedButton(
        onClick = onOpenVoiceStudio,
        modifier = Modifier.heightIn(min = 48.dp).testTag("open_voice_studio_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.VoiceChat,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.console_open_studio), maxLines = 1)
      }
    }
  }
}

@Composable
private fun GuardAlertAndMetrics(
  uiState: MultiAgentUiState,
  isLoopLocked: Boolean,
  serviceConnected: Boolean,
  onResetKill: () -> Unit,
  onEngageKill: () -> Unit,
  onManualOverride: () -> Unit,
  onOpenAccessibility: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      MetricTile(
        label = stringResource(R.string.console_turns_label),
        value = "${uiState.activeLoopTurnCount}/${uiState.maxLoopTurns}",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = stringResource(R.string.console_actions_label),
        value = "${uiState.sessionActionCount}/15",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        label = stringResource(R.string.console_blocked_pkgs_label),
        value = uiState.blockedPackages.size.toString(),
        modifier = Modifier.weight(1f),
      )
    }

    AnimatedVisibility(visible = isLoopLocked) {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text =
              uiState.loopGuardrailState.activeIncident?.reasonBn
                ?: stringResource(R.string.console_status_locked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = onManualOverride,
            colors =
              ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.heightIn(min = 48.dp).testTag("console_manual_override_button"),
          ) {
            Text(stringResource(R.string.console_manual_override))
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = if (uiState.killSwitchEngaged) onResetKill else onEngageKill,
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (uiState.killSwitchEngaged) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.error,
            contentColor =
              if (uiState.killSwitchEngaged) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onError,
          ),
        modifier =
          Modifier.weight(1f).heightIn(min = 48.dp).testTag("console_kill_switch_button"),
      ) {
        Icon(
          imageVector =
            if (uiState.killSwitchEngaged) Icons.Filled.PlayArrow else Icons.Filled.StopCircle,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            stringResource(
              if (uiState.killSwitchEngaged) R.string.kill_switch_button_arm
              else R.string.kill_switch_button_halt
            ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!serviceConnected) {
        OutlinedButton(
          onClick = onOpenAccessibility,
          modifier = Modifier.heightIn(min = 48.dp).testTag("console_enable_accessibility_button"),
        ) {
          Text(stringResource(R.string.open_accessibility_settings), maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AgentStatusGrid(cards: List<AgentCardUi>) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    cards.chunked(2).forEach { pair ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        pair.forEach { card ->
          AgentStatusCard(card = card, modifier = Modifier.weight(1f))
        }
        if (pair.size == 1) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun AgentStatusCard(card: AgentCardUi, modifier: Modifier = Modifier) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, card.accentColor.copy(alpha = 0.4f)),
    modifier = modifier.testTag(card.testTag),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(34.dp)
              .clip(CircleShape)
              .background(card.accentColor.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = card.icon,
            contentDescription = card.title,
            tint = card.accentColor,
            modifier = Modifier.size(18.dp),
          )
        }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = card.accentColor.copy(alpha = 0.14f),
        ) {
          Text(
            text = card.statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = card.accentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
      Text(
        text = card.title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = card.subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CommandInputSection(
  commandInput: String,
  onCommandChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onQuickAction: (SafeAction) -> Unit,
  aiState: AiResponseState,
  activePersona: AgentPersona,
  ttsState: ConsoleTtsState,
  onPreviewVoice: () -> Unit,
  onStopSpeaking: () -> Unit,
  onPersonaSelected: (AgentPersona) -> Unit,
) {
  val ttsLabel =
    when {
      ttsState.isSpeaking -> stringResource(R.string.console_tts_speaking)
      ttsState.status == ConsoleTtsStatus.READY -> stringResource(R.string.tts_status_ready)
      ttsState.status == ConsoleTtsStatus.FALLBACK -> stringResource(R.string.tts_status_fallback)
      ttsState.status == ConsoleTtsStatus.INITIALIZING ->
        stringResource(R.string.tts_status_initializing)
      else -> stringResource(R.string.console_tts_unavailable)
    }
  val ttsColor =
    when {
      ttsState.isSpeaking -> MaterialTheme.colorScheme.primary
      ttsState.status == ConsoleTtsStatus.READY -> MaterialTheme.colorScheme.tertiary
      ttsState.status == ConsoleTtsStatus.FALLBACK -> MaterialTheme.colorScheme.secondary
      ttsState.status == ConsoleTtsStatus.INITIALIZING -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> MaterialTheme.colorScheme.error
    }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.command_section_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = activePersona.displayName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = CircleShape,
          color = ttsColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, ttsColor.copy(alpha = 0.45f)),
          modifier = Modifier.testTag("console_tts_status_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.RecordVoiceOver,
              contentDescription = null,
              tint = ttsColor,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = ttsLabel,
              style = MaterialTheme.typography.labelSmall,
              color = ttsColor,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
        }
        TextButton(
          onClick = if (ttsState.isSpeaking) onStopSpeaking else onPreviewVoice,
          enabled =
            ttsState.status == ConsoleTtsStatus.READY ||
              ttsState.status == ConsoleTtsStatus.FALLBACK ||
              ttsState.isSpeaking,
          modifier = Modifier.heightIn(min = 48.dp).testTag("console_preview_voice_button"),
        ) {
          Icon(
            imageVector =
              if (ttsState.isSpeaking) Icons.Filled.StopCircle
              else Icons.Filled.PlayArrow,
            contentDescription =
              if (ttsState.isSpeaking) stringResource(R.string.console_stop_speaking_cd)
              else stringResource(R.string.test_voice_button),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text =
              if (ttsState.isSpeaking) stringResource(R.string.console_stop_speaking_cd)
              else stringResource(R.string.test_voice_button),
            maxLines = 1,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AgentPersona.entries.forEach { persona ->
          FilterChip(
            selected = activePersona == persona,
            onClick = { onPersonaSelected(persona) },
            label = { Text(persona.displayName, maxLines = 1) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("persona_chip_${persona.name.lowercase(Locale.ROOT)}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = commandInput,
          onValueChange = onCommandChange,
          placeholder = { Text(stringResource(R.string.console_command_placeholder)) },
          singleLine = true,
          trailingIcon = {
            if (commandInput.isNotEmpty()) {
              IconButton(
                onClick = { onCommandChange("") },
                modifier = Modifier.testTag("command_clear_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = stringResource(R.string.console_clear_input_cd),
                )
              }
            }
          },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { onSubmit() }),
          modifier = Modifier.weight(1f).testTag("command_input_field"),
        )
        Button(
          onClick = onSubmit,
          enabled = commandInput.isNotBlank(),
          modifier = Modifier.heightIn(min = 56.dp).testTag("command_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = stringResource(R.string.console_send_cd),
          )
        }
      }

      Text(
        text = stringResource(R.string.console_quick_actions_title),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val actionLabels =
          mapOf(
            SafeAction.BACK to R.string.action_back,
            SafeAction.HOME to R.string.action_home,
            SafeAction.NOTIFICATIONS to R.string.action_notifications,
            SafeAction.STOP to R.string.action_stop,
          )
        SafeAction.entries.forEach { action ->
          AssistChip(
            onClick = { onQuickAction(action) },
            label = { Text(stringResource(actionLabels.getValue(action))) },
            leadingIcon = {
              Icon(
                imageVector =
                  if (action == SafeAction.STOP) Icons.Filled.StopCircle
                  else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint =
                  if (action == SafeAction.STOP) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            },
            modifier =
              Modifier.heightIn(min = 48.dp)
                .testTag("quick_action_${action.commandKeyword}"),
          )
        }
      }

      AnimatedVisibility(visible = aiState !is AiResponseState.Idle) {
        val isError = aiState is AiResponseState.Error
        val containerColor =
          if (isError) MaterialTheme.colorScheme.errorContainer
          else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        val contentColor =
          if (isError) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onPrimaryContainer
        Surface(
          shape = MaterialTheme.shapes.small,
          color = containerColor,
          modifier = Modifier.fillMaxWidth().testTag("console_ai_response_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (aiState is AiResponseState.Loading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = contentColor,
                )
              } else {
                Icon(
                  imageVector =
                    if (isError) Icons.Filled.ErrorOutline else Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  tint = contentColor,
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(
                text = stringResource(R.string.console_ai_output_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
              )
            }
            val bodyText =
              when (aiState) {
                AiResponseState.Idle -> ""
                AiResponseState.Loading -> stringResource(R.string.console_ai_thinking)
                is AiResponseState.Streaming -> aiState.text
                is AiResponseState.Success -> aiState.text
                is AiResponseState.Error -> aiState.message
              }
            Text(
              text = bodyText,
              style = MaterialTheme.typography.bodyMedium,
              color = contentColor,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AuditLogSection(
  logs: List<AuditLogEntry>,
  totalCount: Int,
  selectedFilter: AuditFilter,
  onSelectFilter: (AuditFilter) -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AuditLogHeader(
        totalCount = totalCount,
        selectedFilter = selectedFilter,
        onSelectFilter = onSelectFilter,
        onClearLogs = onClearLogs,
      )
      if (logs.isEmpty()) {
        AuditLogEmptyState()
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(items = logs, key = { it.id }) { entry -> AuditLogRow(entry) }
        }
      }
    }
  }
}

@Composable
private fun AuditLogHeader(
  totalCount: Int,
  selectedFilter: AuditFilter,
  onSelectFilter: (AuditFilter) -> Unit,
  onClearLogs: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.History,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "${stringResource(R.string.audit_log_title)} ($totalCount)",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      TextButton(
        onClick = onClearLogs,
        enabled = totalCount > 0,
        modifier = Modifier.heightIn(min = 48.dp).testTag("audit_log_clear_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(stringResource(R.string.audit_log_clear))
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AuditFilter.entries.forEach { filter ->
        FilterChip(
          selected = selectedFilter == filter,
          onClick = { onSelectFilter(filter) },
          label = { Text(stringResource(filter.labelRes)) },
          modifier =
            Modifier.heightIn(min = 48.dp)
              .testTag("audit_filter_${filter.name.lowercase(Locale.ROOT)}"),
        )
      }
    }
  }
}

@Composable
private fun AuditLogEmptyState() {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth().testTag("audit_log_empty_state"),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.History,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = stringResource(R.string.audit_log_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun AuditLogRow(entry: AuditLogEntry) {
  val severityColor =
    when (entry.severity) {
      AuditSeverity.INFO -> MaterialTheme.colorScheme.primary
      AuditSeverity.SUCCESS -> MaterialTheme.colorScheme.tertiary
      AuditSeverity.BLOCKED -> MaterialTheme.colorScheme.secondary
      AuditSeverity.CRITICAL -> MaterialTheme.colorScheme.error
    }
  val timeText =
    remember(entry.timestampMs) {
      SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestampMs))
    }

  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, severityColor.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("audit_log_item_${entry.id}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = severityColor.copy(alpha = 0.16f),
          ) {
            Text(
              text = entry.severity.name,
              style = MaterialTheme.typography.labelSmall,
              color = severityColor,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(
            text = entry.source,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = timeText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = entry.message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
