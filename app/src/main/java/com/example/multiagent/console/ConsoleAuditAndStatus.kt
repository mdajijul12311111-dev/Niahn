package com.example.multiagent.console

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VoiceChat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AuditLogEntry
import com.example.multiagent.AuditSeverity
import com.example.multiagent.MultiAgentUiState
import com.example.multiagent.settings.AppLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AgentCardUi(
  val title: String,
  val statusLabel: String,
  val subtitle: String,
  val icon: ImageVector,
  val accentColor: Color,
  val testTag: String,
)

sealed interface AuditCloudSyncState {
  data object Syncing : AuditCloudSyncState
  data class Synced(val count: Int) : AuditCloudSyncState
  data class Error(val message: String) : AuditCloudSyncState
}

/**
 * Merges local in-memory/Room audit entries with authoritative Firestore entries,
 * collapsing matching local entries emitted within [dedupWindowMs] of a cloud write
 * and ensuring every returned [AuditLogEntry.id] is strictly unique for LazyColumn keys.
 */
internal fun mergeAuditLogs(
  local: List<AuditLogEntry>,
  cloud: List<AuditLogEntry>,
  dedupWindowMs: Long = 15_000L,
): List<AuditLogEntry> {
  val unmatchedLocal =
    local.filter { loc ->
      cloud.none { cld ->
        cld.source == loc.source &&
          cld.message == loc.message &&
          cld.severity == loc.severity &&
          kotlin.math.abs(cld.timestampMs - loc.timestampMs) <= dedupWindowMs
      }
    }
  val merged = (cloud + unmatchedLocal).sortedByDescending { it.timestampMs }.take(150)
  val usedIds = HashSet<Long>(merged.size)
  var nextSyntheticId = -1L
  return merged.map { entry ->
    if (usedIds.add(entry.id)) {
      entry
    } else {
      while (!usedIds.add(nextSyntheticId)) {
        nextSyntheticId--
      }
      entry.copy(id = nextSyntheticId--)
    }
  }
}

@Composable
fun ConsoleHeader(
  killSwitchEngaged: Boolean,
  isLoopLocked: Boolean,
  isDarkTheme: Boolean,
  voiceFeedbackEnabled: Boolean,
  onToggleVoiceFeedback: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  appLanguage: AppLanguage = AppLanguage.ENGLISH,
  onToggleLanguage: () -> Unit = {},
  operatorSyncLabel: String? = null,
  showLegacyNavButtons: Boolean = false,
  onOpenPersonaManager: () -> Unit = {},
  onOpenGuardConfig: () -> Unit = {},
  onOpenVoiceStudio: () -> Unit = {},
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
        if (showLegacyNavButtons) {
          IconButton(
            onClick = onOpenPersonaManager,
            modifier = Modifier.testTag("open_persona_manager_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.RecordVoiceOver,
              contentDescription = stringResource(R.string.console_open_persona_manager_cd),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = onOpenGuardConfig,
            modifier = Modifier.testTag("open_guard_config_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Tune,
              contentDescription = stringResource(R.string.console_open_guard_config_cd),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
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
      if (!operatorSyncLabel.isNullOrBlank()) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Text(
            text = operatorSyncLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
      if (showLegacyNavButtons) {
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
      } else {
        LanguageSwitchChip(
          language = appLanguage,
          onToggle = onToggleLanguage,
        )
      }
    }
  }
}

@Composable
fun GuardAlertAndMetrics(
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
        value = "${uiState.sessionActionCount}/${uiState.guardConfig.maxActionsPerSession}",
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
fun AgentStatusGrid(cards: List<AgentCardUi>) {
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
fun AuditLogSection(
  logs: List<AuditLogEntry>,
  totalCount: Int,
  queryState: AuditQueryState,
  onQueryChange: (AuditQueryState) -> Unit,
  onExportLogs: () -> Unit = {},
  onClearLogs: () -> Unit,
  cloudSyncState: AuditCloudSyncState = AuditCloudSyncState.Syncing,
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
        filteredCount = logs.size,
        totalCount = totalCount,
        queryState = queryState,
        onQueryChange = onQueryChange,
        onExportLogs = onExportLogs,
        onClearLogs = onClearLogs,
        cloudSyncState = cloudSyncState,
      )
      if (logs.isEmpty()) {
        AuditLogEmptyState(
          hasActiveFilters = totalCount > 0 && queryState.hasActiveFilters,
          onResetFilters = { onQueryChange(queryState.cleared()) },
        )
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
fun AuditLogHeader(
  filteredCount: Int = 0,
  totalCount: Int,
  queryState: AuditQueryState,
  onQueryChange: (AuditQueryState) -> Unit,
  onExportLogs: () -> Unit = {},
  onClearLogs: () -> Unit,
  cloudSyncState: AuditCloudSyncState = AuditCloudSyncState.Syncing,
) {
  val syncColor =
    when (cloudSyncState) {
      AuditCloudSyncState.Syncing -> MaterialTheme.colorScheme.primary
      is AuditCloudSyncState.Synced -> MaterialTheme.colorScheme.tertiary
      is AuditCloudSyncState.Error -> MaterialTheme.colorScheme.error
    }
  val syncIcon =
    when (cloudSyncState) {
      AuditCloudSyncState.Syncing -> Icons.Outlined.CloudSync
      is AuditCloudSyncState.Synced -> Icons.Outlined.CloudDone
      is AuditCloudSyncState.Error -> Icons.Outlined.CloudOff
    }
  val syncLabel =
    when (cloudSyncState) {
      AuditCloudSyncState.Syncing -> stringResource(R.string.console_audit_cloud_syncing)
      is AuditCloudSyncState.Synced ->
        stringResource(R.string.console_audit_cloud_synced, cloudSyncState.count)
      is AuditCloudSyncState.Error -> stringResource(R.string.console_audit_cloud_error)
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Outlined.History,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text =
            if (queryState.hasActiveFilters) {
              "${stringResource(R.string.audit_log_title)} (${stringResource(R.string.audit_filtered_count, filteredCount, totalCount)})"
            } else {
              "${stringResource(R.string.audit_log_title)} ($totalCount)"
            },
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onExportLogs,
          enabled = totalCount > 0,
          modifier = Modifier.testTag("audit_log_export_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = stringResource(R.string.audit_log_export_cd),
            tint =
              if (totalCount > 0) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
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
    }
    Surface(
      shape = CircleShape,
      color = syncColor.copy(alpha = 0.12f),
      border = BorderStroke(1.dp, syncColor.copy(alpha = 0.40f)),
      modifier = Modifier.testTag("audit_cloud_sync_badge"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = syncIcon,
          contentDescription = null,
          tint = syncColor,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = syncLabel,
          style = MaterialTheme.typography.labelSmall,
          color = syncColor,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (cloudSyncState is AuditCloudSyncState.Error && cloudSyncState.message.isNotBlank()) {
      Text(
        text = cloudSyncState.message,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    AuditLogSearchAndFilterControls(
      queryState = queryState,
      onQueryChange = onQueryChange,
    )
  }
}

@Composable
fun AuditLogEmptyState(
  hasActiveFilters: Boolean = false,
  onResetFilters: () -> Unit = {},
) {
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
        text =
          stringResource(
            if (hasActiveFilters) R.string.audit_no_matches_title else R.string.audit_log_empty
          ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (hasActiveFilters) {
        OutlinedButton(
          onClick = onResetFilters,
          modifier = Modifier.heightIn(min = 48.dp).testTag("audit_empty_reset_filters_button"),
        ) {
          Text(stringResource(R.string.audit_no_matches_action))
        }
      }
    }
  }
}

@Composable
fun AuditLogRow(entry: AuditLogEntry) {
  val severityColor =
    when (entry.severity) {
      AuditSeverity.INFO -> MaterialTheme.colorScheme.primary
      AuditSeverity.SUCCESS -> MaterialTheme.colorScheme.tertiary
      AuditSeverity.BLOCKED -> MaterialTheme.colorScheme.secondary
      AuditSeverity.CRITICAL -> MaterialTheme.colorScheme.error
    }
  val persona = remember(entry.id, entry.personaTag, entry.message, entry.source) {
    resolveEntryPersona(entry)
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
          if (persona != null) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            ) {
              Text(
                text = persona.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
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
