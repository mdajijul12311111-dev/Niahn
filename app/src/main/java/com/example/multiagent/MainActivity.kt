package com.example.multiagent

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.multiagent.console.AgentCardUi
import com.example.multiagent.console.AgentStatusGrid
import com.example.multiagent.console.AuditCloudSyncState
import com.example.multiagent.console.AuditExportFormat
import com.example.multiagent.console.AuditFilter
import com.example.multiagent.console.AuditLogEmptyState
import com.example.multiagent.console.AuditLogExportSheet
import com.example.multiagent.console.AuditLogExporter
import com.example.multiagent.console.AuditLogHeader
import com.example.multiagent.console.AuditLogRow
import com.example.multiagent.console.AuditLogSection
import com.example.multiagent.console.AuditQueryState
import com.example.multiagent.console.AuditTimeRange
import com.example.multiagent.console.applyAuditQuery
import com.example.multiagent.console.BlockedPackagesCard
import com.example.multiagent.console.CommandInputSection
import com.example.multiagent.console.ConsoleBottomNavBar
import com.example.multiagent.console.ConsoleDestination
import com.example.multiagent.console.ConsoleHeader
import com.example.multiagent.console.ConsoleNavRail
import com.example.multiagent.console.ConsoleTtsController
import com.example.multiagent.console.ConsoleTtsState
import com.example.multiagent.console.ConsoleTtsStatus
import com.example.multiagent.console.ConversationHistoryCard
import com.example.multiagent.console.ExecutionTelemetrySample
import com.example.multiagent.console.GuardAlertAndMetrics
import com.example.multiagent.console.GuardConfigScreen
import com.example.multiagent.console.PermissionsStatusCard
import com.example.multiagent.console.PersonaManagerScreen
import com.example.multiagent.console.TelemetryChartCard
import com.example.multiagent.console.mergeAuditLogs
import com.example.multiagent.firebase.CloudSyncViewModel
import com.example.multiagent.firebase.CloudUiState
import com.example.multiagent.firebase.FirebaseAuthGate
import com.example.multiagent.firebase.FirebaseConfigErrorScreen
import com.example.multiagent.firebase.OperatorConfigMapper
import com.example.multiagent.firebase.UserCloudRepository
import com.example.multiagent.guard.LoopGuardrailStatus
import com.example.multiagent.master.ElenaMasterApp
import com.example.multiagent.persona.resolve
import com.example.multiagent.security.SecurityAuditDatabase
import com.example.multiagent.security.SecurityAuditEntity
import com.example.multiagent.security.TelemetrySampleEntity
import com.example.multiagent.settings.AppLanguage
import com.example.multiagent.settings.AppPreferences
import com.example.multiagent.settings.ProvideAppLocale
import com.example.ui.theme.MultiAgentTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
  private lateinit var ttsController: ConsoleTtsController

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()

    val appPrefs = AppPreferences(applicationContext)
    appPrefs.getConsoleBlockedPackages()?.let { savedPackages ->
      ActionGuard.shared.replaceBlockedPackages(savedPackages, logAudit = false)
    }

    attachPersistentAuditLogger()

    ttsController =
      ConsoleTtsController(
        context = applicationContext,
        isHostActive = { !isDestroyed && !isFinishing },
      )
    ttsController.initialize()

    setContent {
      var isDarkTheme by remember { mutableStateOf(appPrefs.isDarkTheme()) }
      var appLanguageTag by remember { mutableStateOf(appPrefs.getLanguageTag()) }
      val currentLanguage = remember(appLanguageTag) { AppLanguage.fromTag(appLanguageTag) }
      val currentTtsState by ttsController.state.collectAsStateWithLifecycle()
      var voiceFeedbackEnabled by rememberSaveable {
        mutableStateOf(appPrefs.isConsoleVoiceFeedbackEnabled())
      }

      ProvideAppLocale(languageTag = appLanguageTag) {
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

            val telemetryDao =
              remember {
                runCatching { SecurityAuditDatabase.getInstance(applicationContext).telemetrySampleDao() }
                  .getOrNull()
              }

            DisposableEffect(cloudSyncViewModel) {
              AuditLogger.attachCloudSink(
                onPersist = { entry ->
                  cloudSyncViewModel.recordConsoleAuditLog(
                    source = entry.source,
                    message = entry.message,
                    severity = entry.severity.name,
                    personaTag = entry.personaTag,
                  )
                },
                onClear = { cloudSyncViewModel.clearConsoleAuditLogs() },
              )
              onDispose { AuditLogger.detachCloudSink() }
            }

            DisposableEffect(agentViewModel, telemetryDao) {
              if (telemetryDao != null) {
                agentViewModel.attachTelemetrySink(
                  onPersist = { sample ->
                    lifecycleScope.launch(Dispatchers.IO) {
                      runCatching {
                        telemetryDao.insertSample(
                          TelemetrySampleEntity(
                            timestampMs = sample.timestampMs,
                            latencyMs = sample.latencyMs,
                            succeeded = sample.succeeded,
                            source = sample.source,
                            isLoopTrigger = sample.isLoopTrigger,
                          )
                        )
                        telemetryDao.pruneOldSamples(keepCount = 200)
                      }
                    }
                  },
                  onClear = {
                    lifecycleScope.launch(Dispatchers.IO) {
                      runCatching { telemetryDao.clearSamples() }
                    }
                  },
                )
              }
              onDispose { agentViewModel.detachTelemetrySink() }
            }

            LaunchedEffect(agentViewModel, telemetryDao) {
              val savedName = appPrefs.getConsolePersonaName(AgentPersona.CALM_STRATEGIST.name)
              val savedPersona =
                AgentPersona.entries.firstOrNull { it.name == savedName }
                  ?: AgentPersona.CALM_STRATEGIST
              agentViewModel.updatePersona(savedPersona)
              agentViewModel.applyGuardConfig(appPrefs.getAgentGuardConfig(), logAudit = false)
              agentViewModel.hydratePersonaOverrides(appPrefs.getPersonaOverrides())

              if (telemetryDao != null) {
                val storedSamples =
                  withContext(Dispatchers.IO) {
                    runCatching { telemetryDao.getRecentSamples(limit = 200) }.getOrDefault(emptyList())
                  }
                val hydrated =
                  storedSamples
                    .sortedBy { it.timestampMs }
                    .map { entity ->
                      ExecutionTelemetrySample(
                        id = -entity.id,
                        timestampMs = entity.timestampMs,
                        latencyMs = entity.latencyMs,
                        succeeded = entity.succeeded,
                        source = entity.source,
                        isLoopTrigger = entity.isLoopTrigger,
                      )
                    }
                agentViewModel.hydrateTelemetrySamples(hydrated)
              }
            }

            val operatorConfigState by
              cloudSyncViewModel.operatorConfigState.collectAsStateWithLifecycle()
            var hasHydratedRemoteOperatorConfig by rememberSaveable(user.uid) {
              mutableStateOf(false)
            }
            LaunchedEffect(operatorConfigState) {
              if (hasHydratedRemoteOperatorConfig) return@LaunchedEffect
              val doc = (operatorConfigState as? CloudUiState.Success)?.data ?: return@LaunchedEffect
              val decoded = OperatorConfigMapper.decode(doc)
              appPrefs.setConsolePersonaName(decoded.activePersona.name)
              appPrefs.setAgentGuardConfig(decoded.guardConfig)
              AgentPersona.entries.forEach { persona ->
                val override = decoded.personaOverrides[persona]
                if (override != null) appPrefs.setPersonaOverride(persona, override)
                else appPrefs.clearPersonaOverride(persona)
              }
              agentViewModel.updatePersona(decoded.activePersona)
              agentViewModel.applyGuardConfig(decoded.guardConfig, logAudit = false)
              agentViewModel.hydratePersonaOverrides(decoded.personaOverrides)
              hasHydratedRemoteOperatorConfig = true
            }

            val operatorSyncLabel =
              when (operatorConfigState) {
                CloudUiState.Loading -> stringResource(R.string.operator_sync_syncing)
                is CloudUiState.Success -> stringResource(R.string.operator_sync_synced)
                is CloudUiState.Error -> stringResource(R.string.operator_sync_local)
              }

            val handleToggleLanguage: () -> Unit = {
              val nextTag = currentLanguage.toggled().tag
              appLanguageTag = nextTag
              appPrefs.setLanguageTag(nextTag)
              cloudSyncViewModel.pushPreferencesSnapshot(appPrefs, isDarkTheme)
            }

            val pushOperatorSnapshot: () -> Unit = {
              val state = agentViewModel.uiState.value
              cloudSyncViewModel.pushOperatorConfig(
                activePersona = state.activePersona,
                guardConfig = state.guardConfig,
                personaOverrides = state.personaOverrides,
              )
            }

            var selectedDestination by rememberSaveable { mutableStateOf(ConsoleDestination.CONSOLE) }
            val selectDestination: (ConsoleDestination) -> Unit = { dest ->
              if (dest != selectedDestination) {
                ttsController.stop()
                selectedDestination = dest
              }
            }

            if (selectedDestination != ConsoleDestination.CONSOLE) {
              BackHandler { selectDestination(ConsoleDestination.CONSOLE) }
            }

            val cloudAuditState by
              cloudSyncViewModel.consoleAuditLogsState.collectAsStateWithLifecycle()
            val cloudAuditEntries =
              remember(cloudAuditState) {
                when (val s = cloudAuditState) {
                  is CloudUiState.Success ->
                    s.data.mapIndexed { index, doc ->
                      AuditLogEntry(
                        id = -(index.toLong() + 1L),
                        timestampMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                        source = doc.source.ifBlank { "Cloud" },
                        message = doc.message,
                        severity =
                          AuditSeverity.entries.firstOrNull { it.name == doc.severity }
                            ?: AuditSeverity.INFO,
                        personaTag = doc.personaTag,
                      )
                    }
                  else -> emptyList()
                }
              }
            val auditCloudSyncState =
              when (val s = cloudAuditState) {
                CloudUiState.Loading -> AuditCloudSyncState.Syncing
                is CloudUiState.Success -> AuditCloudSyncState.Synced(s.data.size)
                is CloudUiState.Error -> AuditCloudSyncState.Error(s.message)
              }

            val renderDestinationContent: @Composable (Modifier) -> Unit = { contentModifier ->
              Box(modifier = contentModifier) {
                when (selectedDestination) {
                  ConsoleDestination.CONSOLE,
                  ConsoleDestination.ACTIVITY -> {
                    MultiAgentCommandConsoleScreen(
                      viewModel = agentViewModel,
                      appPrefs = appPrefs,
                      isDarkTheme = isDarkTheme,
                      userEmail = user.email.orEmpty(),
                      activeDestination = selectedDestination,
                      appLanguage = currentLanguage,
                      onToggleLanguage = handleToggleLanguage,
                      operatorSyncLabel = operatorSyncLabel,
                      cloudAuditEntries = cloudAuditEntries,
                      auditCloudSyncState = auditCloudSyncState,
                      ttsState = currentTtsState,
                      voiceFeedbackEnabled = voiceFeedbackEnabled,
                      onToggleVoiceFeedback = {
                        val next = !voiceFeedbackEnabled
                        voiceFeedbackEnabled = next
                        appPrefs.setConsoleVoiceFeedbackEnabled(next)
                        if (!next) ttsController.stop()
                      },
                      onSpeak = { message, persona, forceSpeak ->
                        val resolved =
                          persona.resolve(agentViewModel.uiState.value.personaOverrides[persona])
                        ttsController.speakWithPersona(
                          message = message,
                          persona = persona,
                          enabled = voiceFeedbackEnabled,
                          forceSpeak = forceSpeak,
                          pitchOverride = if (resolved.isCustomized) resolved.pitch else null,
                          speechRateOverride = if (resolved.isCustomized) resolved.speechRate else null,
                        )
                      },
                      onStopSpeaking = { ttsController.stop() },
                      onToggleDarkTheme = { dark ->
                        isDarkTheme = dark
                        appPrefs.setDarkTheme(dark)
                        cloudSyncViewModel.pushPreferencesSnapshot(appPrefs, dark)
                      },
                      onPersonaChanged = { pushOperatorSnapshot() },
                      onClearTelemetry = { agentViewModel.clearTelemetryHistory() },
                      onSignOut = {
                        ttsController.stop()
                        onSignOut()
                      },
                    )
                  }
                  ConsoleDestination.PERSONAS -> {
                    val consoleUiState by agentViewModel.uiState.collectAsStateWithLifecycle()
                    PersonaManagerScreen(
                      activePersona = consoleUiState.activePersona,
                      personaOverrides = consoleUiState.personaOverrides,
                      ttsState = currentTtsState,
                      embeddedInNav = true,
                      syncStatusLabel = operatorSyncLabel,
                      onTestVoice = { persona, text, pitch, rate ->
                        ttsController.speakWithPersona(
                          message = text,
                          persona = persona,
                          enabled = true,
                          forceSpeak = true,
                          pitchOverride = pitch,
                          speechRateOverride = rate,
                        )
                      },
                      onStopVoice = { ttsController.stop() },
                      onSaveOverride = { persona, override ->
                        appPrefs.setPersonaOverride(persona, override)
                        agentViewModel.savePersonaOverride(persona, override)
                        pushOperatorSnapshot()
                      },
                      onResetOverride = { persona ->
                        appPrefs.clearPersonaOverride(persona)
                        agentViewModel.resetPersonaOverride(persona)
                        pushOperatorSnapshot()
                      },
                      onSetActivePersona = { persona ->
                        agentViewModel.updatePersona(persona)
                        appPrefs.setConsolePersonaName(persona.name)
                        pushOperatorSnapshot()
                      },
                      onBack = { selectDestination(ConsoleDestination.CONSOLE) },
                    )
                  }
                  ConsoleDestination.GUARD -> {
                    val consoleUiState by agentViewModel.uiState.collectAsStateWithLifecycle()
                    GuardConfigScreen(
                      appliedConfig = consoleUiState.guardConfig,
                      embeddedInNav = true,
                      syncStatusLabel = operatorSyncLabel,
                      onSaveConfig = { updated ->
                        appPrefs.setAgentGuardConfig(updated)
                        agentViewModel.applyGuardConfig(updated, logAudit = true)
                        pushOperatorSnapshot()
                      },
                      onBack = { selectDestination(ConsoleDestination.CONSOLE) },
                    )
                  }
                  ConsoleDestination.STUDIO -> {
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
                  }
                }
              }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
              val useNavRail = maxWidth >= 700.dp
              if (useNavRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                  ConsoleNavRail(
                    selected = selectedDestination,
                    onSelect = selectDestination,
                    language = currentLanguage,
                    onToggleLanguage = handleToggleLanguage,
                  )
                  renderDestinationContent(Modifier.weight(1f).fillMaxSize())
                }
              } else {
                Scaffold(
                  modifier = Modifier.fillMaxSize(),
                  contentWindowInsets = WindowInsets.safeDrawing,
                  containerColor = MaterialTheme.colorScheme.background,
                  bottomBar = {
                    ConsoleBottomNavBar(
                      selected = selectedDestination,
                      onSelect = selectDestination,
                    )
                  },
                ) { navPadding ->
                  renderDestinationContent(Modifier.fillMaxSize().padding(navPadding))
                }
              }
            }
          }
        }
      }
    }
  }

  private fun attachPersistentAuditLogger() {
    val auditDao =
      runCatching { SecurityAuditDatabase.getInstance(applicationContext).securityAuditDao() }
        .getOrNull() ?: return

    lifecycleScope.launch(Dispatchers.IO) {
      runCatching {
        val stored = auditDao.getAllLogs().firstOrNull().orEmpty()
        val hydrated =
          stored.map { entity ->
            AuditLogEntry(
              id = entity.id,
              timestampMs = entity.timestampMs,
              source = entity.source,
              message = entity.message,
              severity =
                AuditSeverity.entries.firstOrNull { it.name == entity.severity }
                  ?: AuditSeverity.INFO,
              personaTag = entity.personaTag,
            )
          }
        AuditLogger.hydrateEntries(hydrated)
      }
    }

    AuditLogger.attachPersistence(
      onPersist = { entry ->
        lifecycleScope.launch(Dispatchers.IO) {
          runCatching {
            auditDao.insertLog(
              SecurityAuditEntity(
                timestampMs = entry.timestampMs,
                source = entry.source,
                message = entry.message,
                severity = entry.severity.name,
                personaTag = entry.personaTag,
              )
            )
          }
        }
      },
      onClear = {
        lifecycleScope.launch(Dispatchers.IO) { runCatching { auditDao.clearLogs() } }
      },
    )
  }

  override fun onDestroy() {
    AuditLogger.detachPersistence()
    if (::ttsController.isInitialized) {
      ttsController.shutdown()
    }
    super.onDestroy()
  }
}

@Composable
fun MultiAgentCommandConsoleScreen(
  viewModel: MultiAgentViewModel,
  appPrefs: AppPreferences,
  isDarkTheme: Boolean,
  userEmail: String,
  activeDestination: ConsoleDestination = ConsoleDestination.CONSOLE,
  appLanguage: AppLanguage = AppLanguage.ENGLISH,
  onToggleLanguage: () -> Unit = {},
  operatorSyncLabel: String? = null,
  cloudAuditEntries: List<AuditLogEntry> = emptyList(),
  auditCloudSyncState: AuditCloudSyncState = AuditCloudSyncState.Syncing,
  ttsState: ConsoleTtsState = ConsoleTtsState(),
  voiceFeedbackEnabled: Boolean = true,
  onToggleVoiceFeedback: () -> Unit = {},
  onSpeak: (String, AgentPersona, Boolean) -> Unit = { _, _, _ -> },
  onStopSpeaking: () -> Unit = {},
  onToggleDarkTheme: (Boolean) -> Unit,
  onPersonaChanged: () -> Unit = {},
  onClearTelemetry: () -> Unit = {},
  onOpenPersonaManager: () -> Unit = {},
  onOpenGuardConfig: () -> Unit = {},
  onOpenVoiceStudio: () -> Unit = {},
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val serviceConnected by AgentAccessibilityService.isConnected.collectAsStateWithLifecycle()
  val activePackage by AgentAccessibilityService.currentPackage.collectAsStateWithLifecycle()

  var commandInput by rememberSaveable { mutableStateOf("") }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedStatus by rememberSaveable { mutableStateOf(AuditFilter.ALL) }
  var selectedPersonaName by rememberSaveable { mutableStateOf<String?>(null) }
  var selectedTimeRange by rememberSaveable { mutableStateOf(AuditTimeRange.ALL) }
  var customStartMs by rememberSaveable { mutableStateOf<Long?>(null) }
  var customEndMs by rememberSaveable { mutableStateOf<Long?>(null) }
  var showExportSheet by rememberSaveable { mutableStateOf(false) }

  val queryState =
    remember(searchQuery, selectedStatus, selectedPersonaName, selectedTimeRange, customStartMs, customEndMs) {
      AuditQueryState(
        searchQuery = searchQuery,
        statusFilter = selectedStatus,
        personaFilter = selectedPersonaName?.let { name -> AgentPersona.entries.firstOrNull { it.name == name } },
        timeRange = selectedTimeRange,
        customStartMs = customStartMs,
        customEndMs = customEndMs,
      )
    }
  val updateQueryState: (AuditQueryState) -> Unit = { next ->
    searchQuery = next.searchQuery
    selectedStatus = next.statusFilter
    selectedPersonaName = next.personaFilter?.name
    selectedTimeRange = next.timeRange
    customStartMs = next.customStartMs
    customEndMs = next.customEndMs
  }
  var pendingExport by remember {
    mutableStateOf<Triple<AuditExportFormat, String, Int>?>(null)
  }
  var lastSpokenAiText by rememberSaveable { mutableStateOf<String?>(null) }
  var lastSpokenAiError by rememberSaveable { mutableStateOf<String?>(null) }

  val handleExportUriResult: (android.net.Uri?) -> Unit = { uri ->
    val pending = pendingExport
    pendingExport = null
    if (uri != null && pending != null) {
      val (format, payload, count) = pending
      scope.launch {
        val result =
          withContext(Dispatchers.IO) { AuditLogExporter.writeToUri(context, uri, payload) }
        result.onSuccess {
          val fileName = AuditLogExporter.buildFileName(format)
          AuditLogger.log(
            source = "AuditExport",
            message = "Exported $count audit entries as ${format.label}.",
            severity = AuditSeverity.INFO,
          )
          snackbarHostState.showSnackbar(
            context.getString(R.string.audit_export_saved_success, count, format.label, fileName)
          )
        }.onFailure { err ->
          snackbarHostState.showSnackbar(
            context.getString(
              R.string.audit_export_save_failed,
              err.localizedMessage ?: err::class.java.simpleName,
            )
          )
        }
      }
    }
  }

  val saveJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument(AuditExportFormat.JSON.mimeType),
      onResult = handleExportUriResult,
    )
  val saveCsvLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument(AuditExportFormat.CSV.mimeType),
      onResult = handleExportUriResult,
    )

  LaunchedEffect(activePackage, userEmail) {
    viewModel.updateUserContext(
      userName = userEmail.substringBefore('@').ifBlank { null },
      activePackage = activePackage,
    )
  }

  val activeResolved =
    remember(uiState.activePersona, uiState.personaOverrides) {
      uiState.activePersona.resolve(uiState.personaOverrides[uiState.activePersona])
    }

  LaunchedEffect(uiState.aiState, voiceFeedbackEnabled, ttsState.status, activeResolved) {
    val ttsAvailable =
      ttsState.status == ConsoleTtsStatus.READY || ttsState.status == ConsoleTtsStatus.FALLBACK
    when (val aiState = uiState.aiState) {
      AiResponseState.Loading -> {
        lastSpokenAiText = null
        lastSpokenAiError = null
      }
      is AiResponseState.Success -> {
        if (voiceFeedbackEnabled && ttsAvailable && aiState.text.isNotBlank() && aiState.text != lastSpokenAiText) {
          lastSpokenAiText = aiState.text
          lastSpokenAiError = null
          onSpeak("${activeResolved.prefix}${aiState.text}", uiState.activePersona, false)
        }
      }
      is AiResponseState.Error -> {
        if (voiceFeedbackEnabled && ttsAvailable && aiState.message.isNotBlank() && aiState.message != lastSpokenAiError) {
          lastSpokenAiError = aiState.message
          onSpeak(
            "${activeResolved.prefix}Error: ${aiState.message}",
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

  val mergedLogs =
    remember(uiState.auditEntries, cloudAuditEntries) {
      mergeAuditLogs(local = uiState.auditEntries, cloud = cloudAuditEntries)
    }

  val filteredLogs =
    remember(mergedLogs, queryState) {
      applyAuditQuery(entries = mergedLogs, query = queryState)
    }

  val dispatchSafeAction: (SafeAction) -> Unit = { action ->
    val persona = uiState.activePersona
    val resolvedPrefix = persona.resolve(uiState.personaOverrides[persona]).prefix
    val service = AgentAccessibilityService.getInstance()
    if (service != null) {
      when (val result = service.performSafeAction(action)) {
        is SafeActionResult.Executed -> {
          val feedback =
            if (result.succeeded) "${action.displayName} command executed."
            else "${action.displayName} command was not completed."
          onSpeak("$resolvedPrefix$feedback", persona, false)
        }
        is SafeActionResult.Denied -> {
          onSpeak("${resolvedPrefix}Action blocked. ${result.reason}", persona, false)
        }
      }
    } else {
      when (val decision = viewModel.dispatchSafeAction(action, source = "CONSOLE")) {
        is GuardDecision.Allowed -> {
          onSpeak("$resolvedPrefix${action.displayName} approved by ActionGuard.", persona, false)
        }
        is GuardDecision.Denied -> {
          onSpeak("${resolvedPrefix}Action blocked. ${decision.reason}", persona, false)
        }
      }
    }
  }

  val executeCommandText: (String) -> Unit = { raw ->
    val clean = raw.trim()
    if (clean.isNotEmpty()) {
      val matchedAction =
        SafeAction.entries.firstOrNull { it.commandKeyword.equals(clean, ignoreCase = true) }
      if (matchedAction != null) {
        dispatchSafeAction(matchedAction)
      } else {
        viewModel.sendAgentPrompt(clean, source = "CONSOLE")
      }
    }
  }

  val submitCommand: () -> Unit = {
    val clean = commandInput.trim()
    if (clean.isNotEmpty()) {
      commandInput = ""
      executeCommandText(clean)
    }
  }

  val handleOpenAccessibility: () -> Unit = {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  val handleResetKill: () -> Unit = {
    viewModel.resetKillSwitch()
    onSpeak("${activeResolved.prefix}Kill switch reset. Systems ready.", uiState.activePersona, false)
  }

  val handleEngageKill: () -> Unit = {
    viewModel.engageKillSwitch("Console emergency stop")
    onSpeak("${activeResolved.prefix}Emergency stop engaged. All actions halted.", uiState.activePersona, false)
  }

  val handleManualOverride: () -> Unit = {
    viewModel.applyLoopManualOverride()
    onSpeak("${activeResolved.prefix}Manual override applied.", uiState.activePersona, false)
  }

  val handlePersonaSelected: (AgentPersona) -> Unit = { persona ->
    viewModel.updatePersona(persona)
    appPrefs.setConsolePersonaName(persona.name)
    onPersonaChanged()
    val resolved = persona.resolve(uiState.personaOverrides[persona])
    onSpeak(resolved.sampleLine, persona, false)
  }

  val handleAddBlockedPkg: (String) -> Unit = { pkg ->
    viewModel.blockPackage(pkg)
    appPrefs.setConsoleBlockedPackages(ActionGuard.shared.blockedPackages.value)
  }

  val handleRemoveBlockedPkg: (String) -> Unit = { pkg ->
    viewModel.unblockPackage(pkg)
    appPrefs.setConsoleBlockedPackages(ActionGuard.shared.blockedPackages.value)
  }

  val handleRestoreBlockedDefaults: () -> Unit = {
    viewModel.resetBlockedPackagesToDefault()
    appPrefs.setConsoleBlockedPackages(ActionGuard.shared.blockedPackages.value)
  }

  val agentCards =
    listOf(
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
      ),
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
      ),
      AgentCardUi(
        title = stringResource(R.string.console_agent_guard),
        statusLabel =
          when {
            uiState.killSwitchEngaged -> stringResource(R.string.console_status_halted)
            isLoopLocked -> stringResource(R.string.console_status_locked)
            else -> stringResource(R.string.console_status_armed)
          },
        subtitle = "${uiState.sessionActionCount} actions • ${uiState.blockedPackages.size} blocked pkgs",
        icon = Icons.Filled.Security,
        accentColor =
          if (uiState.killSwitchEngaged || isLoopLocked) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.tertiary,
        testTag = "agent_card_guard",
      ),
      AgentCardUi(
        title = stringResource(R.string.console_agent_gemini),
        statusLabel =
          when (uiState.aiState) {
            is AiResponseState.Loading,
            is AiResponseState.Streaming -> stringResource(R.string.console_status_streaming)
            is AiResponseState.Error -> stringResource(R.string.console_status_error)
            else -> stringResource(R.string.console_status_online)
          },
        subtitle =
          if (activeResolved.isCustomized) "${uiState.activePersona.displayName} • ${activeResolved.tagline}"
          else uiState.activePersona.displayName,
        icon = Icons.Filled.AutoAwesome,
        accentColor =
          if (uiState.aiState is AiResponseState.Error) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.secondary,
        testTag = "agent_card_gemini",
      ),
    )

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
      BoxWithConstraints(modifier = Modifier.fillMaxSize().widthIn(max = 980.dp)) {
        val isWide = maxWidth >= 700.dp
        if (activeDestination == ConsoleDestination.ACTIVITY) {
          if (isWide) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              LazyColumn(
                modifier = Modifier.weight(0.95f),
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
                    appLanguage = appLanguage,
                    onToggleLanguage = onToggleLanguage,
                    operatorSyncLabel = operatorSyncLabel,
                    onSignOut = onSignOut,
                  )
                }
                item {
                  TelemetryChartCard(
                    samples = uiState.telemetrySamples,
                    auditEntries = mergedLogs,
                    onClearTelemetry = onClearTelemetry,
                  )
                }
              }
              Column(modifier = Modifier.weight(1.05f).fillMaxSize()) {
                AuditLogSection(
                  logs = filteredLogs,
                  totalCount = mergedLogs.size,
                  queryState = queryState,
                  onQueryChange = updateQueryState,
                  onExportLogs = { showExportSheet = true },
                  onClearLogs = { AuditLogger.clear() },
                  cloudSyncState = auditCloudSyncState,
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
                  appLanguage = appLanguage,
                  onToggleLanguage = onToggleLanguage,
                  operatorSyncLabel = operatorSyncLabel,
                  onSignOut = onSignOut,
                )
              }
              item {
                TelemetryChartCard(
                  samples = uiState.telemetrySamples,
                  auditEntries = mergedLogs,
                  onClearTelemetry = onClearTelemetry,
                )
              }
              item {
                AuditLogHeader(
                  filteredCount = filteredLogs.size,
                  totalCount = mergedLogs.size,
                  queryState = queryState,
                  onQueryChange = updateQueryState,
                  onExportLogs = { showExportSheet = true },
                  onClearLogs = { AuditLogger.clear() },
                  cloudSyncState = auditCloudSyncState,
                )
              }
              if (filteredLogs.isEmpty()) {
                item {
                  AuditLogEmptyState(
                    hasActiveFilters = mergedLogs.isNotEmpty() && queryState.hasActiveFilters,
                    onResetFilters = { updateQueryState(queryState.cleared()) },
                  )
                }
              } else {
                items(items = filteredLogs, key = { it.id }) { entry -> AuditLogRow(entry) }
              }
            }
          }
        } else if (isWide) {
          Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            LazyColumn(
              modifier = Modifier.weight(1.1f),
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
                  appLanguage = appLanguage,
                  onToggleLanguage = onToggleLanguage,
                  operatorSyncLabel = operatorSyncLabel,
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
                  onOpenAccessibility = handleOpenAccessibility,
                )
              }
              item {
                PermissionsStatusCard(
                  serviceConnected = serviceConnected,
                  onOpenAccessibility = handleOpenAccessibility,
                )
              }
              item { AgentStatusGrid(cards = agentCards) }
            }
            LazyColumn(
              modifier = Modifier.weight(0.9f),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(bottom = 24.dp),
            ) {
              item {
                CommandInputSection(
                  commandInput = commandInput,
                  onCommandChange = { commandInput = it },
                  onSubmit = submitCommand,
                  onVoiceCommandCaptured = executeCommandText,
                  onQuickAction = dispatchSafeAction,
                  aiState = uiState.aiState,
                  activePersona = uiState.activePersona,
                  ttsState = ttsState,
                  onPreviewVoice = {
                    onSpeak(activeResolved.sampleLine, uiState.activePersona, true)
                  },
                  onStopSpeaking = onStopSpeaking,
                  onPersonaSelected = handlePersonaSelected,
                )
              }
              item {
                BlockedPackagesCard(
                  blockedPackages = uiState.blockedPackages,
                  activePackage = activePackage,
                  onAddPackage = handleAddBlockedPkg,
                  onRemovePackage = handleRemoveBlockedPkg,
                  onRestoreDefaults = handleRestoreBlockedDefaults,
                )
              }
              item {
                ConversationHistoryCard(
                  chatTurns = uiState.chatTurns,
                  communicationLog = uiState.communicationLog,
                  onClearSession = { viewModel.clearSession() },
                )
              }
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
                appLanguage = appLanguage,
                onToggleLanguage = onToggleLanguage,
                operatorSyncLabel = operatorSyncLabel,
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
                onOpenAccessibility = handleOpenAccessibility,
              )
            }
            item {
              PermissionsStatusCard(
                serviceConnected = serviceConnected,
                onOpenAccessibility = handleOpenAccessibility,
              )
            }
            item { AgentStatusGrid(cards = agentCards) }
            item {
              CommandInputSection(
                commandInput = commandInput,
                onCommandChange = { commandInput = it },
                onSubmit = submitCommand,
                onVoiceCommandCaptured = executeCommandText,
                onQuickAction = dispatchSafeAction,
                aiState = uiState.aiState,
                activePersona = uiState.activePersona,
                ttsState = ttsState,
                onPreviewVoice = {
                  onSpeak(activeResolved.sampleLine, uiState.activePersona, true)
                },
                onStopSpeaking = onStopSpeaking,
                onPersonaSelected = handlePersonaSelected,
              )
            }
            item {
              BlockedPackagesCard(
                blockedPackages = uiState.blockedPackages,
                activePackage = activePackage,
                onAddPackage = handleAddBlockedPkg,
                onRemovePackage = handleRemoveBlockedPkg,
                onRestoreDefaults = handleRestoreBlockedDefaults,
              )
            }
            item {
              ConversationHistoryCard(
                chatTurns = uiState.chatTurns,
                communicationLog = uiState.communicationLog,
                onClearSession = { viewModel.clearSession() },
              )
            }
          }
        }
      }
    }
  }

  if (showExportSheet) {
    AuditLogExportSheet(
      allLogs = mergedLogs,
      filteredLogs = filteredLogs,
      queryState = queryState,
      onDismiss = { showExportSheet = false },
      onSaveReport = { format, entries, filterLabel ->
        val payload = AuditLogExporter.format(entries, format, filterLabel)
        val fileName = AuditLogExporter.buildFileName(format)
        pendingExport = Triple(format, payload, entries.size)
        when (format) {
          AuditExportFormat.JSON -> saveJsonLauncher.launch(fileName)
          AuditExportFormat.CSV -> saveCsvLauncher.launch(fileName)
        }
      },
      onShareReport = { format, entries, filterLabel ->
        val payload = AuditLogExporter.format(entries, format, filterLabel)
        val fileName = AuditLogExporter.buildFileName(format)
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              AuditLogExporter.shareReport(context, fileName, format, payload)
            }
          result.onSuccess {
            AuditLogger.log(
              source = "AuditExport",
              message = "Shared ${entries.size} audit entries as ${format.label}.",
              severity = AuditSeverity.INFO,
            )
          }.onFailure { err ->
            snackbarHostState.showSnackbar(
              context.getString(
                R.string.audit_export_share_failed,
                err.localizedMessage ?: err::class.java.simpleName,
              )
            )
          }
        }
      },
    )
  }
}
