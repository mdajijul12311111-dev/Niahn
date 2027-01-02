package com.example.multiagent.console

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AgentPersona
import com.example.multiagent.AiResponseState
import com.example.multiagent.SafeAction
import com.example.multiagent.voice.SpeechPhraseCaptureButton
import java.util.Locale

@Composable
fun CommandInputSection(
  commandInput: String,
  onCommandChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onVoiceCommandCaptured: (String) -> Unit,
  onQuickAction: (SafeAction) -> Unit,
  aiState: AiResponseState,
  activePersona: AgentPersona,
  ttsState: ConsoleTtsState,
  onPreviewVoice: () -> Unit,
  onStopSpeaking: () -> Unit,
  onPersonaSelected: (AgentPersona) -> Unit,
) {
  var speechStatusHint by rememberSaveable { mutableStateOf<String?>(null) }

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
            modifier =
              Modifier.heightIn(min = 48.dp)
                .testTag("persona_chip_${persona.name.lowercase(Locale.ROOT)}"),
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SpeechPhraseCaptureButton(
          onPhraseCaptured = { spoken ->
            onVoiceCommandCaptured(spoken)
          },
          onStatusMessage = { msg -> speechStatusHint = msg },
          testTag = "console_mic_command_button",
          languageTag = "bn-BD",
        )
        if (!speechStatusHint.isNullOrBlank()) {
          Text(
            text = speechStatusHint.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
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
