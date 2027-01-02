package com.example.multiagent.console

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.multiagent.AuditLogEntry
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AuditExportFormat(
  val extension: String,
  val mimeType: String,
  val label: String,
) {
  JSON("json", "application/json", "JSON"),
  CSV("csv", "text/csv", "CSV"),
}

/**
 * Formats, writes, and shares live audit log reports as RFC-8259 JSON or RFC-4180 CSV
 * with zero storage permissions (SAF CreateDocument + cache-scoped FileProvider).
 */
object AuditLogExporter {
  private const val EXPORT_SUBDIR = "exports"
  private const val MAX_PREVIEW_LINES = 8

  fun buildFileName(
    format: AuditExportFormat,
    timestampMs: Long = System.currentTimeMillis(),
  ): String {
    val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    return "multiagent_audit_${formatter.format(Date(timestampMs))}.${format.extension}"
  }

  fun format(
    entries: List<AuditLogEntry>,
    format: AuditExportFormat,
    filterLabel: String,
    exportedAtMs: Long = System.currentTimeMillis(),
  ): String =
    when (format) {
      AuditExportFormat.JSON -> formatAsJson(entries, filterLabel, exportedAtMs)
      AuditExportFormat.CSV -> formatAsCsv(entries)
    }

  fun formatAsJson(
    entries: List<AuditLogEntry>,
    filterLabel: String = "ALL",
    exportedAtMs: Long = System.currentTimeMillis(),
  ): String {
    val isoFormatter = isoUtcFormatter()
    val exportedAtIso = isoFormatter.format(Date(exportedAtMs))
    val sb = StringBuilder()
    sb.append("{\n")
    sb.append("  \"exportedAt\": \"").append(escapeJson(exportedAtIso)).append("\",\n")
    sb.append("  \"filter\": \"").append(escapeJson(filterLabel)).append("\",\n")
    sb.append("  \"count\": ").append(entries.size).append(",\n")
    if (entries.isEmpty()) {
      sb.append("  \"entries\": []\n")
    } else {
      sb.append("  \"entries\": [\n")
      entries.forEachIndexed { index, entry ->
        val tsIso = isoFormatter.format(Date(entry.timestampMs))
        sb.append("    {\n")
        sb.append("      \"id\": ").append(entry.id).append(",\n")
        sb.append("      \"timestampMs\": ").append(entry.timestampMs).append(",\n")
        sb.append("      \"timestampIso\": \"").append(escapeJson(tsIso)).append("\",\n")
        sb.append("      \"severity\": \"").append(escapeJson(entry.severity.name)).append("\",\n")
        sb.append("      \"source\": \"").append(escapeJson(entry.source)).append("\",\n")
        sb.append("      \"message\": \"").append(escapeJson(entry.message)).append("\"\n")
        sb.append("    }")
        if (index < entries.lastIndex) sb.append(',')
        sb.append('\n')
      }
      sb.append("  ]\n")
    }
    sb.append("}\n")
    return sb.toString()
  }

  fun formatAsCsv(entries: List<AuditLogEntry>): String {
    val isoFormatter = isoUtcFormatter()
    val sb = StringBuilder()
    sb.append("id,timestamp_ms,timestamp_iso,severity,source,message\r\n")
    entries.forEach { entry ->
      val tsIso = isoFormatter.format(Date(entry.timestampMs))
      sb.append(csvField(entry.id.toString())).append(',')
      sb.append(csvField(entry.timestampMs.toString())).append(',')
      sb.append(csvField(tsIso)).append(',')
      sb.append(csvField(entry.severity.name)).append(',')
      sb.append(csvField(entry.source)).append(',')
      sb.append(csvField(entry.message)).append("\r\n")
    }
    return sb.toString()
  }

  fun buildPreview(content: String, maxLines: Int = MAX_PREVIEW_LINES): String {
    val lines = content.lineSequence().take(maxLines).toList()
    val hasMore = content.lineSequence().drop(maxLines).any()
    return if (hasMore) {
      lines.joinToString("\n") + "\n…"
    } else {
      lines.joinToString("\n")
    }
  }

  fun writeToUri(context: Context, uri: Uri, content: String): Result<Int> = runCatching {
    val bytes = content.toByteArray(Charsets.UTF_8)
    val stream =
      context.contentResolver.openOutputStream(uri, "wt")
        ?: error("Unable to open destination file stream.")
    stream.use { out ->
      out.write(bytes)
      out.flush()
    }
    bytes.size
  }

  fun shareReport(
    context: Context,
    fileName: String,
    format: AuditExportFormat,
    content: String,
  ): Result<Unit> = runCatching {
    val exportDir = File(context.cacheDir, EXPORT_SUBDIR).apply { mkdirs() }
    val outFile = File(exportDir, fileName)
    outFile.writeText(content, Charsets.UTF_8)

    val authority = "${context.packageName}.fileprovider"
    val fileUri = FileProvider.getUriForFile(context, authority, outFile)

    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = format.mimeType
        putExtra(Intent.EXTRA_STREAM, fileUri)
        putExtra(Intent.EXTRA_SUBJECT, "MultiAgent Audit Log Report (${format.label})")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val chooser =
      Intent.createChooser(shareIntent, "Share ${format.label} Audit Report").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(chooser)
  }

  private fun isoUtcFormatter(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }

  internal fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format(Locale.US, "\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  /**
   * Neutralizes spreadsheet formula injection (leading =, +, -, @, tab, CR)
   * and applies RFC-4180 quoting.
   */
  internal fun csvField(raw: String): String {
    val neutralized =
      if (
        raw.isNotEmpty() &&
          (raw[0] == '=' || raw[0] == '+' || raw[0] == '@' || raw[0] == '\t' || raw[0] == '\r' ||
            (raw[0] == '-' && raw.toLongOrNull() == null))
      ) {
        "'$raw"
      } else {
        raw
      }
    val escaped = neutralized.replace("\"", "\"\"")
    return if (
      escaped.contains(',') || escaped.contains('"') || escaped.contains('\n') ||
        escaped.contains('\r') || neutralized !== raw
    ) {
      "\"$escaped\""
    } else {
      escaped
    }
  }
}
