package com.example.multiagent.console

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FilterListOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AgentPersona
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogSearchAndFilterControls(
  queryState: AuditQueryState,
  onQueryChange: (AuditQueryState) -> Unit,
) {
  var showAdvancedFilters by rememberSaveable { mutableStateOf(false) }
  var showDateRangeDialog by rememberSaveable { mutableStateOf(false) }

  val customRangeLabel =
    remember(queryState.customStartMs, queryState.customEndMs) {
      formatCustomDateRangeLabel(queryState.customStartMs, queryState.customEndMs)
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
      value = queryState.searchQuery,
      onValueChange = { onQueryChange(queryState.copy(searchQuery = it)) },
      placeholder = {
        Text(
          text = stringResource(R.string.audit_search_placeholder),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.Search,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
      },
      trailingIcon = {
        if (queryState.searchQuery.isNotEmpty()) {
          IconButton(
            onClick = { onQueryChange(queryState.copy(searchQuery = "")) },
            modifier = Modifier.testTag("audit_search_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Clear,
              contentDescription = stringResource(R.string.audit_search_clear_cd),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      },
      singleLine = true,
      shape = MaterialTheme.shapes.small,
      modifier = Modifier.fillMaxWidth().testTag("audit_search_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterChip(
        selected = showAdvancedFilters || queryState.personaFilter != null || queryState.timeRange != AuditTimeRange.ALL,
        onClick = { showAdvancedFilters = !showAdvancedFilters },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.FilterList,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            if (queryState.activeFilterCount > 0) {
              stringResource(R.string.audit_filters_button_count, queryState.activeFilterCount)
            } else {
              stringResource(R.string.audit_filters_button)
            }
          )
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("audit_toggle_filters_button"),
      )

      if (queryState.hasActiveFilters) {
        TextButton(
          onClick = { onQueryChange(queryState.cleared()) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audit_reset_filters_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.FilterListOff,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.audit_filters_reset))
        }
      }

      AuditFilter.entries.forEach { filter ->
        FilterChip(
          selected = queryState.statusFilter == filter,
          onClick = { onQueryChange(queryState.copy(statusFilter = filter)) },
          label = { Text(stringResource(filter.labelRes)) },
          modifier =
            Modifier.heightIn(min = 48.dp)
              .testTag("audit_filter_${filter.name.lowercase(Locale.ROOT)}"),
        )
      }
    }

    AnimatedVisibility(visible = showAdvancedFilters) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("audit_advanced_filters_panel"),
      ) {
        Column(
          modifier = Modifier.padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Person,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(R.string.audit_filter_persona_label),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = queryState.personaFilter == null,
              onClick = { onQueryChange(queryState.copy(personaFilter = null)) },
              label = { Text(stringResource(R.string.audit_filter_persona_all)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("audit_persona_filter_all"),
            )
            AgentPersona.entries.forEach { persona ->
              FilterChip(
                selected = queryState.personaFilter == persona,
                onClick = { onQueryChange(queryState.copy(personaFilter = persona)) },
                label = { Text(persona.displayName, maxLines = 1) },
                modifier =
                  Modifier.heightIn(min = 48.dp)
                    .testTag("audit_persona_filter_${persona.name.lowercase(Locale.ROOT)}"),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DateRange,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(R.string.audit_filter_time_label),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (queryState.timeRange == AuditTimeRange.CUSTOM && customRangeLabel.isNotBlank()) {
              Text(
                text = "($customRangeLabel)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AuditTimeRange.entries.forEach { range ->
              val labelText =
                if (range == AuditTimeRange.CUSTOM && customRangeLabel.isNotBlank() &&
                  queryState.timeRange == AuditTimeRange.CUSTOM
                ) {
                  customRangeLabel
                } else {
                  stringResource(range.labelRes)
                }
              FilterChip(
                selected = queryState.timeRange == range,
                onClick = {
                  if (range == AuditTimeRange.CUSTOM) {
                    showDateRangeDialog = true
                  } else {
                    onQueryChange(
                      queryState.copy(
                        timeRange = range,
                        customStartMs = null,
                        customEndMs = null,
                      )
                    )
                  }
                },
                label = { Text(labelText, maxLines = 1) },
                modifier =
                  Modifier.heightIn(min = 48.dp)
                    .testTag("audit_time_filter_${range.name.lowercase(Locale.ROOT)}"),
              )
            }
          }
        }
      }
    }
  }

  if (showDateRangeDialog) {
    val pickerState =
      rememberDateRangePickerState(
        initialSelectedStartDateMillis = queryState.customStartMs,
        initialSelectedEndDateMillis = queryState.customEndMs,
      )
    DatePickerDialog(
      onDismissRequest = { showDateRangeDialog = false },
      confirmButton = {
        TextButton(
          onClick = {
            val startUtc = pickerState.selectedStartDateMillis
            val endUtc = pickerState.selectedEndDateMillis
            if (startUtc != null || endUtc != null) {
              onQueryChange(
                queryState.copy(
                  timeRange = AuditTimeRange.CUSTOM,
                  customStartMs = startUtc?.let { utcDateMillisToLocalBoundary(it, endOfDay = false) },
                  customEndMs =
                    (endUtc ?: startUtc)?.let { utcDateMillisToLocalBoundary(it, endOfDay = true) },
                )
              )
            }
            showDateRangeDialog = false
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audit_date_range_apply_button"),
        ) {
          Text(stringResource(R.string.audit_time_picker_apply))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDateRangeDialog = false },
          modifier = Modifier.heightIn(min = 48.dp).testTag("audit_date_range_cancel_button"),
        ) {
          Text(stringResource(R.string.audit_time_picker_cancel))
        }
      },
    ) {
      DateRangePicker(
        state = pickerState,
        title = {
          Text(
            text = stringResource(R.string.audit_time_picker_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
          )
        },
        modifier = Modifier.heightIn(max = 460.dp),
      )
    }
  }
}
