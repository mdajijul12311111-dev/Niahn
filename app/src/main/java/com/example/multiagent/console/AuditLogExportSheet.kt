package com.example.multiagent.console

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.AuditLogEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogExportSheet(
  allLogs: List<AuditLogEntry>,
  filteredLogs: List<AuditLogEntry>,
  queryState: AuditQueryState,
  onDismiss: () -> Unit,
  onSaveReport: (format: AuditExportFormat, entries: List<AuditLogEntry>, filterLabel: String) -> Unit,
  onShareReport: (format: AuditExportFormat, entries: List<AuditLogEntry>, filterLabel: String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedFormat by remember { mutableStateOf(AuditExportFormat.JSON) }
  var useFilteredScope by remember(queryState) {
    mutableStateOf(queryState.hasActiveFilters)
  }

  val targetEntries = if (useFilteredScope) filteredLogs else allLogs
  val filterLabel = if (useFilteredScope) queryState.summaryLabel() else AuditFilter.ALL.name
  val previewText =
    remember(targetEntries, selectedFormat, filterLabel) {
      if (targetEntries.isEmpty()) {
        ""
      } else {
        AuditLogExporter.buildPreview(
          AuditLogExporter.format(
            entries = targetEntries.take(3),
            format = selectedFormat,
            filterLabel = filterLabel,
          )
        )
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = stringResource(R.string.audit_export_sheet_title),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.audit_export_sheet_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.audit_export_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.audit_export_format_label),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AuditExportFormat.entries.forEach { format ->
            val labelRes =
              when (format) {
                AuditExportFormat.JSON -> R.string.audit_export_format_json
                AuditExportFormat.CSV -> R.string.audit_export_format_csv
              }
            FilterChip(
              selected = selectedFormat == format,
              onClick = { selectedFormat = format },
              label = { Text(stringResource(labelRes), fontWeight = FontWeight.SemiBold) },
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("audit_export_format_${format.extension}"),
            )
          }
        }
      }

      if (queryState.hasActiveFilters) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.audit_export_scope_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = useFilteredScope,
              onClick = { useFilteredScope = true },
              label = {
                Text(
                  stringResource(R.string.audit_export_scope_filtered, filteredLogs.size),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audit_export_scope_filtered"),
            )
            FilterChip(
              selected = !useFilteredScope,
              onClick = { useFilteredScope = false },
              label = {
                Text(
                  stringResource(R.string.audit_export_scope_all, allLogs.size),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audit_export_scope_all"),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text =
            "${stringResource(R.string.audit_export_preview_label)} (${targetEntries.size} ${selectedFormat.label})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              previewText.ifBlank { stringResource(R.string.audit_export_empty_warning) },
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color =
              if (previewText.isBlank()) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            onShareReport(selectedFormat, targetEntries, filterLabel)
            onDismiss()
          },
          enabled = targetEntries.isNotEmpty(),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audit_export_share_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.audit_export_share_button), maxLines = 1)
        }
        Button(
          onClick = {
            onSaveReport(selectedFormat, targetEntries, filterLabel)
            onDismiss()
          },
          enabled = targetEntries.isNotEmpty(),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audit_export_save_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.audit_export_save_button), maxLines = 1)
        }
      }
    }
  }
}
