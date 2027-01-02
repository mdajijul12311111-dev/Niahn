package com.example.multiagent.console

import com.example.R
import com.example.multiagent.AgentPersona
import com.example.multiagent.AuditLogEntry
import com.example.multiagent.AuditSeverity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AuditFilter(val labelRes: Int) {
  ALL(R.string.console_filter_all),
  INFO(R.string.console_filter_info),
  SUCCESS(R.string.console_filter_success),
  BLOCKED(R.string.console_filter_blocked),
  CRITICAL(R.string.console_filter_critical),
}

enum class AuditTimeRange(val labelRes: Int, val windowMs: Long? = null) {
  ALL(R.string.audit_time_all, null),
  LAST_15M(R.string.audit_time_15m, 15L * 60_000L),
  LAST_1H(R.string.audit_time_1h, 60L * 60_000L),
  TODAY(R.string.audit_time_today, null),
  LAST_24H(R.string.audit_time_24h, 24L * 60L * 60_000L),
  LAST_7D(R.string.audit_time_7d, 7L * 24L * 60L * 60_000L),
  CUSTOM(R.string.audit_time_custom, null),
}

data class AuditQueryState(
  val searchQuery: String = "",
  val statusFilter: AuditFilter = AuditFilter.ALL,
  val personaFilter: AgentPersona? = null,
  val timeRange: AuditTimeRange = AuditTimeRange.ALL,
  val customStartMs: Long? = null,
  val customEndMs: Long? = null,
) {
  val hasActiveFilters: Boolean
    get() = activeFilterCount > 0

  val activeFilterCount: Int
    get() {
      var count = 0
      if (searchQuery.isNotBlank()) count++
      if (statusFilter != AuditFilter.ALL) count++
      if (personaFilter != null) count++
      if (timeRange != AuditTimeRange.ALL) count++
      return count
    }

  fun cleared(): AuditQueryState = AuditQueryState()

  fun summaryLabel(): String = buildList {
    if (statusFilter != AuditFilter.ALL) add(statusFilter.name)
    if (personaFilter != null) add(personaFilter.name)
    if (timeRange != AuditTimeRange.ALL) add(timeRange.name)
    if (searchQuery.isNotBlank()) add("SEARCH")
  }.ifEmpty { listOf("ALL") }.joinToString("+")
}

private val PERSONA_TOKEN_REGEX =
  Regex("\\[(VILLAIN|CUTE_ROMANTIC|CALM_STRATEGIST|ENERGETIC_SCOUT)]")

/**
 * Resolves the [AgentPersona] associated with an [AuditLogEntry], checking the explicit
 * [AuditLogEntry.personaTag], structured `[PERSONA]` tokens synced through Firestore,
 * and localized persona names inside the log source/message.
 */
fun resolveEntryPersona(entry: AuditLogEntry): AgentPersona? {
  val explicit = entry.personaTag?.trim()
  if (!explicit.isNullOrEmpty()) {
    AgentPersona.entries.firstOrNull { it.name.equals(explicit, ignoreCase = true) }?.let {
      return it
    }
  }

  val match = PERSONA_TOKEN_REGEX.find(entry.message)
  if (match != null) {
    val token = match.groupValues[1]
    AgentPersona.entries.firstOrNull { it.name == token }?.let { return it }
  }

  val haystack = "${entry.source} ${entry.message}"
  val haystackLower = haystack.lowercase(Locale.ROOT)
  return AgentPersona.entries.firstOrNull { persona ->
    haystack.contains(persona.displayName) ||
      haystackLower.contains(persona.name.lowercase(Locale.ROOT)) ||
      haystackLower.contains(persona.name.lowercase(Locale.ROOT).replace('_', ' '))
  }
}

fun applyAuditQuery(
  entries: List<AuditLogEntry>,
  query: AuditQueryState,
  nowMs: Long = System.currentTimeMillis(),
): List<AuditLogEntry> {
  val needle = query.searchQuery.trim().lowercase(Locale.ROOT)
  val startOfTodayMs =
    if (query.timeRange == AuditTimeRange.TODAY) {
      startOfLocalDayMs(nowMs)
    } else {
      0L
    }

  return entries.filter { entry ->
    // 1. Status / severity filter
    val statusMatches =
      when (query.statusFilter) {
        AuditFilter.ALL -> true
        AuditFilter.INFO -> entry.severity == AuditSeverity.INFO
        AuditFilter.SUCCESS -> entry.severity == AuditSeverity.SUCCESS
        AuditFilter.BLOCKED -> entry.severity == AuditSeverity.BLOCKED
        AuditFilter.CRITICAL -> entry.severity == AuditSeverity.CRITICAL
      }
    if (!statusMatches) return@filter false

    // 2. Timestamp range filter
    val timeMatches =
      when (query.timeRange) {
        AuditTimeRange.ALL -> true
        AuditTimeRange.TODAY -> entry.timestampMs >= startOfTodayMs && entry.timestampMs <= nowMs + 60_000L
        AuditTimeRange.CUSTOM -> {
          val afterStart = query.customStartMs == null || entry.timestampMs >= query.customStartMs
          val beforeEnd = query.customEndMs == null || entry.timestampMs <= query.customEndMs
          afterStart && beforeEnd
        }
        else -> {
          val window = query.timeRange.windowMs
          window == null || (nowMs - entry.timestampMs) <= window
        }
      }
    if (!timeMatches) return@filter false

    // 3. Agent persona filter
    val entryPersona = if (query.personaFilter != null || needle.isNotEmpty()) resolveEntryPersona(entry) else null
    if (query.personaFilter != null && entryPersona != query.personaFilter) return@filter false

    // 4. Free-text search
    if (needle.isNotEmpty()) {
      val matchesMessage = entry.message.lowercase(Locale.ROOT).contains(needle)
      val matchesSource = entry.source.lowercase(Locale.ROOT).contains(needle)
      val matchesSeverity = entry.severity.name.lowercase(Locale.ROOT).contains(needle)
      val matchesPersona =
        entryPersona != null &&
          (entryPersona.displayName.lowercase(Locale.ROOT).contains(needle) ||
            entryPersona.name.lowercase(Locale.ROOT).contains(needle) ||
            entryPersona.name.lowercase(Locale.ROOT).replace('_', ' ').contains(needle))
      if (!matchesMessage && !matchesSource && !matchesSeverity && !matchesPersona) {
        return@filter false
      }
    }

    true
  }
}

fun formatCustomDateRangeLabel(startMs: Long?, endMs: Long?): String {
  if (startMs == null && endMs == null) return ""
  val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
  return when {
    startMs != null && endMs != null -> "${fmt.format(Date(startMs))} – ${fmt.format(Date(endMs))}"
    startMs != null -> "From ${fmt.format(Date(startMs))}"
    else -> "Until ${fmt.format(Date(endMs!!))}"
  }
}

/**
 * Converts a UTC midnight date millis returned by Material 3 DateRangePicker
 * into local start-of-day or end-of-day millis.
 */
fun utcDateMillisToLocalBoundary(utcMillis: Long, endOfDay: Boolean): Long {
  val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
  return Calendar.getInstance().apply {
    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
    if (endOfDay) {
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    } else {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
  }.timeInMillis
}

private fun startOfLocalDayMs(nowMs: Long): Long =
  Calendar.getInstance().apply {
    timeInMillis = nowMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
