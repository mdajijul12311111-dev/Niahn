package com.example.multiagent.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun StudioStatusBlock(
  state: StudioResultState<*>,
  idleText: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  when (state) {
    is StudioResultState.Idle -> {
      Text(
        text = idleText,
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }
    is StudioResultState.Loading -> {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = state.statusText,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurface,
        )
      }
    }
    is StudioResultState.Error -> {
      Surface(
        color = colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = state.message,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onErrorContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }
    is StudioResultState.Success -> Unit
  }
}

@Composable
internal fun GroundedToolCard(
  title: String,
  placeholder: String,
  buttonLabel: String,
  testPrefix: String,
  state: StudioResultState<GroundedResult>,
  onSubmit: (String) -> Unit,
) {
  var query by remember(testPrefix) { mutableStateOf("") }
  val uriHandler = LocalUriHandler.current
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth().testTag("${testPrefix}_input"),
        singleLine = false,
        maxLines = 3,
      )
      Button(
        onClick = { onSubmit(query) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("${testPrefix}_submit_button"),
      ) {
        Icon(Icons.Filled.Search, contentDescription = buttonLabel)
        Spacer(modifier = Modifier.width(8.dp))
        Text(buttonLabel)
      }
      StudioStatusBlock(state = state, idleText = "Grounded answers and cited sources appear here.")
      if (state is StudioResultState.Success) {
        Text(
          text = state.data.text,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurface,
        )
        if (state.data.sources.isNotEmpty()) {
          HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
          Text(
            text = "Sources (${state.data.sources.size})",
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary,
          )
          state.data.sources.forEachIndexed { idx, source ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colorScheme.surface,
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { runCatching { uriHandler.openUri(source.uri) } }
                  .testTag("${testPrefix}_source_$idx"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = source.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                  )
                  Text(
                    text = source.uri,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = "Open source",
                  tint = colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun ResearchReportCard(
  state: StudioResultState<ResearchReport>,
  onRunResearch: (String) -> Unit,
) {
  var topic by remember { mutableStateOf("") }
  val uriHandler = LocalUriHandler.current
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "Multi-Step Web Research",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "Plans 3 targeted sub-queries, executes Google Search grounding on each, and synthesizes a cited brief.",
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = topic,
        onValueChange = { topic = it },
        label = { Text("Research topic or deep question") },
        modifier = Modifier.fillMaxWidth().testTag("studio_research_input"),
        maxLines = 3,
      )
      Button(
        onClick = { onRunResearch(topic) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("studio_research_submit_button"),
      ) {
        Icon(Icons.Filled.Search, contentDescription = "Start research")
        Spacer(modifier = Modifier.width(8.dp))
        Text("Run Research Report")
      }
      StudioStatusBlock(state = state, idleText = "Your step-by-step cited brief will appear here.")
      if (state is StudioResultState.Success) {
        val report = state.data
        if (report.subQueries.isNotEmpty()) {
          Text(
            text = "Planned angles: ${report.subQueries.joinToString(" • ")}",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.primary,
          )
        }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = report.summaryMarkdown,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
          )
        }
        if (report.sources.isNotEmpty()) {
          HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
          Text(
            text = "Cited Sources (${report.sources.size})",
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary,
          )
          report.sources.forEachIndexed { idx, source ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colorScheme.surface,
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { runCatching { uriHandler.openUri(source.uri) } }
                  .testTag("studio_research_source_$idx"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = source.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                  )
                  Text(
                    text = source.uri,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = "Open source",
                  tint = colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun StudioChatCard(
  chatMode: StudioChatMode,
  messages: List<StudioChatMessage>,
  busy: Boolean,
  error: String?,
  onSelectMode: (StudioChatMode) -> Unit,
  onSendMessage: (String) -> Unit,
  onClearChat: () -> Unit,
) {
  var input by remember { mutableStateOf("") }
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Multi-Mode Gemini Chat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        IconButton(
          onClick = onClearChat,
          enabled = messages.isNotEmpty() && !busy,
          modifier = Modifier.testTag("studio_chat_clear_button"),
        ) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear chat history")
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioChatMode.entries.forEach { mode ->
          FilterChip(
            selected = chatMode == mode,
            onClick = { onSelectMode(mode) },
            label = { Text(mode.label) },
            modifier = Modifier.testTag(mode.testTag),
          )
        }
      }
      Text(
        text = "Active model: ${chatMode.modelHint}",
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurfaceVariant,
      )
      if (messages.isEmpty()) {
        Text(
          text = "Ask anything with persistent conversation history. Switch between Fast, General, and Deep reasoning.",
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          messages.forEach { msg ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (msg.isUser) colorScheme.primaryContainer else colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(
                  text = if (msg.isUser) "You" else "Elena (${msg.modeLabel})",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = if (msg.isUser) colorScheme.onPrimaryContainer else colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = msg.text.ifBlank { if (busy) "Thinking…" else "" },
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (msg.isUser) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
      if (!error.isNullOrBlank()) {
        Surface(
          color = colorScheme.errorContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = input,
          onValueChange = { input = it },
          placeholder = { Text("Ask Elena…") },
          modifier = Modifier.weight(1f).testTag("studio_chat_input"),
          maxLines = 3,
        )
        IconButton(
          onClick = {
            val clean = input.trim()
            if (clean.isNotEmpty()) {
              onSendMessage(clean)
              input = ""
            }
          },
          enabled = !busy && input.isNotBlank(),
          modifier = Modifier.testTag("studio_chat_send_button"),
        ) {
          if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send chat message")
          }
        }
      }
    }
  }
}

@Composable
internal fun FileAnalysisCard(
  title: String,
  pickButtonLabel: String,
  runButtonLabel: String,
  questionHint: String,
  pickedFile: PickedFileInfo?,
  fileError: String?,
  state: StudioResultState<String>,
  testPrefix: String,
  isAudio: Boolean = false,
  isMicListening: Boolean = false,
  onPickFile: () -> Unit,
  onMicClick: (() -> Unit)? = null,
  onRun: (String) -> Unit,
) {
  var prompt by remember(testPrefix) { mutableStateOf("") }
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onPickFile,
          modifier = Modifier.weight(1f).testTag("${testPrefix}_pick_button"),
        ) {
          Icon(
            if (isAudio) Icons.Filled.GraphicEq else Icons.Filled.AttachFile,
            contentDescription = pickButtonLabel,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(pickButtonLabel)
        }
        if (onMicClick != null) {
          OutlinedButton(
            onClick = onMicClick,
            modifier = Modifier.testTag("${testPrefix}_mic_button"),
          ) {
            Icon(Icons.Filled.Mic, contentDescription = "Live microphone transcription")
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isMicListening) "Stop" else "Mic")
          }
        }
      }
      if (pickedFile != null) {
        val kb = (pickedFile.sizeBytes / 1024L).coerceAtLeast(1L)
        Text(
          text = "Selected: ${pickedFile.displayName} (${pickedFile.mimeType}, ${kb} KB)",
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.primary,
        )
      }
      if (!fileError.isNullOrBlank()) {
        Text(
          text = fileError,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.error,
        )
      }
      OutlinedTextField(
        value = prompt,
        onValueChange = { prompt = it },
        label = { Text(questionHint) },
        modifier = Modifier.fillMaxWidth().testTag("${testPrefix}_prompt_input"),
        maxLines = 3,
      )
      Button(
        onClick = { onRun(prompt) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("${testPrefix}_run_button"),
      ) {
        Text(runButtonLabel)
      }
      StudioStatusBlock(
        state = state,
        idleText = "Select a file under 20 MB (inlineData) to analyze with Gemini.",
      )
      if (state is StudioResultState.Success) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = state.data,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }
  }
}

@Composable
internal fun TranslateCard(
  sourceText: String,
  onSourceChange: (String) -> Unit,
  targetLanguage: StudioLanguage,
  onSelectLanguage: (StudioLanguage) -> Unit,
  isMicListening: Boolean,
  onMicClick: () -> Unit,
  onTranslate: () -> Unit,
  onSpeakOutput: (String) -> Unit,
  state: StudioResultState<String>,
) {
  val colorScheme = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Voice & Text Translation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        text = "Target language",
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurfaceVariant,
      )
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StudioLanguage.entries.chunked(3).forEach { rowItems ->
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            rowItems.forEach { lang ->
              FilterChip(
                selected = targetLanguage == lang,
                onClick = { onSelectLanguage(lang) },
                label = { Text(lang.label.substringBefore(" ")) },
                modifier = Modifier.testTag("studio_translate_lang_${lang.name.lowercase()}"),
              )
            }
          }
        }
      }
      OutlinedTextField(
        value = sourceText,
        onValueChange = onSourceChange,
        label = { Text("Text or live speech to translate") },
        modifier = Modifier.fillMaxWidth().testTag("studio_translate_input"),
        maxLines = 4,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onMicClick,
          modifier = Modifier.weight(1f).testTag("studio_translate_mic_button"),
        ) {
          Icon(Icons.Filled.Mic, contentDescription = "Speak to translate")
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isMicListening) "Listening…" else "Speak")
        }
        Button(
          onClick = onTranslate,
          enabled = state !is StudioResultState.Loading,
          modifier = Modifier.weight(1f).testTag("studio_translate_run_button"),
        ) {
          Text("Translate")
        }
      }
      StudioStatusBlock(state = state, idleText = "Tap Speak or enter text for fast Gemini translation + speech output.")
      if (state is StudioResultState.Success) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = state.data,
              style = MaterialTheme.typography.bodyLarge,
              color = colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { onSpeakOutput(state.data) },
              modifier = Modifier.testTag("studio_translate_speak_button"),
            ) {
              Icon(Icons.Filled.VolumeUp, contentDescription = "Speak translated text", tint = colorScheme.primary)
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun DecisionCard(
  state: StudioResultState<DecisionResult>,
  onEvaluate: (String, String) -> Unit,
) {
  var statement by remember { mutableStateOf("") }
  var criteria by remember { mutableStateOf("") }
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Sort, Score & Decide", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      OutlinedTextField(
        value = statement,
        onValueChange = { statement = it },
        label = { Text("Proposal, message, or item to check") },
        modifier = Modifier.fillMaxWidth().testTag("studio_decide_statement_input"),
        maxLines = 4,
      )
      OutlinedTextField(
        value = criteria,
        onValueChange = { criteria = it },
        label = { Text("Rubric / criteria (optional)") },
        modifier = Modifier.fillMaxWidth().testTag("studio_decide_criteria_input"),
        maxLines = 2,
      )
      Button(
        onClick = { onEvaluate(statement, criteria) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("studio_decide_run_button"),
      ) {
        Text("Evaluate Decision")
      }
      StudioStatusBlock(state = state, idleText = "Returns calibrated Yes/No verdict, category, and 0–100 rubric score.")
      if (state is StudioResultState.Success) {
        val d = state.data
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(
                imageVector = if (d.verdict) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = if (d.verdict) "Approved" else "Rejected",
                tint = if (d.verdict) colorScheme.tertiary else colorScheme.error,
              )
              Text(
                text = if (d.verdict) "YES / PASS" else "NO / HOLD",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (d.verdict) colorScheme.tertiary else colorScheme.error,
              )
              Spacer(modifier = Modifier.weight(1f))
              Text(
                text = d.category,
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.primary,
              )
            }
            Text("Rubric Score: ${d.rubricScore}/100  •  Confidence: ${d.confidenceScore}%", style = MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(
              progress = { (d.rubricScore / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(d.reasoning, style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurface)
          }
        }
      }
    }
  }
}

@Composable
internal fun SemanticMatchCard(
  notes: List<String>,
  state: StudioResultState<List<MatchEntry>>,
  onRunMatch: (String, List<String>) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var extraItem by remember { mutableStateOf("") }
  var localItems by remember { mutableStateOf<List<String>>(emptyList()) }
  val allCandidates = remember(notes, localItems) { (notes + localItems).filter { it.isNotBlank() } }
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Smart Search & Match", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        text = "Searching ${allCandidates.size} saved notes/items semantically via Gemini structured scoring.",
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          value = extraItem,
          onValueChange = { extraItem = it },
          label = { Text("Add quick item to index") },
          modifier = Modifier.weight(1f).testTag("studio_match_add_input"),
          singleLine = true,
        )
        OutlinedButton(
          onClick = {
            if (extraItem.isNotBlank()) {
              localItems = localItems + extraItem.trim()
              extraItem = ""
            }
          },
          modifier = Modifier.testTag("studio_match_add_button"),
        ) {
          Text("Add")
        }
      }
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Semantic search query") },
        modifier = Modifier.fillMaxWidth().testTag("studio_match_query_input"),
        singleLine = true,
      )
      Button(
        onClick = { onRunMatch(query, allCandidates) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("studio_match_run_button"),
      ) {
        Icon(Icons.Filled.Search, contentDescription = "Rank matches")
        Spacer(modifier = Modifier.width(8.dp))
        Text("Rank Best Matches")
      }
      StudioStatusBlock(state = state, idleText = "Add notes in Settings or above, then search by meaning.")
      if (state is StudioResultState.Success) {
        if (state.data.isEmpty()) {
          Text("No strong matches found.", style = MaterialTheme.typography.bodySmall)
        } else {
          state.data.forEach { entry ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(
                    text = "Match Score: ${entry.score}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                  )
                }
                Text(entry.noteText, style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurface)
                Text(entry.reason, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun ImageGenCard(
  state: StudioResultState<ImageOutput>,
  onGenerate: (String) -> Unit,
) {
  var prompt by remember { mutableStateOf("") }
  val colorScheme = MaterialTheme.colorScheme

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("AI Image Studio (Nano Banana 2.1)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      OutlinedTextField(
        value = prompt,
        onValueChange = { prompt = it },
        label = { Text("Describe the image to create") },
        modifier = Modifier.fillMaxWidth().testTag("studio_image_prompt_input"),
        maxLines = 3,
      )
      Button(
        onClick = { onGenerate(prompt) },
        enabled = state !is StudioResultState.Loading,
        modifier = Modifier.fillMaxWidth().testTag("studio_image_run_button"),
      ) {
        Text("Generate Image")
      }
      StudioStatusBlock(
        state = state,
        idleText = "Uses gemini-nano-banana-2.1 via Firebase AI Logic (requires Blaze plan).",
      )
      if (state is StudioResultState.Success) {
        Image(
          bitmap = state.data.bitmap.asImageBitmap(),
          contentDescription = state.data.prompt,
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
          contentScale = ContentScale.Fit,
        )
      }
    }
  }
}
