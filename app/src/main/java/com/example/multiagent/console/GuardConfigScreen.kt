package com.example.multiagent.console

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.guard.AgentGuardConfig
import com.example.multiagent.guard.GuardrailPreset
import kotlin.math.roundToInt

@Composable
fun GuardConfigScreen(
  appliedConfig: AgentGuardConfig,
  onSaveConfig: (AgentGuardConfig) -> Unit,
  onBack: () -> Unit,
  embeddedInNav: Boolean = false,
  syncStatusLabel: String? = null,
) {
  BackHandler(enabled = !embeddedInNav, onBack = onBack)

  var draft by remember(appliedConfig) { mutableStateOf(appliedConfig.normalized()) }
  var savedNoticeVisible by remember { mutableStateOf(false) }

  val hasChanges = draft != appliedConfig.normalized()
  val activePreset = remember(draft) { GuardrailPreset.matching(draft) }
  val strictnessTarget = remember(draft) { draft.strictnessScore() }
  val animatedStrictness by
    animateFloatAsState(
      targetValue = strictnessTarget,
      animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
      label = "strictnessGauge",
    )

  val updateDraft: (AgentGuardConfig) -> Unit = { next ->
    draft = next.normalized()
    savedNoticeVisible = false
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
      GuardConfigBottomBar(
        hasChanges = hasChanges,
        onResetDefaults = { updateDraft(AgentGuardConfig.BALANCED) },
        onApplyAndSave = {
          onSaveConfig(draft.normalized())
          savedNoticeVisible = true
        },
      )
    },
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
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        ) {
          item {
            GuardConfigTopBar(
              hasChanges = hasChanges,
              showBackButton = !embeddedInNav,
              syncStatusLabel = syncStatusLabel,
              onBack = onBack,
            )
          }
          item {
            AnimatedVisibility(visible = savedNoticeVisible && !hasChanges) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("guard_config_saved_banner"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.guard_config_applied_banner),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
          item {
            ProtectionSummaryAndPresetsCard(
              activePreset = activePreset,
              strictness = animatedStrictness,
              draft = draft,
              onSelectPreset = { preset -> updateDraft(preset.config) },
            )
          }
          if (isWide) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Box(modifier = Modifier.weight(1.1f)) {
                  LoopProtectionSectionCard(draft = draft, onUpdate = updateDraft)
                }
                Column(
                  modifier = Modifier.weight(0.9f),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  RetryPolicySectionCard(draft = draft, onUpdate = updateDraft)
                  ExecutionTimeoutsSectionCard(draft = draft, onUpdate = updateDraft)
                }
              }
            }
          } else {
            item { LoopProtectionSectionCard(draft = draft, onUpdate = updateDraft) }
            item { RetryPolicySectionCard(draft = draft, onUpdate = updateDraft) }
            item { ExecutionTimeoutsSectionCard(draft = draft, onUpdate = updateDraft) }
          }
        }
      }
    }
  }
}

@Composable
private fun GuardConfigTopBar(
  hasChanges: Boolean,
  showBackButton: Boolean = true,
  syncStatusLabel: String? = null,
  onBack: () -> Unit,
) {
  val statusColor =
    if (hasChanges) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
  val statusLabel =
    if (hasChanges) stringResource(R.string.guard_config_status_unsaved)
    else syncStatusLabel ?: stringResource(R.string.guard_config_status_saved)

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (showBackButton) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("guard_config_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.guard_config_back_cd),
          tint = MaterialTheme.colorScheme.onBackground,
        )
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.guard_config_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(R.string.guard_config_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Surface(
      shape = CircleShape,
      color = statusColor.copy(alpha = 0.14f),
      border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
        Text(
          text = statusLabel,
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun ProtectionSummaryAndPresetsCard(
  activePreset: GuardrailPreset?,
  strictness: Float,
  draft: AgentGuardConfig,
  onSelectPreset: (GuardrailPreset) -> Unit,
) {
  val gaugeColor =
    when {
      strictness >= 0.66f -> MaterialTheme.colorScheme.tertiary
      strictness >= 0.36f -> MaterialTheme.colorScheme.primary
      else -> MaterialTheme.colorScheme.secondary
    }
  val profileLabel =
    stringResource(
      when {
        strictness >= 0.66f -> R.string.guard_config_profile_tight
        strictness >= 0.36f -> R.string.guard_config_profile_moderate
        else -> R.string.guard_config_profile_permissive
      }
    )
  val trackColor = MaterialTheme.colorScheme.surfaceVariant

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, gaugeColor.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.guard_config_gauge_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = profileLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = gaugeColor,
          )
        }
        Text(
          text = "${(strictness * 100).roundToInt()}%",
          style = MaterialTheme.typography.headlineSmall,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color = gaugeColor,
        )
      }

      Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = radius)
        val fillWidth = (size.width * strictness.coerceIn(0.03f, 1f))
        drawRoundRect(
          color = gaugeColor,
          size = Size(fillWidth, size.height),
          cornerRadius = radius,
        )
      }

      Text(
        text =
          "${draft.maxConsecutiveIdentical}x repeat • ${draft.maxRetryCount} retries • ${draft.commandTimeoutSeconds}s timeout • ${draft.maxLoopTurns} turns",
        style = MaterialTheme.typography.labelMedium,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.guard_config_presets_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (activePreset == null) {
            Text(
              text = stringResource(R.string.guard_config_preset_custom),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.secondary,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          GuardrailPreset.entries.forEach { preset ->
            val labelRes =
              when (preset) {
                GuardrailPreset.STRICT -> R.string.guard_config_preset_strict
                GuardrailPreset.BALANCED -> R.string.guard_config_preset_balanced
                GuardrailPreset.HIGH_THROUGHPUT -> R.string.guard_config_preset_power
              }
            FilterChip(
              selected = activePreset == preset,
              onClick = { onSelectPreset(preset) },
              label = { Text(stringResource(labelRes), maxLines = 1) },
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("guard_preset_${preset.name.lowercase()}"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LoopProtectionSectionCard(
  draft: AgentGuardConfig,
  onUpdate: (AgentGuardConfig) -> Unit,
) {
  ConfigSectionCard(
    title = stringResource(R.string.guard_config_section_loop),
    description = stringResource(R.string.guard_config_section_loop_desc),
    icon = Icons.Filled.Shield,
    accent = MaterialTheme.colorScheme.primary,
  ) {
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_consecutive_label),
      description = stringResource(R.string.guard_config_consecutive_desc),
      value = draft.maxConsecutiveIdentical,
      valueRange = AgentGuardConfig.MIN_CONSECUTIVE..AgentGuardConfig.MAX_CONSECUTIVE,
      step = 1,
      valueText = "${draft.maxConsecutiveIdentical}x",
      testTagPrefix = "cfg_consecutive",
      onValueChange = { onUpdate(draft.copy(maxConsecutiveIdentical = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_burst_limit_label),
      description = stringResource(R.string.guard_config_burst_limit_desc),
      value = draft.maxBurstCommands,
      valueRange = AgentGuardConfig.MIN_BURST_COMMANDS..AgentGuardConfig.MAX_BURST_COMMANDS,
      step = 1,
      valueText = "${draft.maxBurstCommands} cmds",
      testTagPrefix = "cfg_burst_limit",
      onValueChange = { onUpdate(draft.copy(maxBurstCommands = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_burst_window_label),
      description = stringResource(R.string.guard_config_burst_window_desc),
      value = draft.burstWindowSeconds,
      valueRange = AgentGuardConfig.MIN_BURST_WINDOW_SEC..AgentGuardConfig.MAX_BURST_WINDOW_SEC,
      step = 1,
      valueText = "${draft.burstWindowSeconds}s",
      testTagPrefix = "cfg_burst_window",
      onValueChange = { onUpdate(draft.copy(burstWindowSeconds = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_turns_label),
      description = stringResource(R.string.guard_config_turns_desc),
      value = draft.maxLoopTurns,
      valueRange = AgentGuardConfig.MIN_LOOP_TURNS..AgentGuardConfig.MAX_LOOP_TURNS,
      step = 1,
      valueText = "${draft.maxLoopTurns}",
      testTagPrefix = "cfg_loop_turns",
      onValueChange = { onUpdate(draft.copy(maxLoopTurns = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_session_actions_label),
      description = stringResource(R.string.guard_config_session_actions_desc),
      value = draft.maxActionsPerSession,
      valueRange = AgentGuardConfig.MIN_SESSION_ACTIONS..AgentGuardConfig.MAX_SESSION_ACTIONS,
      step = 5,
      valueText = "${draft.maxActionsPerSession}",
      testTagPrefix = "cfg_session_actions",
      onValueChange = { onUpdate(draft.copy(maxActionsPerSession = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_cooldown_label),
      description = stringResource(R.string.guard_config_cooldown_desc),
      value = draft.actionCooldownMs,
      valueRange = AgentGuardConfig.MIN_ACTION_COOLDOWN_MS..AgentGuardConfig.MAX_ACTION_COOLDOWN_MS,
      step = 100,
      valueText = "${draft.actionCooldownMs}ms",
      testTagPrefix = "cfg_action_cooldown",
      onValueChange = { onUpdate(draft.copy(actionCooldownMs = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_feedback_interval_label),
      description = stringResource(R.string.guard_config_feedback_interval_desc),
      value = draft.minFeedbackIntervalMs,
      valueRange = AgentGuardConfig.MIN_FEEDBACK_INTERVAL_MS..AgentGuardConfig.MAX_FEEDBACK_INTERVAL_MS,
      step = 50,
      valueText = "${draft.minFeedbackIntervalMs}ms",
      testTagPrefix = "cfg_feedback_interval",
      onValueChange = { onUpdate(draft.copy(minFeedbackIntervalMs = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_reentries_label),
      description = stringResource(R.string.guard_config_reentries_desc),
      value = draft.maxQuickReentries,
      valueRange = AgentGuardConfig.MIN_QUICK_REENTRIES..AgentGuardConfig.MAX_QUICK_REENTRIES,
      step = 1,
      valueText = "${draft.maxQuickReentries}",
      testTagPrefix = "cfg_quick_reentries",
      onValueChange = { onUpdate(draft.copy(maxQuickReentries = it)) },
    )
  }
}

@Composable
private fun RetryPolicySectionCard(
  draft: AgentGuardConfig,
  onUpdate: (AgentGuardConfig) -> Unit,
) {
  ConfigSectionCard(
    title = stringResource(R.string.guard_config_section_retry),
    description = stringResource(R.string.guard_config_section_retry_desc),
    icon = Icons.Filled.Replay,
    accent = MaterialTheme.colorScheme.secondary,
  ) {
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_retry_count_label),
      description = stringResource(R.string.guard_config_retry_count_desc),
      value = draft.maxRetryCount,
      valueRange = AgentGuardConfig.MIN_RETRY_COUNT..AgentGuardConfig.MAX_RETRY_COUNT,
      step = 1,
      valueText = "${draft.maxRetryCount}",
      testTagPrefix = "cfg_retry_count",
      accent = MaterialTheme.colorScheme.secondary,
      onValueChange = { onUpdate(draft.copy(maxRetryCount = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_retry_backoff_label),
      description = stringResource(R.string.guard_config_retry_backoff_desc),
      value = draft.retryBackoffMs,
      valueRange = AgentGuardConfig.MIN_RETRY_BACKOFF_MS..AgentGuardConfig.MAX_RETRY_BACKOFF_MS,
      step = 200,
      valueText = "${draft.retryBackoffMs}ms",
      testTagPrefix = "cfg_retry_backoff",
      accent = MaterialTheme.colorScheme.secondary,
      onValueChange = { onUpdate(draft.copy(retryBackoffMs = it)) },
    )
  }
}

@Composable
private fun ExecutionTimeoutsSectionCard(
  draft: AgentGuardConfig,
  onUpdate: (AgentGuardConfig) -> Unit,
) {
  ConfigSectionCard(
    title = stringResource(R.string.guard_config_section_timeout),
    description = stringResource(R.string.guard_config_section_timeout_desc),
    icon = Icons.Filled.Timer,
    accent = MaterialTheme.colorScheme.tertiary,
  ) {
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_command_timeout_label),
      description = stringResource(R.string.guard_config_command_timeout_desc),
      value = draft.commandTimeoutSeconds,
      valueRange = AgentGuardConfig.MIN_COMMAND_TIMEOUT_SEC..AgentGuardConfig.MAX_COMMAND_TIMEOUT_SEC,
      step = 1,
      valueText = "${draft.commandTimeoutSeconds}s",
      testTagPrefix = "cfg_cmd_timeout",
      accent = MaterialTheme.colorScheme.tertiary,
      onValueChange = { onUpdate(draft.copy(commandTimeoutSeconds = it)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ThresholdSliderControl(
      label = stringResource(R.string.guard_config_vision_timeout_label),
      description = stringResource(R.string.guard_config_vision_timeout_desc),
      value = draft.visionTimeoutSeconds,
      valueRange = AgentGuardConfig.MIN_VISION_TIMEOUT_SEC..AgentGuardConfig.MAX_VISION_TIMEOUT_SEC,
      step = 5,
      valueText = "${draft.visionTimeoutSeconds}s",
      testTagPrefix = "cfg_vision_timeout",
      accent = MaterialTheme.colorScheme.tertiary,
      onValueChange = { onUpdate(draft.copy(visionTimeoutSeconds = it)) },
    )
  }
}

@Composable
private fun ConfigSectionCard(
  title: String,
  description: String,
  icon: ImageVector,
  accent: Color,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      content()
    }
  }
}

@Composable
private fun ThresholdSliderControl(
  label: String,
  description: String,
  value: Int,
  valueRange: IntRange,
  step: Int,
  valueText: String,
  testTagPrefix: String,
  accent: Color = MaterialTheme.colorScheme.primary,
  onValueChange: (Int) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Surface(
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
      ) {
        Text(
          text = valueText,
          style = MaterialTheme.typography.labelLarge,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color = accent,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      IconButton(
        onClick = { onValueChange((value - step).coerceIn(valueRange)) },
        enabled = value > valueRange.first,
        modifier = Modifier.testTag("${testTagPrefix}_dec"),
      ) {
        Icon(
          imageVector = Icons.Filled.Remove,
          contentDescription = stringResource(R.string.guard_config_decrease_cd),
          modifier = Modifier.size(18.dp),
        )
      }
      Slider(
        value = value.toFloat(),
        onValueChange = { raw ->
          val snapped = (((raw - valueRange.first) / step).roundToInt() * step) + valueRange.first
          onValueChange(snapped.coerceIn(valueRange))
        },
        valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
        colors =
          SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
          ),
        modifier = Modifier.weight(1f).testTag("${testTagPrefix}_slider"),
      )
      IconButton(
        onClick = { onValueChange((value + step).coerceIn(valueRange)) },
        enabled = value < valueRange.last,
        modifier = Modifier.testTag("${testTagPrefix}_inc"),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = stringResource(R.string.guard_config_increase_cd),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun GuardConfigBottomBar(
  hasChanges: Boolean,
  onResetDefaults: () -> Unit,
  onApplyAndSave: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = onResetDefaults,
        modifier = Modifier.heightIn(min = 48.dp).testTag("guard_config_reset_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.RestartAlt,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.guard_config_reset_defaults), maxLines = 1)
      }
      Button(
        onClick = onApplyAndSave,
        enabled = hasChanges,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guard_config_save_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.guard_config_apply_save), maxLines = 1)
      }
    }
  }
}
