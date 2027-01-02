package com.example.multiagent

import com.example.multiagent.console.AuditFilter
import com.example.multiagent.console.AuditQueryState
import com.example.multiagent.console.AuditTimeRange
import com.example.multiagent.console.applyAuditQuery
import com.example.multiagent.console.resolveEntryPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuditLogFilterTest {
  private val nowMs = 1_700_000_000_000L

  private val entries =
    listOf(
      AuditLogEntry(
        id = 1L,
        timestampMs = nowMs - 5L * 60_000L, // 5m ago
        source = "MultiAgentViewModel",
        message = "[VILLAIN] Action allowed: Back",
        severity = AuditSeverity.SUCCESS,
      ),
      AuditLogEntry(
        id = 2L,
        timestampMs = nowMs - 45L * 60_000L, // 45m ago
        source = "ActionGuard",
        message = "Blocked package access on vending",
        severity = AuditSeverity.BLOCKED,
        personaTag = AgentPersona.CALM_STRATEGIST.name,
      ),
      AuditLogEntry(
        id = 3L,
        timestampMs = nowMs - 3L * 60L * 60_000L, // 3h ago
        source = "LoopGuardrail",
        message = "Runaway loop locked (${AgentPersona.ENERGETIC_SCOUT.displayName})",
        severity = AuditSeverity.CRITICAL,
      ),
      AuditLogEntry(
        id = 4L,
        timestampMs = nowMs - 3L * 24L * 60L * 60_000L, // 3d ago
        source = "GuardConfig",
        message = "Thresholds updated",
        severity = AuditSeverity.INFO,
      ),
    )

  @Test
  fun resolvesPersonaFromTokenExplicitTagAndDisplayName() {
    assertEquals(AgentPersona.VILLAIN, resolveEntryPersona(entries[0]))
    assertEquals(AgentPersona.CALM_STRATEGIST, resolveEntryPersona(entries[1]))
    assertEquals(AgentPersona.ENERGETIC_SCOUT, resolveEntryPersona(entries[2]))
    assertNull(resolveEntryPersona(entries[3]))
  }

  @Test
  fun filtersByStatusIncludingInfo() {
    val result = applyAuditQuery(entries, AuditQueryState(statusFilter = AuditFilter.INFO), nowMs)
    assertEquals(listOf(4L), result.map { it.id })

    val blocked = applyAuditQuery(entries, AuditQueryState(statusFilter = AuditFilter.BLOCKED), nowMs)
    assertEquals(listOf(2L), blocked.map { it.id })
  }

  @Test
  fun filtersByPersonaAndSearchQuery() {
    val villainOnly =
      applyAuditQuery(entries, AuditQueryState(personaFilter = AgentPersona.VILLAIN), nowMs)
    assertEquals(listOf(1L), villainOnly.map { it.id })

    val searchSource =
      applyAuditQuery(entries, AuditQueryState(searchQuery = "guardconfig"), nowMs)
    assertEquals(listOf(4L), searchSource.map { it.id })

    val searchPersona =
      applyAuditQuery(entries, AuditQueryState(searchQuery = "energetic scout"), nowMs)
    assertEquals(listOf(3L), searchPersona.map { it.id })
  }

  @Test
  fun filtersByRelativeAndCustomTimeRange() {
    val last15m = applyAuditQuery(entries, AuditQueryState(timeRange = AuditTimeRange.LAST_15M), nowMs)
    assertEquals(listOf(1L), last15m.map { it.id })

    val last1h = applyAuditQuery(entries, AuditQueryState(timeRange = AuditTimeRange.LAST_1H), nowMs)
    assertEquals(listOf(1L, 2L), last1h.map { it.id })

    val custom =
      applyAuditQuery(
        entries,
        AuditQueryState(
          timeRange = AuditTimeRange.CUSTOM,
          customStartMs = nowMs - 4L * 60L * 60_000L,
          customEndMs = nowMs - 30L * 60_000L,
        ),
        nowMs,
      )
    assertEquals(listOf(2L, 3L), custom.map { it.id })
  }

  @Test
  fun combinesMultipleFiltersAndBuildsSummaryLabel() {
    val query =
      AuditQueryState(
        searchQuery = "back",
        statusFilter = AuditFilter.SUCCESS,
        personaFilter = AgentPersona.VILLAIN,
        timeRange = AuditTimeRange.LAST_15M,
      )
    assertEquals(4, query.activeFilterCount)
    assertEquals("SUCCESS+VILLAIN+LAST_15M+SEARCH", query.summaryLabel())
    assertEquals(listOf(1L), applyAuditQuery(entries, query, nowMs).map { it.id })
  }
}
