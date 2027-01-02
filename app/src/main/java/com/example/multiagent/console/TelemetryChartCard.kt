package com.example.multiagent.console

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AuditLogEntry
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun TelemetryChartCard(
  samples: List<ExecutionTelemetrySample>,
  auditEntries: List<AuditLogEntry>,
  modifier: Modifier = Modifier,
  onClearTelemetry: (() -> Unit)? = null,
) {
  var expanded by rememberSaveable { mutableStateOf(true) }
  var selectedMetric by rememberSaveable { mutableStateOf(TelemetryMetric.SUCCESS_RATE) }
  var selectedWindow by rememberSaveable { mutableStateOf(TelemetryBucketWindow.MIN_5) }
  var selectedBucketIndex by remember(selectedWindow, selectedMetric) { mutableStateOf<Int?>(null) }

  val chartData =
    remember(samples, auditEntries, selectedWindow) {
      aggregateTelemetryBuckets(
        samples = samples,
        auditEntries = auditEntries,
        window = selectedWindow,
      )
    }

  val metricColor =
    when (selectedMetric) {
      TelemetryMetric.SUCCESS_RATE -> MaterialTheme.colorScheme.tertiary
      TelemetryMetric.LATENCY -> MaterialTheme.colorScheme.primary
      TelemetryMetric.LOOP_TRIGGERS -> MaterialTheme.colorScheme.error
    }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
    modifier = modifier.fillMaxWidth().testTag("telemetry_chart_card"),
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(34.dp)
                .clip(CircleShape)
                .background(metricColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.ShowChart,
              contentDescription = stringResource(R.string.telemetry_card_title),
              tint = metricColor,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.telemetry_card_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.telemetry_card_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (onClearTelemetry != null && samples.isNotEmpty()) {
          IconButton(
            onClick = onClearTelemetry,
            modifier = Modifier.testTag("telemetry_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = stringResource(R.string.telemetry_clear_cd),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = { expanded = !expanded },
          modifier = Modifier.testTag("telemetry_toggle_button"),
        ) {
          Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = stringResource(R.string.console_toggle_section_cd),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TelemetryMetricTile(
              label = stringResource(R.string.telemetry_metric_success),
              value = formatPercentLabel(chartData.summary.overallSuccessRatePct),
              selected = selectedMetric == TelemetryMetric.SUCCESS_RATE,
              accent = MaterialTheme.colorScheme.tertiary,
              testTag = "telemetry_metric_success_tile",
              onClick = { selectedMetric = TelemetryMetric.SUCCESS_RATE },
              modifier = Modifier.weight(1f),
            )
            TelemetryMetricTile(
              label = stringResource(R.string.telemetry_metric_latency),
              value = formatLatencyLabel(chartData.summary.avgLatencyMs),
              selected = selectedMetric == TelemetryMetric.LATENCY,
              accent = MaterialTheme.colorScheme.primary,
              testTag = "telemetry_metric_latency_tile",
              onClick = { selectedMetric = TelemetryMetric.LATENCY },
              modifier = Modifier.weight(1f),
            )
            TelemetryMetricTile(
              label = stringResource(R.string.telemetry_metric_loops),
              value = chartData.summary.totalLoopTriggers.toString(),
              selected = selectedMetric == TelemetryMetric.LOOP_TRIGGERS,
              accent = MaterialTheme.colorScheme.error,
              testTag = "telemetry_metric_loops_tile",
              onClick = { selectedMetric = TelemetryMetric.LOOP_TRIGGERS },
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TelemetryBucketWindow.entries.forEach { window ->
              FilterChip(
                selected = selectedWindow == window,
                onClick = { selectedWindow = window },
                label = { Text(stringResource(window.labelRes)) },
                modifier =
                  Modifier.heightIn(min = 48.dp)
                    .testTag("telemetry_window_${window.name.lowercase(Locale.ROOT)}"),
              )
            }
          }

          if (!chartData.summary.hasAnyData) {
            TelemetryEmptyChartState()
          } else {
            val activeBucket =
              selectedBucketIndex?.let { idx -> chartData.buckets.getOrNull(idx) }
            TelemetryTooltipBanner(
              bucket = activeBucket,
              metric = selectedMetric,
              accent = metricColor,
            )
            InteractiveTelemetryCanvas(
              buckets = chartData.buckets,
              metric = selectedMetric,
              accent = metricColor,
              selectedIndex = selectedBucketIndex,
              onSelectIndex = { selectedBucketIndex = it },
            )
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 38.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              val first = chartData.buckets.firstOrNull()?.label.orEmpty()
              val mid = chartData.buckets.getOrNull(chartData.buckets.size / 2)?.label.orEmpty()
              val last = chartData.buckets.lastOrNull()?.label.orEmpty()
              Text(
                text = first,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = mid,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = last,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryMetricTile(
  label: String,
  value: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.small,
    color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
      ),
    modifier = modifier.heightIn(min = 56.dp).testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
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
private fun TelemetryTooltipBanner(
  bucket: TelemetryBucket?,
  metric: TelemetryMetric,
  accent: Color,
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    border = BorderStroke(1.dp, accent.copy(alpha = if (bucket != null) 0.45f else 0.2f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    if (bucket == null) {
      Text(
        text = stringResource(R.string.telemetry_tooltip_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      )
    } else {
      val metricValue =
        when (metric) {
          TelemetryMetric.SUCCESS_RATE -> formatPercentLabel(bucket.successRatePct)
          TelemetryMetric.LATENCY -> formatLatencyLabel(bucket.avgLatencyMs)
          TelemetryMetric.LOOP_TRIGGERS -> "${bucket.loopTriggerCount} triggers"
        }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = bucket.label,
          style = MaterialTheme.typography.labelMedium,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurface,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "$metricValue • ${bucket.totalExecutions} exec • ${bucket.loopTriggerCount} loops",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = accent,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun InteractiveTelemetryCanvas(
  buckets: List<TelemetryBucket>,
  metric: TelemetryMetric,
  accent: Color,
  selectedIndex: Int?,
  onSelectIndex: (Int?) -> Unit,
) {
  val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
  val surfaceColor = MaterialTheme.colorScheme.surface
  val axisTextColor = MaterialTheme.colorScheme.onSurfaceVariant

  val rawValues: List<Float?> =
    remember(buckets, metric) {
      buckets.map { b ->
        when (metric) {
          TelemetryMetric.SUCCESS_RATE -> b.successRatePct
          TelemetryMetric.LATENCY -> b.avgLatencyMs?.toFloat()
          TelemetryMetric.LOOP_TRIGGERS -> b.loopTriggerCount.toFloat()
        }
      }
    }

  val yMax =
    remember(rawValues, metric) {
      when (metric) {
        TelemetryMetric.SUCCESS_RATE -> 100f
        TelemetryMetric.LATENCY -> max(100f, (rawValues.filterNotNull().maxOrNull() ?: 100f) * 1.2f)
        TelemetryMetric.LOOP_TRIGGERS -> max(3f, (rawValues.filterNotNull().maxOrNull() ?: 1f) + 1f)
      }
    }

  val topLabel =
    when (metric) {
      TelemetryMetric.SUCCESS_RATE -> "100%"
      TelemetryMetric.LATENCY -> formatLatencyLabel(yMax.roundToInt().toLong())
      TelemetryMetric.LOOP_TRIGGERS -> yMax.roundToInt().toString()
    }
  val midLabel =
    when (metric) {
      TelemetryMetric.SUCCESS_RATE -> "50%"
      TelemetryMetric.LATENCY -> formatLatencyLabel((yMax / 2f).roundToInt().toLong())
      TelemetryMetric.LOOP_TRIGGERS -> (yMax / 2f).roundToInt().toString()
    }

  Row(
    modifier = Modifier.fillMaxWidth().height(150.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.width(38.dp).height(140.dp),
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.End,
    ) {
      Text(
        text = topLabel,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = axisTextColor,
        maxLines = 1,
      )
      Text(
        text = midLabel,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = axisTextColor,
        maxLines = 1,
      )
      Text(
        text = "0",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = axisTextColor,
        maxLines = 1,
      )
    }
    Spacer(modifier = Modifier.width(6.dp))
    Canvas(
      modifier =
        Modifier.weight(1f)
          .height(140.dp)
          .pointerInput(buckets.size) {
            detectTapGestures { offset ->
              if (buckets.isNotEmpty()) {
                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                onSelectIndex((frac * (buckets.size - 1)).roundToInt())
              }
            }
          }
          .pointerInput(buckets.size) {
            detectHorizontalDragGestures { change, _ ->
              if (buckets.isNotEmpty()) {
                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                onSelectIndex((frac * (buckets.size - 1)).roundToInt())
              }
            }
          }
          .testTag("telemetry_canvas"),
    ) {
      val w = size.width
      val h = size.height
      val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

      // Horizontal dashed gridlines
      for (step in 0..2) {
        val y = h * (step / 2f)
        drawLine(
          color = gridColor,
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = if (step < 2) dashEffect else null,
        )
      }

      val count = buckets.size
      if (count == 0) return@Canvas
      val stepX = if (count == 1) 0f else w / (count - 1)

      if (metric == TelemetryMetric.LOOP_TRIGGERS) {
        val slotWidth = w / count
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(6.dp.toPx())
        buckets.forEachIndexed { idx, bucket ->
          val value = bucket.loopTriggerCount.toFloat()
          if (value > 0f) {
            val barHeight = ((value / yMax) * h).coerceAtLeast(4.dp.toPx())
            val centerX = slotWidth * idx + slotWidth / 2f
            val isSelected = selectedIndex == idx
            drawRoundRect(
              color = if (isSelected) accent else accent.copy(alpha = 0.78f),
              topLeft = Offset(centerX - barWidth / 2f, h - barHeight),
              size = Size(barWidth, barHeight),
              cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
          }
        }
        selectedIndex?.let { idx ->
          val centerX = slotWidth * idx + slotWidth / 2f
          drawLine(
            color = accent.copy(alpha = 0.65f),
            start = Offset(centerX, 0f),
            end = Offset(centerX, h),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashEffect,
          )
        }
      } else {
        // Area + smooth cubic line over non-null data points
        val points =
          rawValues.mapIndexedNotNull { idx, value ->
            if (value == null) null
            else {
              val x = idx * stepX
              val norm = (value / yMax).coerceIn(0f, 1f)
              val y = h - (norm * (h - 8.dp.toPx())) - 4.dp.toPx()
              Triple(idx, x, y)
            }
          }

        if (points.size >= 2) {
          val linePath = Path().apply {
            moveTo(points[0].second, points[0].third)
            for (i in 1 until points.size) {
              val prev = points[i - 1]
              val curr = points[i]
              val midX = (prev.second + curr.second) / 2f
              cubicTo(midX, prev.third, midX, curr.third, curr.second, curr.third)
            }
          }
          val areaPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().second, h)
            lineTo(points.first().second, h)
            close()
          }
          drawPath(
            path = areaPath,
            brush =
              Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.02f)),
                startY = 0f,
                endY = h,
              ),
          )
          drawPath(
            path = linePath,
            color = accent,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
          )
        }

        selectedIndex?.let { idx ->
          val crossX = idx * stepX
          drawLine(
            color = accent.copy(alpha = 0.65f),
            start = Offset(crossX, 0f),
            end = Offset(crossX, h),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashEffect,
          )
        }

        points.forEach { (idx, x, y) ->
          val isSelected = selectedIndex == idx
          drawCircle(
            color = surfaceColor,
            radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
            center = Offset(x, y),
          )
          drawCircle(
            color = accent,
            radius = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx(),
            center = Offset(x, y),
          )
        }
      }
    }
  }
}

@Composable
private fun TelemetryEmptyChartState() {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    modifier = Modifier.fillMaxWidth().testTag("telemetry_empty_state"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.BarChart,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(28.dp),
      )
      Text(
        text = stringResource(R.string.telemetry_empty_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.telemetry_empty_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
