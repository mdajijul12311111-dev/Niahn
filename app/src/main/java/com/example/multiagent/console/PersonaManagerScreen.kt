package com.example.multiagent.console

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AgentPersona
import com.example.multiagent.persona.PersonaOverride
import com.example.multiagent.persona.TonePreset
import com.example.multiagent.persona.resolve
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PersonaManagerScreen(
  activePersona: AgentPersona,
  personaOverrides: Map<AgentPersona, PersonaOverride>,
  ttsState: ConsoleTtsState,
  onTestVoice: (persona: AgentPersona, text: String, pitch: Float, speechRate: Float) -> Unit,
  onStopVoice: () -> Unit,
  onSaveOverride: (AgentPersona, PersonaOverride) -> Unit,
  onResetOverride: (AgentPersona) -> Unit,
  onSetActivePersona: (AgentPersona) -> Unit,
  onBack: () -> Unit,
  embeddedInNav: Boolean = false,
  syncStatusLabel: String? = null,
) {
  BackHandler(enabled = !embeddedInNav, onBack = onBack)

  var selectedPersonaName by rememberSaveable { mutableStateOf(activePersona.name) }
  val selectedPersona =
    AgentPersona.entries.firstOrNull { it.name == selectedPersonaName } ?: activePersona
  val appliedResolved =
    remember(selectedPersona, personaOverrides) {
      selectedPersona.resolve(personaOverrides[selectedPersona])
    }
  val appliedOverride = remember(appliedResolved) { appliedResolved.toOverride() }

  var draft by remember(selectedPersona, appliedOverride) { mutableStateOf(appliedOverride) }
  var bannerMessageRes by remember(selectedPersona) { mutableStateOf<Int?>(null) }

  val hasChanges = draft.normalized() != appliedOverride.normalized()
  val isSelectedActive = selectedPersona == activePersona
  val defaults = remember(selectedPersona) { PersonaOverride.fromDefaults(selectedPersona) }
  val canReset = appliedResolved.isCustomized || draft.normalized() != defaults.normalized()

  val updateDraft: (PersonaOverride) -> Unit = { next ->
    draft = next
    bannerMessageRes = null
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
      PersonaManagerBottomBar(
        bannerMessageRes = bannerMessageRes,
        hasChanges = hasChanges,
        canReset = canReset,
        showSetActive = !isSelectedActive,
        onReset = {
          onStopVoice()
          onResetOverride(selectedPersona)
          draft = PersonaOverride.fromDefaults(selectedPersona)
          bannerMessageRes = R.string.persona_mgr_reset_banner
        },
        onSetActive = {
          onSetActivePersona(selectedPersona)
        },
        onSave = {
          onSaveOverride(selectedPersona, draft.normalized())
          bannerMessageRes = R.string.persona_mgr_saved_banner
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
      BoxWithConstraints(modifier = Modifier.fillMaxSize().widthIn(max = 980.dp)) {
        val isWide = maxWidth >= 700.dp

        Column(modifier = Modifier.fillMaxSize()) {
          PersonaManagerTopBar(
            hasChanges = hasChanges,
            showBackButton = !embeddedInNav,
            syncStatusLabel = syncStatusLabel,
            onBack = {
              onStopVoice()
              onBack()
            },
          )
          PersonaSelectorStrip(
            selectedPersona = selectedPersona,
            activePersona = activePersona,
            personaOverrides = personaOverrides,
            onSelect = { next ->
              onStopVoice()
              selectedPersonaName = next.name
              bannerMessageRes = null
            },
          )

          if (isWide) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
              ) {
                item {
                  VoiceSynthesisCard(
                    persona = selectedPersona,
                    draft = draft,
                    ttsState = ttsState,
                    onDraftChange = updateDraft,
                    onTestVoice = {
                      val previewText =
                        buildString {
                          append(draft.prefix)
                          if (draft.sampleLine.isNotBlank()) append(draft.sampleLine)
                          else append(defaults.sampleLine)
                        }
                      onTestVoice(selectedPersona, previewText, draft.pitch, draft.speechRate)
                    },
                    onStopVoice = onStopVoice,
                  )
                }
                item {
                  PromptPrefixIdentityCard(
                    draft = draft,
                    onDraftChange = updateDraft,
                  )
                }
              }
              LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
              ) {
                item {
                  ResponseToneCard(
                    persona = selectedPersona,
                    draft = draft,
                    onDraftChange = updateDraft,
                  )
                }
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            ) {
              item {
                VoiceSynthesisCard(
                  persona = selectedPersona,
                  draft = draft,
                  ttsState = ttsState,
                  onDraftChange = updateDraft,
                  onTestVoice = {
                    val previewText =
                      buildString {
                        append(draft.prefix)
                        if (draft.sampleLine.isNotBlank()) append(draft.sampleLine)
                        else append(defaults.sampleLine)
                      }
                    onTestVoice(selectedPersona, previewText, draft.pitch, draft.speechRate)
                  },
                  onStopVoice = onStopVoice,
                )
              }
              item {
                PromptPrefixIdentityCard(
                  draft = draft,
                  onDraftChange = updateDraft,
                )
              }
              item {
                ResponseToneCard(
                  persona = selectedPersona,
                  draft = draft,
                  onDraftChange = updateDraft,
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
private fun PersonaManagerTopBar(
  hasChanges: Boolean,
  showBackButton: Boolean = true,
  syncStatusLabel: String? = null,
  onBack: () -> Unit,
) {
  val statusColor =
    if (hasChanges) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
  val statusText =
    if (hasChanges) stringResource(R.string.persona_mgr_status_unsaved)
    else syncStatusLabel ?: stringResource(R.string.persona_mgr_status_synced)

  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = if (showBackButton) 8.dp else 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (showBackButton) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("persona_mgr_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.persona_mgr_back_cd),
          tint = MaterialTheme.colorScheme.onBackground,
        )
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.persona_mgr_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(R.string.persona_mgr_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Surface(
      shape = CircleShape,
      color = statusColor.copy(alpha = 0.14f),
      border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
      modifier = Modifier.padding(end = 8.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun PersonaSelectorStrip(
  selectedPersona: AgentPersona,
  activePersona: AgentPersona,
  personaOverrides: Map<AgentPersona, PersonaOverride>,
  onSelect: (AgentPersona) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AgentPersona.entries.forEach { persona ->
      val isSelected = persona == selectedPersona
      val isActive = persona == activePersona
      val isCustom = persona.resolve(personaOverrides[persona]).isCustomized
      val borderColor =
        when {
          isSelected -> MaterialTheme.colorScheme.primary
          isActive -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
          else -> MaterialTheme.colorScheme.outlineVariant
        }
      Surface(
        onClick = { onSelect(persona) },
        shape = MaterialTheme.shapes.medium,
        color =
          if (isSelected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier =
          Modifier.heightIn(min = 48.dp)
            .testTag("persona_mgr_chip_${persona.name.lowercase(Locale.US)}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = persona.displayName,
            style = MaterialTheme.typography.labelLarge,
            color =
              if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
          if (isActive) {
            Box(
              modifier =
                Modifier.size(7.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.tertiary)
            )
          }
          if (isCustom) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
            ) {
              Text(
                text = stringResource(R.string.persona_mgr_badge_custom),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VoiceSynthesisCard(
  persona: AgentPersona,
  draft: PersonaOverride,
  ttsState: ConsoleTtsState,
  onDraftChange: (PersonaOverride) -> Unit,
  onTestVoice: () -> Unit,
  onStopVoice: () -> Unit,
) {
  PersonaSectionCard(
    title = stringResource(R.string.persona_mgr_section_voice),
    subtitle = stringResource(R.string.persona_mgr_section_voice_desc),
    icon = Icons.Filled.GraphicEq,
    accentColor = MaterialTheme.colorScheme.primary,
  ) {
    AcousticWaveformBanner(
      pitch = draft.pitch,
      speechRate = draft.speechRate,
      isSpeaking = ttsState.isSpeaking,
      personaName = persona.name,
    )

    VoiceParameterSlider(
      label = stringResource(R.string.persona_mgr_pitch_label),
      description = stringResource(R.string.persona_mgr_pitch_desc),
      value = draft.pitch,
      range = PersonaOverride.MIN_PITCH..PersonaOverride.MAX_PITCH,
      step = 0.05f,
      valueFormatted = String.format(Locale.US, "%.2fx", draft.pitch),
      testTagPrefix = "persona_mgr_pitch",
      onValueChange = { onDraftChange(draft.copy(pitch = roundToTwoDecimals(it))) },
    )

    VoiceParameterSlider(
      label = stringResource(R.string.persona_mgr_rate_label),
      description = stringResource(R.string.persona_mgr_rate_desc),
      value = draft.speechRate,
      range = PersonaOverride.MIN_SPEECH_RATE..PersonaOverride.MAX_SPEECH_RATE,
      step = 0.05f,
      valueFormatted = String.format(Locale.US, "%.2fx", draft.speechRate),
      testTagPrefix = "persona_mgr_rate",
      onValueChange = { onDraftChange(draft.copy(speechRate = roundToTwoDecimals(it))) },
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onTestVoice,
        modifier =
          Modifier.weight(1f)
            .heightIn(min = 48.dp)
            .testTag("persona_mgr_test_voice_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.persona_mgr_test_voice), maxLines = 1)
      }
      OutlinedButton(
        onClick = onStopVoice,
        enabled = ttsState.isSpeaking,
        modifier =
          Modifier.heightIn(min = 48.dp)
            .testTag("persona_mgr_stop_voice_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Stop,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = stringResource(R.string.persona_mgr_stop_voice), maxLines = 1)
      }
    }
  }
}

@Composable
private fun AcousticWaveformBanner(
  pitch: Float,
  speechRate: Float,
  isSpeaking: Boolean,
  personaName: String,
) {
  val transition = rememberInfiniteTransition(label = "personaWave")
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = if (isSpeaking) 900 else 2800, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "wavePhase",
    )

  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.tertiary
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (isSpeaking) stringResource(R.string.persona_mgr_waveform_speaking)
            else stringResource(R.string.persona_mgr_waveform_label),
          style = MaterialTheme.typography.labelMedium,
          color =
            if (isSpeaking) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            String.format(Locale.US, "%s • P %.2f • R %.2f", personaName, pitch, speechRate),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
        val midY = size.height / 2f
        drawLine(
          color = gridColor,
          start = Offset(0f, midY),
          end = Offset(size.width, midY),
          strokeWidth = 1.dp.toPx(),
        )
        val freq = 2.2f + (pitch - PersonaOverride.MIN_PITCH) * 3.1f
        val speedFactor = 0.7f + (speechRate - PersonaOverride.MIN_SPEECH_RATE) * 1.4f
        val amp = size.height * (if (isSpeaking) 0.42f else 0.27f)

        val primaryPath = Path()
        val harmonicPath = Path()
        val steps = 64
        for (i in 0..steps) {
          val t = i.toFloat() / steps
          val x = size.width * t
          val env = sin(t * PI).toFloat()
          val y1 = midY + sin(t * freq * 2f * PI + phase * speedFactor).toFloat() * amp * env
          val y2 =
            midY +
              sin(t * (freq * 1.6f) * 2f * PI - phase * speedFactor * 0.8f).toFloat() *
                (amp * 0.55f) *
                env
          if (i == 0) {
            primaryPath.moveTo(x, y1)
            harmonicPath.moveTo(x, y2)
          } else {
            primaryPath.lineTo(x, y1)
            harmonicPath.lineTo(x, y2)
          }
        }
        drawPath(
          path = harmonicPath,
          color = secondaryColor.copy(alpha = if (isSpeaking) 0.75f else 0.45f),
          style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
          path = primaryPath,
          color = primaryColor,
          style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
      }
    }
  }
}

@Composable
private fun VoiceParameterSlider(
  label: String,
  description: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  step: Float,
  valueFormatted: String,
  testTagPrefix: String,
  onValueChange: (Float) -> Unit,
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
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      ) {
        Text(
          text = valueFormatted,
          style = MaterialTheme.typography.labelLarge,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onValueChange((value - step).coerceIn(range.start, range.endInclusive)) },
        enabled = value > range.start + 0.001f,
        modifier = Modifier.testTag("${testTagPrefix}_dec_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Remove,
          contentDescription = stringResource(R.string.persona_mgr_decrease_cd),
          modifier = Modifier.size(18.dp),
        )
      }
      Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = { onValueChange(it.coerceIn(range.start, range.endInclusive)) },
        valueRange = range,
        colors =
          SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
          ),
        modifier = Modifier.weight(1f).testTag("${testTagPrefix}_slider"),
      )
      IconButton(
        onClick = { onValueChange((value + step).coerceIn(range.start, range.endInclusive)) },
        enabled = value < range.endInclusive - 0.001f,
        modifier = Modifier.testTag("${testTagPrefix}_inc_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = stringResource(R.string.persona_mgr_increase_cd),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun PromptPrefixIdentityCard(
  draft: PersonaOverride,
  onDraftChange: (PersonaOverride) -> Unit,
) {
  PersonaSectionCard(
    title = stringResource(R.string.persona_mgr_section_prefix),
    subtitle = stringResource(R.string.persona_mgr_section_prefix_desc),
    icon = Icons.Filled.Subtitles,
    accentColor = MaterialTheme.colorScheme.secondary,
  ) {
    OutlinedTextField(
      value = draft.prefix,
      onValueChange = {
        onDraftChange(draft.copy(prefix = it.take(PersonaOverride.MAX_PREFIX_LENGTH)))
      },
      label = { Text(stringResource(R.string.persona_mgr_prefix_label)) },
      placeholder = { Text(stringResource(R.string.persona_mgr_prefix_hint)) },
      supportingText = {
        Text(
          stringResource(
            R.string.persona_mgr_chars_count,
            draft.prefix.length,
            PersonaOverride.MAX_PREFIX_LENGTH,
          )
        )
      },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("persona_mgr_prefix_input"),
    )

    OutlinedTextField(
      value = draft.sampleLine,
      onValueChange = {
        onDraftChange(draft.copy(sampleLine = it.take(PersonaOverride.MAX_SAMPLE_LENGTH)))
      },
      label = { Text(stringResource(R.string.persona_mgr_sample_label)) },
      placeholder = { Text(stringResource(R.string.persona_mgr_sample_hint)) },
      supportingText = {
        Text(
          stringResource(
            R.string.persona_mgr_chars_count,
            draft.sampleLine.length,
            PersonaOverride.MAX_SAMPLE_LENGTH,
          )
        )
      },
      minLines = 2,
      maxLines = 3,
      modifier = Modifier.fillMaxWidth().testTag("persona_mgr_sample_input"),
    )

    OutlinedTextField(
      value = draft.tagline,
      onValueChange = {
        onDraftChange(draft.copy(tagline = it.take(PersonaOverride.MAX_TAGLINE_LENGTH)))
      },
      label = { Text(stringResource(R.string.persona_mgr_tagline_label)) },
      placeholder = { Text(stringResource(R.string.persona_mgr_tagline_hint)) },
      supportingText = {
        Text(
          stringResource(
            R.string.persona_mgr_chars_count,
            draft.tagline.length,
            PersonaOverride.MAX_TAGLINE_LENGTH,
          )
        )
      },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("persona_mgr_tagline_input"),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResponseToneCard(
  persona: AgentPersona,
  draft: PersonaOverride,
  onDraftChange: (PersonaOverride) -> Unit,
) {
  val contextPreview =
    remember(persona, draft.prefix, draft.toneDirective) {
      buildString {
        appendLine("[Context]")
        appendLine("Persona: ${persona.displayName} (${persona.name})")
        if (draft.prefix.isNotBlank()) {
          appendLine("Vocal Prefix: ${draft.prefix.trim()}")
        }
        append("Tone Directive: ${draft.toneDirective.trim().ifBlank { "Default persona tone" }}")
      }
    }

  PersonaSectionCard(
    title = stringResource(R.string.persona_mgr_section_tone),
    subtitle = stringResource(R.string.persona_mgr_section_tone_desc),
    icon = Icons.Filled.Psychology,
    accentColor = MaterialTheme.colorScheme.tertiary,
  ) {
    Text(
      text = stringResource(R.string.persona_mgr_tone_presets_label),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      TonePreset.entries.forEach { preset ->
        val isSelected = draft.toneDirective.trim() == preset.directive.trim()
        FilterChip(
          selected = isSelected,
          onClick = { onDraftChange(draft.copy(toneDirective = preset.directive)) },
          label = { Text(preset.label, maxLines = 1) },
          modifier =
            Modifier.heightIn(min = 48.dp)
              .testTag("persona_mgr_tone_preset_${preset.name.lowercase(Locale.US)}"),
        )
      }
    }

    OutlinedTextField(
      value = draft.toneDirective,
      onValueChange = {
        onDraftChange(draft.copy(toneDirective = it.take(PersonaOverride.MAX_TONE_LENGTH)))
      },
      label = { Text(stringResource(R.string.persona_mgr_tone_label)) },
      placeholder = { Text(stringResource(R.string.persona_mgr_tone_hint)) },
      supportingText = {
        Text(
          stringResource(
            R.string.persona_mgr_chars_count,
            draft.toneDirective.length,
            PersonaOverride.MAX_TONE_LENGTH,
          )
        )
      },
      minLines = 3,
      maxLines = 5,
      modifier = Modifier.fillMaxWidth().testTag("persona_mgr_tone_input"),
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = stringResource(R.string.persona_mgr_preview_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = contextPreview,
          style = MaterialTheme.typography.bodySmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(12.dp),
        )
      }
    }
  }
}

@Composable
private fun PersonaSectionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = accentColor.copy(alpha = 0.14f),
          modifier = Modifier.size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = subtitle,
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
private fun PersonaManagerBottomBar(
  bannerMessageRes: Int?,
  hasChanges: Boolean,
  canReset: Boolean,
  showSetActive: Boolean,
  onReset: () -> Unit,
  onSetActive: () -> Unit,
  onSave: () -> Unit,
) {
  Surface(
    tonalElevation = 4.dp,
    shadowElevation = 6.dp,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AnimatedVisibility(visible = bannerMessageRes != null) {
        bannerMessageRes?.let { resId ->
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                text = stringResource(resId),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onReset,
          enabled = canReset,
          modifier =
            Modifier.heightIn(min = 48.dp)
              .testTag("persona_mgr_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.RestartAlt,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.persona_mgr_reset_agent),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (showSetActive) {
          OutlinedButton(
            onClick = onSetActive,
            modifier =
              Modifier.heightIn(min = 48.dp)
                .testTag("persona_mgr_set_active_button"),
          ) {
            Text(
              text = stringResource(R.string.persona_mgr_set_active),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Button(
          onClick = onSave,
          enabled = hasChanges,
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 48.dp)
              .testTag("persona_mgr_save_button"),
        ) {
          Text(
            text = stringResource(R.string.persona_mgr_save),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private fun roundToTwoDecimals(value: Float): Float = (value * 100f).roundToInt() / 100f
