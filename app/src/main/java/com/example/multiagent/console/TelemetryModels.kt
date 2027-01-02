package com.example.multiagent.console

import com.example.R
import com.example.multiagent.AuditLogEntry
import com.example.multiagent.AuditSeverity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class TelemetryMetric(val labelRes: Int) {
  SUCCESS_RATE(R.string.telemetry_metric_success),
  LATENCY(R.string.telemetry_metric_latency),
  LOOP_TRIGGERS(R.string.telemetry_metric_loops),
}

enum class TelemetryBucketWindow(
  val labelRes: Int,
  val bucketCount: Int,
  val spanMs: Long,
  val axisTimePattern: String,
) {
  MIN_5(R.string.telemetry_window_5m, bucketCount = 10, spanMs = 5L * 60_000L, axisTimePattern = "HH:mm:ss"),
  HOUR_1(R.string.telemetry_window_1h, bucketCount = 12, spanMs = 60L * 60_000L, axisTimePattern = "HH:mm"),
  DAY_1(R.string.telemetry_window_24h, bucketCount = 12, spanMs = 24L * 60L * 60_000L, axisTimePattern = "HH:mm"),
}

data class ExecutionTelemetrySample(
  val id: Long,
  val timestampMs: Long,
  val latencyMs: Long,
  val succeeded: Boolean,
  val source: String,
  val isLoopTrigger: Boolean = false,
)

data class TelemetryBucket(
  val startMs: Long,
  val endMs: Long,
  val label: String,
  val totalExecutions: Int,
  val successCount: Int,
  val timedCount: Int,
  val totalLatencyMs: Long,
  val loopTriggerCount: Int,
) {
  val successRatePct: Float?
    get() = if (totalExecutions == 0) null else (successCount * 100f) / totalExecutions

  val avgLatencyMs: Long?
    get() = if (timedCount == 0) null else totalLatencyMs / timedCount
}

data class TelemetrySummary(
  val overallSuccessRatePct: Float?,
  val avgLatencyMs: Long?,
  val totalExecutions: Int,
  val totalLoopTriggers: Int,
  val hasAnyData: Boolean,
)

data class TelemetryChartData(
  val buckets: List<TelemetryBucket>,
  val summary: TelemetrySummary,
)

private val LOOP_TRIGGER_KEYWORDS =
  listOf("loop_guard", "loop_lock", "loop_budget", "লুপ গার্ড", "runaway", "cycle", "repeat_loop")

fun isLoopProtectionAuditEntry(entry: AuditLogEntry): Boolean {
  if (entry.source.equals("LoopGuardrail", ignoreCase = true) &&
    (entry.severity == AuditSeverity.CRITICAL || entry.severity == AuditSeverity.BLOCKED)
  ) {
    return true
  }
  val lower = entry.message.lowercase(Locale.ROOT)
  return (entry.severity == AuditSeverity.BLOCKED || entry.severity == AuditSeverity.CRITICAL) &&
    LOOP_TRIGGER_KEYWORDS.any { lower.contains(it) }
}

/**
 * Aggregates real execution telemetry samples plus persisted/cloud audit log entries
 * into evenly spaced time buckets for charting without fabricating placeholder data.
 */
fun aggregateTelemetryBuckets(
  samples: List<ExecutionTelemetrySample>,
  auditEntries: List<AuditLogEntry>,
  window: TelemetryBucketWindow,
  nowMs: Long = System.currentTimeMillis(),
): TelemetryChartData {
  val bucketDurationMs = window.spanMs / window.bucketCount
  val windowStartMs = nowMs - window.spanMs
  val labelFmt = SimpleDateFormat(window.axisTimePattern, Locale.getDefault())

  val totals = IntArray(window.bucketCount)
  val successes = IntArray(window.bucketCount)
  val timedCounts = IntArray(window.bucketCount)
  val latencySums = LongArray(window.bucketCount)
  val loopCounts = IntArray(window.bucketCount)
  val sampleCoveredBuckets = HashSet<Int>()
  val sampleLoopBuckets = HashSet<Int>()

  fun indexFor(timestampMs: Long): Int? {
    if (timestampMs < windowStartMs || timestampMs > nowMs + 1_000L) return null
    val raw = ((timestampMs - windowStartMs) / bucketDurationMs).toInt()
    return raw.coerceIn(0, window.bucketCount - 1)
  }

  for (sample in samples) {
    val idx = indexFor(sample.timestampMs) ?: continue
    sampleCoveredBuckets.add(idx)
    totals[idx]++
    if (sample.succeeded) successes[idx]++
    if (sample.latencyMs >= 0L) {
      timedCounts[idx]++
      latencySums[idx] += sample.latencyMs
    }
    if (sample.isLoopTrigger) {
      loopCounts[idx]++
      sampleLoopBuckets.add(idx)
    }
  }

  // Augment buckets with historical/cloud audit outcomes when no live sample covers them.
  for (entry in auditEntries) {
    val idx = indexFor(entry.timestampMs) ?: continue
    val isLoop = isLoopProtectionAuditEntry(entry)
    if (isLoop && idx !in sampleLoopBuckets) {
      loopCounts[idx]++
    }
    if (idx !in sampleCoveredBuckets) {
      when (entry.severity) {
        AuditSeverity.SUCCESS -> {
          totals[idx]++
          successes[idx]++
        }
        AuditSeverity.BLOCKED, AuditSeverity.CRITICAL -> {
          totals[idx]++
        }
        AuditSeverity.INFO -> Unit
      }
    }
  }

  val buckets =
    (0 until window.bucketCount).map { idx ->
      val start = windowStartMs + idx * bucketDurationMs
      val end = start + bucketDurationMs
      TelemetryBucket(
        startMs = start,
        endMs = end,
        label = labelFmt.format(Date(end)),
        totalExecutions = totals[idx],
        successCount = successes[idx],
        timedCount = timedCounts[idx],
        totalLatencyMs = latencySums[idx],
        loopTriggerCount = loopCounts[idx],
      )
    }

  val totalExecs = totals.sum()
  val totalSuccesses = successes.sum()
  val totalTimed = timedCounts.sum()
  val totalLatency = latencySums.sum()
  val totalLoops = loopCounts.sum()

  val summary =
    TelemetrySummary(
      overallSuccessRatePct = if (totalExecs == 0) null else (totalSuccesses * 100f) / totalExecs,
      avgLatencyMs = if (totalTimed == 0) null else totalLatency / totalTimed,
      totalExecutions = totalExecs,
      totalLoopTriggers = totalLoops,
      hasAnyData = totalExecs > 0 || totalTimed > 0 || totalLoops > 0,
    )

  return TelemetryChartData(buckets = buckets, summary = summary)
}

fun formatLatencyLabel(latencyMs: Long?): String =
  when {
    latencyMs == null -> "—"
    latencyMs >= 1_000L -> String.format(Locale.US, "%.1fs", latencyMs / 1_000f)
    else -> "${latencyMs}ms"
  }

fun formatPercentLabel(value: Float?): String =
  if (value == null) "—" else "${value.roundToInt()}%"
