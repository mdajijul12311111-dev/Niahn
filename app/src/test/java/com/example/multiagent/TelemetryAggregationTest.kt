package com.example.multiagent

import com.example.multiagent.console.ExecutionTelemetrySample
import com.example.multiagent.console.TelemetryBucketWindow
import com.example.multiagent.console.aggregateTelemetryBuckets
import com.example.multiagent.console.formatLatencyLabel
import com.example.multiagent.console.formatPercentLabel
import com.example.multiagent.console.isLoopProtectionAuditEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryAggregationTest {
  private val nowMs = 1_700_000_000_000L

  @Test
  fun emptyWindowReturnsNoDataSummary() {
    val result =
      aggregateTelemetryBuckets(
        samples = emptyList(),
        auditEntries = emptyList(),
        window = TelemetryBucketWindow.MIN_5,
        nowMs = nowMs,
      )
    assertFalse(result.summary.hasAnyData)
    assertNull(result.summary.overallSuccessRatePct)
    assertNull(result.summary.avgLatencyMs)
    assertEquals(0, result.summary.totalLoopTriggers)
    assertEquals(TelemetryBucketWindow.MIN_5.bucketCount, result.buckets.size)
  }

  @Test
  fun aggregatesSamplesIntoSuccessRateLatencyAndLoopTriggers() {
    val samples =
      listOf(
        ExecutionTelemetrySample(1L, nowMs - 10_000L, latencyMs = 200L, succeeded = true, source = "Back"),
        ExecutionTelemetrySample(2L, nowMs - 5_000L, latencyMs = 400L, succeeded = true, source = "Home"),
        ExecutionTelemetrySample(
          id = 3L,
          timestampMs = nowMs - 2_000L,
          latencyMs = 0L,
          succeeded = false,
          source = "LoopGuard",
          isLoopTrigger = true,
        ),
      )
    val result =
      aggregateTelemetryBuckets(
        samples = samples,
        auditEntries = emptyList(),
        window = TelemetryBucketWindow.MIN_5,
        nowMs = nowMs,
      )
    assertTrue(result.summary.hasAnyData)
    assertEquals(3, result.summary.totalExecutions)
    assertEquals(200L, result.summary.avgLatencyMs) // (200 + 400 + 0) / 3
    assertEquals(66.67f, result.summary.overallSuccessRatePct!!, 0.1f)
    assertEquals(1, result.summary.totalLoopTriggers)
  }

  @Test
  fun augmentsUncoveredBucketsWithMultipleAuditEntries() {
    val auditEntries =
      listOf(
        AuditLogEntry(1L, nowMs - 60_000L, "MultiAgentViewModel", "Action allowed: Back", AuditSeverity.SUCCESS),
        AuditLogEntry(2L, nowMs - 58_000L, "LoopGuardrail", "[LOOP_GUARD] CONSECUTIVE_REPEAT", AuditSeverity.CRITICAL),
      )
    assertFalse(isLoopProtectionAuditEntry(auditEntries[0]))
    assertTrue(isLoopProtectionAuditEntry(auditEntries[1]))

    val result =
      aggregateTelemetryBuckets(
        samples = emptyList(),
        auditEntries = auditEntries,
        window = TelemetryBucketWindow.MIN_5,
        nowMs = nowMs,
      )
    assertEquals(2, result.summary.totalExecutions)
    assertEquals(50f, result.summary.overallSuccessRatePct!!, 0.01f)
    assertEquals(1, result.summary.totalLoopTriggers)
    assertNull(result.summary.avgLatencyMs)
  }

  @Test
  fun formatsLatencyAndPercentLabelsCleanly() {
    assertEquals("—", formatLatencyLabel(null))
    assertEquals("420ms", formatLatencyLabel(420L))
    assertEquals("1.5s", formatLatencyLabel(1_500L))
    assertEquals("—", formatPercentLabel(null))
    assertEquals("92%", formatPercentLabel(91.7f))
  }
}
