package com.example.multiagent

import com.example.multiagent.console.AuditExportFormat
import com.example.multiagent.console.AuditLogExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditLogExporterTest {
  private val sampleEntries =
    listOf(
      AuditLogEntry(
        id = 1L,
        timestampMs = 1_700_000_000_000L,
        source = "ActionGuard",
        message = "Blocked \"unsafe\" action, line1\nline2",
        severity = AuditSeverity.BLOCKED,
      ),
      AuditLogEntry(
        id = -2L,
        timestampMs = 1_700_000_005_000L,
        source = "Cloud",
        message = "=SUM(A1:A2)",
        severity = AuditSeverity.INFO,
      ),
    )

  @Test
  fun jsonFormattingEscapesQuotesNewlinesAndIncludesMetadata() {
    val json =
      AuditLogExporter.formatAsJson(
        entries = sampleEntries,
        filterLabel = "BLOCKED",
        exportedAtMs = 1_700_000_010_000L,
      )
    assertTrue(json.contains("\"filter\": \"BLOCKED\""))
    assertTrue(json.contains("\"count\": 2"))
    assertTrue(json.contains("\"id\": 1"))
    assertTrue(json.contains("\"id\": -2"))
    assertTrue(json.contains("Blocked \\\"unsafe\\\" action, line1\\nline2"))
    assertTrue(json.contains("=SUM(A1:A2)"))
  }

  @Test
  fun csvFormattingAppliesRfc4180QuotingAndFormulaNeutralization() {
    val csv = AuditLogExporter.formatAsCsv(sampleEntries)
    val lines = csv.split("\r\n")
    assertEquals("id,timestamp_ms,timestamp_iso,severity,source,message", lines[0])
    assertTrue(csv.contains("\"Blocked \"\"unsafe\"\" action, line1\nline2\""))
    // Negative numeric ID stays numeric without leading apostrophe.
    assertTrue(csv.contains("\r\n-2,"))
    // Leading '=' formula is neutralized with apostrophe and quoted.
    assertTrue(csv.contains("\"'=SUM(A1:A2)\""))
  }

  @Test
  fun emptyEntriesProduceValidJsonAndCsvHeaderOnly() {
    val json = AuditLogExporter.formatAsJson(emptyList(), filterLabel = "ALL", exportedAtMs = 0L)
    assertTrue(json.contains("\"count\": 0"))
    assertTrue(json.contains("\"entries\": []"))

    val csv = AuditLogExporter.formatAsCsv(emptyList())
    assertEquals("id,timestamp_ms,timestamp_iso,severity,source,message\r\n", csv)
  }

  @Test
  fun buildFileNameUsesUtcExtension() {
    val jsonName = AuditLogExporter.buildFileName(AuditExportFormat.JSON, 0L)
    val csvName = AuditLogExporter.buildFileName(AuditExportFormat.CSV, 0L)
    assertEquals("multiagent_audit_19700101_000000.json", jsonName)
    assertEquals("multiagent_audit_19700101_000000.csv", csvName)
    assertFalse(jsonName.contains(" "))
  }

  @Test
  fun buildPreviewTruncatesLongOutputWithEllipsis() {
    val manyLines = (1..20).joinToString("\n") { "line $it" }
    val preview = AuditLogExporter.buildPreview(manyLines, maxLines = 4)
    assertTrue(preview.endsWith("…"))
    assertEquals(5, preview.lines().size)
  }
}
