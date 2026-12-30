package com.example.multiagent.guard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Persistent top banner displayed whenever [CommandLoopGuardrailEngine] has latched
 * into LOCKED_OVERRIDE_REQUIRED due to an infinite command execution loop.
 */
@Composable
fun LoopGuardrailPersistentBanner(
  state: LoopGuardrailUiState,
  onOpenOverrideDialog: () -> Unit,
  onManualOverrideNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!state.isLocked) return
  val incident = state.activeIncident

  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
    modifier = modifier.fillMaxWidth().testTag("loop_guardrail_locked_banner"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.WarningAmber,
          contentDescription = "Infinite Loop Locked",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "লুপ গার্ড লকড — Manual Override প্রয়োজন",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text =
              incident?.reasonBn
                ?: "অবিরাম কমান্ড লুপ শনাক্ত হওয়ায় স্বয়ংক্রিয় এক্সিকিউশন বন্ধ আছে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpenOverrideDialog,
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 48.dp)
              .testTag("loop_banner_inspect_button"),
        ) {
          Text("বিস্তারিত দেখুন")
        }
        Button(
          onClick = onManualOverrideNow,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 48.dp)
              .testTag("loop_banner_override_button"),
        ) {
          Text("Manual Override", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/**
 * Blocking review dialog shown when an infinite command execution loop trips the guardrail.
 */
@Composable
fun LoopGuardrailManualOverrideDialog(
  incident: LoopDetectionIncident,
  onApproveManualOverride: () -> Unit,
  onEngageKillSwitch: () -> Unit,
  onDismissKeepLocked: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismissKeepLocked,
    icon = {
      Icon(
        imageVector = Icons.Outlined.GppBad,
        contentDescription = "Infinite Command Loop Detected",
        tint = MaterialTheme.colorScheme.error,
      )
    },
    title = {
      Text(
        text = "অবিরাম কমান্ড লুপ শনাক্ত",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${incident.pattern.codeEn} • ${incident.pattern.labelBn}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
              text = incident.reasonBn,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }

        if (incident.recentSequence.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "শনাক্তকৃত কমান্ড ট্রেস (${incident.repeatCount}x):",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = incident.recentSequence.joinToString(" -> "),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Text(
          text =
            "ভয়েস লুপ বা পুনরাবৃত্তিমূলক ট্রিগার দিয়ে এটি আনলক হবে না। চালু করতে চাইলে নিচ থেকে Manual Override চাপুন অথবা Kill Switch চালু করুন।",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
          onClick = onEngageKillSwitch,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("loop_dialog_kill_button"),
        ) {
          Text(
            text = "TERMINATE / Kill Switch চালু করুন",
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onApproveManualOverride,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        modifier =
          Modifier.heightIn(min = 48.dp).testTag("loop_dialog_override_button"),
      ) {
        Text("Manual Override & Resume", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismissKeepLocked,
        modifier =
          Modifier.heightIn(min = 48.dp).testTag("loop_dialog_dismiss_button"),
      ) {
        Text("লক রাখুন / অডিট দেখুন")
      }
    },
  )
}

/**
 * Dashboard telemetry & manual override card for [CommandLoopGuardrailEngine].
 */
@Composable
fun LoopGuardrailDashboardCard(
  state: LoopGuardrailUiState,
  onManualOverride: () -> Unit,
  onResetWindow: () -> Unit,
  onInspectIncident: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isLocked = state.isLocked
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.medium,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (isLocked) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.outline,
      ),
    modifier = modifier.fillMaxWidth().testTag("loop_guardrail_dashboard_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = if (isLocked) Icons.Outlined.Loop else Icons.Outlined.Shield,
            contentDescription = "Command Loop Guardrail",
            tint = if (isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = "ইনফিনিট লুপ গার্ডরেল ইঞ্জিন",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Surface(
          color =
            if (isLocked) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.tertiaryContainer,
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            text = if (isLocked) "LOCKED" else "PROTECTED",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (isLocked) MaterialTheme.colorScheme.onErrorContainer
              else MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "উইন্ডো কমান্ড: ${state.windowCommandCount}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "লুপ ব্লক: ${state.totalLoopsPrevented}",
          style = MaterialTheme.typography.bodySmall,
          color =
            if (state.totalLoopsPrevented > 0) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "ওভাররাইড: ${state.totalOverridesApplied}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }

      state.activeIncident?.let { incident ->
        Surface(
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${incident.pattern.codeEn} • ${incident.offendingDisplay}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
              text = incident.reasonBn,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
      }
        ?: state.lastOverrideNoteBn?.let { note ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = note,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
        }

      if (isLocked) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onInspectIncident,
            modifier =
              Modifier.weight(1f)
                .heightIn(min = 48.dp)
                .testTag("loop_card_inspect_button"),
          ) {
            Text("ট্রেস দেখুন")
          }
          Button(
            onClick = onManualOverride,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
              ),
            modifier =
              Modifier.weight(1f)
                .heightIn(min = 48.dp)
                .testTag("loop_card_override_button"),
          ) {
            Text("Manual Override", fontWeight = FontWeight.Bold)
          }
        }
      } else {
        OutlinedButton(
          onClick = onResetWindow,
          enabled = state.windowCommandCount > 0,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("loop_card_reset_window_button"),
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("ট্র্যাকিং উইন্ডো রিসেট করুন")
        }
      }
    }
  }
}
