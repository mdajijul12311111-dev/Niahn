package com.example.multiagent.studio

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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.multiagent.AiResponseState
import com.example.multiagent.MultiAgentViewModel
import com.example.multiagent.SafeAction

@Composable
fun StudioMultiAgentGuardCard(
  modifier: Modifier = Modifier,
  multiAgentViewModel: MultiAgentViewModel = viewModel(factory = MultiAgentViewModel.provideFactory()),
) {
  val state by multiAgentViewModel.uiState.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme
  var prompt by remember { mutableStateOf("") }

  Card(
    modifier = modifier.fillMaxWidth().testTag("studio_guard_card"),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector =
              when {
                state.killSwitchEngaged -> Icons.Filled.Warning
                state.loopGuardrailState.isLocked -> Icons.Filled.Lock
                else -> Icons.Filled.Shield
              },
            contentDescription = "Guardrail status",
            tint =
              when {
                state.killSwitchEngaged || state.loopGuardrailState.isLocked -> colorScheme.error
                else -> colorScheme.tertiary
              },
          )
          Column {
            Text(
              text = "Multi-Agent Guard & Loop Console",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                when {
                  state.killSwitchEngaged -> "Kill Switch Engaged"
                  state.loopGuardrailState.isLocked -> "Locked — Manual Override Required"
                  else -> "Monitoring Active"
                },
              style = MaterialTheme.typography.labelSmall,
              color =
                if (state.killSwitchEngaged || state.loopGuardrailState.isLocked) {
                  colorScheme.error
                } else {
                  colorScheme.tertiary
                },
            )
          }
        }
        IconButton(
          onClick = multiAgentViewModel::clearSession,
          modifier = Modifier.testTag("studio_guard_clear_button"),
        ) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear guard session")
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.killSwitchEngaged) {
          Button(
            onClick = multiAgentViewModel::resetKillSwitch,
            modifier = Modifier.weight(1f).testTag("studio_guard_reset_kill_button"),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Reset kill switch")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Arm Guard")
          }
        } else {
          Button(
            onClick = { multiAgentViewModel.engageKillSwitch("Manual engage from Guard console") },
            colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error),
            modifier = Modifier.weight(1f).testTag("studio_guard_engage_kill_button"),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = "Engage kill switch")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Kill Switch")
          }
        }
        if (state.loopGuardrailState.isLocked) {
          OutlinedButton(
            onClick = { multiAgentViewModel.applyLoopManualOverride() },
            modifier = Modifier.weight(1f).testTag("studio_guard_override_button"),
          ) {
            Text("Override Lock")
          }
        } else {
          OutlinedButton(
            onClick = multiAgentViewModel::resetLoopWindow,
            modifier = Modifier.weight(1f).testTag("studio_guard_reset_window_button"),
          ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset loop window")
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reset Window")
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text =
              "Loop Turns: ${state.activeLoopTurnCount}/${state.maxLoopTurns}  •  " +
                "Actions: ${state.sessionActionCount}  •  " +
                "Prevented: ${state.loopGuardrailState.totalLoopsPrevented}",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurface,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Max Loop Turns:",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
            IconButton(
              onClick = { multiAgentViewModel.setMaxLoopTurns(state.maxLoopTurns - 1) },
              enabled = state.maxLoopTurns > 1,
              modifier = Modifier.testTag("studio_guard_turns_minus"),
            ) {
              Icon(Icons.Filled.Remove, contentDescription = "Decrease max loop turns")
            }
            Text(
              text = "${state.maxLoopTurns}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            IconButton(
              onClick = { multiAgentViewModel.setMaxLoopTurns(state.maxLoopTurns + 1) },
              enabled = state.maxLoopTurns < 20,
              modifier = Modifier.testTag("studio_guard_turns_plus"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = "Increase max loop turns")
            }
          }
        }
      }

      Text(
        text = "Guarded Safe Actions",
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.primary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SafeAction.entries.forEach { action ->
          OutlinedButton(
            onClick = { multiAgentViewModel.dispatchSafeAction(action, source = "STUDIO_GUARD") },
            modifier = Modifier.weight(1f).testTag("studio_guard_action_${action.commandKeyword}"),
          ) {
            Text(action.displayName.take(5), maxLines = 1, style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      if (!state.lastGuardDecisionText.isNullOrBlank()) {
        Text(
          text = "Last decision: ${state.lastGuardDecisionText}",
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))

      Text(
        text = "Guarded Gemini Loop Turn",
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.primary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = prompt,
          onValueChange = { prompt = it },
          placeholder = { Text("Dispatch guarded prompt…") },
          modifier = Modifier.weight(1f).testTag("studio_guard_prompt_input"),
          maxLines = 2,
        )
        IconButton(
          onClick = {
            val clean = prompt.trim()
            if (clean.isNotEmpty()) {
              multiAgentViewModel.sendAgentPrompt(clean, source = "STUDIO_GUARD")
              prompt = ""
            }
          },
          enabled = !state.isLoopRunning && prompt.isNotBlank(),
          modifier = Modifier.testTag("studio_guard_send_button"),
        ) {
          if (state.isLoopRunning) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send guarded Gemini prompt")
          }
        }
      }

      when (val ai = state.aiState) {
        is AiResponseState.Streaming -> {
          Surface(shape = RoundedCornerShape(12.dp), color = colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Text(ai.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
          }
        }
        is AiResponseState.Success -> {
          Surface(shape = RoundedCornerShape(12.dp), color = colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Text(ai.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
          }
        }
        is AiResponseState.Error -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              ai.message,
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        AiResponseState.Loading -> {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Running guarded Gemini turn…", style = MaterialTheme.typography.bodySmall)
          }
        }
        AiResponseState.Idle -> Unit
      }

      if (state.communicationLog.isNotEmpty()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Recent Loop Trace (${state.communicationLog.size})",
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          state.communicationLog.takeLast(5).reversed().forEach { entry ->
            Text(
              text = "[${entry.role.label}] ${entry.content}",
              style = MaterialTheme.typography.labelSmall,
              color = if (entry.isBlocked) colorScheme.error else colorScheme.onSurfaceVariant,
              maxLines = 2,
            )
          }
        }
      }
    }
  }
}
