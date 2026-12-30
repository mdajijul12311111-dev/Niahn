package com.example.multiagent.studio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private suspend fun readPickedFile(context: Context, uri: Uri): Result<PickedFileInfo> =
  withContext(Dispatchers.IO) {
    runCatching {
      val cr = context.contentResolver
      var name = uri.lastPathSegment ?: "document"
      var size = -1L
      cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
          if (nIdx >= 0) name = c.getString(nIdx) ?: name
          if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
        }
      }
      if (size > MAX_INLINE_FILE_BYTES) {
        error("File exceeds 20 MB inline upload limit.")
      }
      val bytes =
        cr.openInputStream(uri)?.use { input ->
          val data = input.readBytes()
          if (data.size.toLong() > MAX_INLINE_FILE_BYTES) {
            error("File exceeds 20 MB inline upload limit.")
          }
          data
        } ?: error("Unable to read selected file.")
      val mimeType = cr.getType(uri) ?: "application/octet-stream"
      PickedFileInfo(
        displayName = name,
        mimeType = mimeType,
        sizeBytes = bytes.size.toLong(),
        bytes = bytes,
      )
    }
  }

@Composable
fun AiStudioTabContent(
  savedNotes: List<String>,
  modifier: Modifier = Modifier,
  viewModel: AiStudioViewModel = viewModel(),
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val colorScheme = MaterialTheme.colorScheme

  val selectedTool by viewModel.selectedTool.collectAsStateWithLifecycle()
  val searchState by viewModel.searchState.collectAsStateWithLifecycle()
  val researchState by viewModel.researchState.collectAsStateWithLifecycle()
  val mapsState by viewModel.mapsState.collectAsStateWithLifecycle()
  val chatMode by viewModel.chatMode.collectAsStateWithLifecycle()
  val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
  val chatBusy by viewModel.chatBusy.collectAsStateWithLifecycle()
  val chatError by viewModel.chatError.collectAsStateWithLifecycle()
  val docsState by viewModel.docsState.collectAsStateWithLifecycle()
  val audioState by viewModel.audioState.collectAsStateWithLifecycle()
  val translateState by viewModel.translateState.collectAsStateWithLifecycle()
  val decisionState by viewModel.decisionState.collectAsStateWithLifecycle()
  val matchState by viewModel.matchState.collectAsStateWithLifecycle()
  val imageState by viewModel.imageState.collectAsStateWithLifecycle()

  var pickedDoc by remember { mutableStateOf<PickedFileInfo?>(null) }
  var docPickError by remember { mutableStateOf<String?>(null) }
  var pickedAudio by remember { mutableStateOf<PickedFileInfo?>(null) }
  var audioPickError by remember { mutableStateOf<String?>(null) }

  var translateSource by remember { mutableStateOf("") }
  var targetLanguage by remember { mutableStateOf(StudioLanguage.ENGLISH) }
  var micListening by remember { mutableStateOf(false) }
  var micPurpose by remember { mutableStateOf("translate") }

  var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
  var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

  DisposableEffect(context) {
    val engine =
      TextToSpeech(context.applicationContext) { /* Ready callback handled at speak time */ }
    ttsEngine = engine
    onDispose {
      runCatching { speechRecognizer?.destroy() }
      speechRecognizer = null
      runCatching {
        engine.stop()
        engine.shutdown()
      }
      ttsEngine = null
    }
  }

  fun speakText(text: String, bcp47: String) {
    val engine = ttsEngine ?: return
    val locale = Locale.forLanguageTag(bcp47)
    engine.setLanguage(locale)
    engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "studio_translate_${System.currentTimeMillis()}")
  }

  fun startSpeechCapture(purpose: String) {
    if (micListening) {
      runCatching { speechRecognizer?.stopListening() }
      micListening = false
      return
    }
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      if (purpose == "translate") {
        translateSource = "Speech recognition unavailable on this device."
      } else {
        audioPickError = "Live speech recognition unavailable on this device."
      }
      return
    }
    micPurpose = purpose
    val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { speechRecognizer = it }
    recognizer.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
          micListening = true
        }
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
          micListening = false
        }
        override fun onError(error: Int) {
          micListening = false
        }
        override fun onResults(results: Bundle?) {
          micListening = false
          val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
          if (text.isNotBlank()) {
            if (micPurpose == "translate") {
              translateSource = text
              viewModel.translate(text, targetLanguage) { translated ->
                speakText(translated, targetLanguage.bcp47)
              }
            } else {
              viewModel.analyzeDocument(
                file =
                  PickedFileInfo(
                    displayName = "live_mic_transcript.txt",
                    mimeType = "text/plain",
                    sizeBytes = text.toByteArray().size.toLong(),
                    bytes = text.toByteArray(),
                  ),
                question = "Clean up punctuation and summarize this live voice transcript:",
              )
            }
          }
        }
        override fun onPartialResults(partialResults: Bundle?) {
          val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
          if (partial.isNotBlank() && micPurpose == "translate") {
            translateSource = partial
          }
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      }
    )
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      }
    runCatching { recognizer.startListening(intent) }.onFailure { micListening = false }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        startSpeechCapture(micPurpose)
      } else if (micPurpose == "translate") {
        translateSource = "Microphone permission is required for voice input."
      } else {
        audioPickError = "Microphone permission is required for live capture."
      }
    }

  fun requestMic(purpose: String) {
    micPurpose = purpose
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      startSpeechCapture(purpose)
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val docPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          readPickedFile(context, uri)
            .onSuccess {
              pickedDoc = it
              docPickError = null
            }
            .onFailure {
              docPickError = it.localizedMessage ?: "Failed to load file."
            }
        }
      }
    }

  val audioPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          readPickedFile(context, uri)
            .onSuccess {
              pickedAudio = it
              audioPickError = null
            }
            .onFailure {
              audioPickError = it.localizedMessage ?: "Failed to load audio."
            }
        }
      }
    }

  Column(
    modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column {
      Text(
        text = "Elena AI Studio",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = colorScheme.onBackground,
      )
      Text(
        text = selectedTool.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      StudioTool.entries.forEach { tool ->
        FilterChip(
          selected = selectedTool == tool,
          onClick = { viewModel.selectTool(tool) },
          label = { Text(tool.label) },
          modifier = Modifier.testTag(tool.testTag),
        )
      }
    }

    when (selectedTool) {
      StudioTool.SEARCH ->
        GroundedToolCard(
          title = "Google Search Grounding",
          placeholder = "Ask about current news, facts, or web topics…",
          buttonLabel = "Search Web",
          testPrefix = "studio_search",
          state = searchState,
          onSubmit = viewModel::runSearch,
        )
      StudioTool.GUARD ->
        StudioMultiAgentGuardCard()
      StudioTool.RESEARCH ->
        ResearchReportCard(
          state = researchState,
          onRunResearch = viewModel::runResearch,
        )
      StudioTool.MAPS ->
        GroundedToolCard(
          title = "Google Maps Grounding",
          placeholder = "Find cafes, pharmacies, hospitals, or landmarks…",
          buttonLabel = "Search Places",
          testPrefix = "studio_maps",
          state = mapsState,
          onSubmit = viewModel::runMaps,
        )
      StudioTool.CHAT ->
        StudioChatCard(
          chatMode = chatMode,
          messages = chatMessages,
          busy = chatBusy,
          error = chatError,
          onSelectMode = viewModel::selectChatMode,
          onSendMessage = viewModel::sendChatMessage,
          onClearChat = viewModel::clearChat,
        )
      StudioTool.DOCS ->
        FileAnalysisCard(
          title = "Document & File Analysis",
          pickButtonLabel = "Pick File",
          runButtonLabel = "Analyze File",
          questionHint = "Question or summary instructions (optional)",
          pickedFile = pickedDoc,
          fileError = docPickError,
          state = docsState,
          testPrefix = "studio_docs",
          onPickFile = {
            docPicker.launch(
              arrayOf(
                "application/pdf",
                "text/plain",
                "text/csv",
                "text/markdown",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
              )
            )
          },
          onRun = { q -> viewModel.analyzeDocument(pickedDoc, q) },
        )
      StudioTool.AUDIO ->
        FileAnalysisCard(
          title = "Audio Transcription",
          pickButtonLabel = "Pick Audio",
          runButtonLabel = "Transcribe Audio",
          questionHint = "Extra instructions (e.g. translate to English)",
          pickedFile = pickedAudio,
          fileError = audioPickError,
          state = audioState,
          testPrefix = "studio_audio",
          isAudio = true,
          isMicListening = micListening && micPurpose == "audio",
          onPickFile = { audioPicker.launch(arrayOf("audio/*")) },
          onMicClick = { requestMic("audio") },
          onRun = { q -> viewModel.transcribeAudio(pickedAudio, q) },
        )
      StudioTool.TRANSLATE ->
        TranslateCard(
          sourceText = translateSource,
          onSourceChange = { translateSource = it },
          targetLanguage = targetLanguage,
          onSelectLanguage = { targetLanguage = it },
          isMicListening = micListening && micPurpose == "translate",
          onMicClick = { requestMic("translate") },
          onTranslate = {
            viewModel.translate(translateSource, targetLanguage) { translated ->
              speakText(translated, targetLanguage.bcp47)
            }
          },
          onSpeakOutput = { text -> speakText(text, targetLanguage.bcp47) },
          state = translateState,
        )
      StudioTool.DECIDE ->
        DecisionCard(
          state = decisionState,
          onEvaluate = viewModel::evaluateDecision,
        )
      StudioTool.MATCH ->
        SemanticMatchCard(
          notes = savedNotes,
          state = matchState,
          onRunMatch = viewModel::runSemanticMatch,
        )
      StudioTool.IMAGE ->
        ImageGenCard(
          state = imageState,
          onGenerate = viewModel::generateImage,
        )
      StudioTool.SCENE_3D -> Studio3DSceneCard()
      StudioTool.GAME -> Studio2DGameCard()
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = colorScheme.surfaceVariant.copy(alpha = 0.35f),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text =
          "Powered natively by Firebase AI Logic, Firestore, local Room SQLite, Android Speech & TTS. " +
            "Includes multi-step Search-grounded Research and native 3D Neural Core. " +
            "Web-only APIs (Cloud SQL PostgreSQL, Lyria music, Veo/Omni video, Genie 4, server-only Interactions Deep Research, Three.js) " +
            "are not exposed in Firebase AI Logic for Android.",
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(12.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
  }
}
