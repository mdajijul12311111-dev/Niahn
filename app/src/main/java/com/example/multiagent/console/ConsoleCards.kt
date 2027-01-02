package com.example.multiagent.console

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.multiagent.AgentChannelRole
import com.example.multiagent.AgentLoopMessage
import com.example.multiagent.AiChatTurn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

@Composable
fun PermissionsStatusCard(
  serviceConnected: Boolean,
  onOpenAccessibility: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var micGranted by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  val needsNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
  var notifGranted by remember {
    mutableStateOf(
      !needsNotifPermission ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
    )
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        micGranted =
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        notifGranted =
          !needsNotifPermission ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
              PackageManager.PERMISSION_GRANTED
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val micLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      micGranted = granted
    }
  val notifLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      notifGranted = granted
    }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth().testTag("console_permissions_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = stringResource(R.string.console_permissions_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PermissionChip(
          label = stringResource(R.string.console_perm_mic),
          granted = micGranted,
          icon = Icons.Filled.Mic,
          onClick = {
            if (!micGranted) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
          },
          testTag = "perm_chip_mic",
        )
        if (needsNotifPermission) {
          PermissionChip(
            label = stringResource(R.string.console_perm_notifications),
            granted = notifGranted,
            icon = Icons.Filled.Notifications,
            onClick = {
              if (!notifGranted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            testTag = "perm_chip_notifications",
          )
        }
        PermissionChip(
          label = stringResource(R.string.console_perm_accessibility),
          granted = serviceConnected,
          icon = Icons.Filled.SettingsAccessibility,
          onClick = onOpenAccessibility,
          testTag = "perm_chip_accessibility",
        )
      }
    }
  }
}

@Composable
private fun PermissionChip(
  label: String,
  granted: Boolean,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
) {
  val tint =
    if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
  AssistChip(
    onClick = onClick,
    leadingIcon = {
      Icon(
        imageVector = if (granted) Icons.Filled.CheckCircle else icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(16.dp),
      )
    },
    label = {
      Text(
        text =
          if (granted) "$label ✓"
          else label,
        maxLines = 1,
      )
    },
    modifier = Modifier.heightIn(min = 48.dp).testTag(testTag),
  )
}

@Composable
fun BlockedPackagesCard(
  blockedPackages: Set<String>,
  activePackage: String?,
  onAddPackage: (String) -> Unit,
  onRemovePackage: (String) -> Unit,
  onRestoreDefaults: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  var inputPkg by rememberSaveable { mutableStateOf("") }
  var validationError by rememberSaveable { mutableStateOf<String?>(null) }

  val sortedPackages = remember(blockedPackages) { blockedPackages.toList().sorted() }
  val invalidPkgMsg = stringResource(R.string.console_blocked_invalid_pkg)

  val tryAddPackage: (String) -> Unit = { candidate ->
    val clean = candidate.trim()
    if (!PACKAGE_NAME_REGEX.matches(clean)) {
      validationError = invalidPkgMsg
    } else {
      validationError = null
      onAddPackage(clean)
      inputPkg = ""
    }
  }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth().testTag("console_blocked_packages_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Block,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "${stringResource(R.string.console_blocked_pkgs_label)} (${sortedPackages.size})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = { expanded = !expanded },
          modifier = Modifier.testTag("blocked_packages_toggle_button"),
        ) {
          Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = stringResource(R.string.console_toggle_section_cd),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = inputPkg,
              onValueChange = {
                inputPkg = it
                validationError = null
              },
              placeholder = { Text(stringResource(R.string.console_blocked_pkg_hint)) },
              singleLine = true,
              isError = validationError != null,
              modifier = Modifier.weight(1f).testTag("blocked_package_input"),
            )
            Button(
              onClick = { tryAddPackage(inputPkg) },
              enabled = inputPkg.isNotBlank(),
              modifier = Modifier.heightIn(min = 56.dp).testTag("blocked_package_add_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.console_blocked_add_cd),
              )
            }
          }
          if (validationError != null) {
            Text(
              text = validationError.orEmpty(),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
            )
          }

          if (!activePackage.isNullOrBlank() && activePackage !in blockedPackages) {
            AssistChip(
              onClick = { tryAddPackage(activePackage) },
              label = { Text("Block current: $activePackage", maxLines = 1) },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("block_active_package_chip"),
            )
          }

          sortedPackages.forEach { pkg ->
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = pkg,
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = { onRemovePackage(pkg) },
                  modifier = Modifier.testTag("unblock_pkg_$pkg"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.console_blocked_remove_cd),
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }

          TextButton(
            onClick = onRestoreDefaults,
            modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
              .testTag("blocked_packages_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.console_blocked_restore_defaults))
          }
        }
      }
    }
  }
}

private enum class HistoryTab {
  CHAT,
  AGENTS,
}

@Composable
fun ConversationHistoryCard(
  chatTurns: List<AiChatTurn>,
  communicationLog: List<AgentLoopMessage>,
  onClearSession: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable { mutableStateOf(HistoryTab.AGENTS) }
  var expanded by rememberSaveable { mutableStateOf(true) }
  val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth().testTag("console_history_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Forum,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.console_history_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (chatTurns.isNotEmpty() || communicationLog.isNotEmpty()) {
            IconButton(
              onClick = onClearSession,
              modifier = Modifier.testTag("console_clear_history_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.console_clear_history_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.testTag("console_history_toggle_button"),
          ) {
            Icon(
              imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
              contentDescription = stringResource(R.string.console_toggle_section_cd),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = selectedTab == HistoryTab.AGENTS,
              onClick = { selectedTab = HistoryTab.AGENTS },
              label = { Text("${stringResource(R.string.console_tab_agents)} (${communicationLog.size})") },
              modifier = Modifier.heightIn(min = 48.dp).testTag("history_tab_agents"),
            )
            FilterChip(
              selected = selectedTab == HistoryTab.CHAT,
              onClick = { selectedTab = HistoryTab.CHAT },
              label = { Text("${stringResource(R.string.console_tab_chat)} (${chatTurns.size})") },
              modifier = Modifier.heightIn(min = 48.dp).testTag("history_tab_chat"),
            )
          }

          if (selectedTab == HistoryTab.AGENTS) {
            if (communicationLog.isEmpty()) {
              Text(
                text = stringResource(R.string.console_history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              communicationLog.take(15).forEach { msg ->
                val accent =
                  when {
                    msg.isBlocked -> MaterialTheme.colorScheme.error
                    msg.role == AgentChannelRole.PLANNER -> MaterialTheme.colorScheme.primary
                    msg.role == AgentChannelRole.EXECUTOR -> MaterialTheme.colorScheme.tertiary
                    msg.role == AgentChannelRole.ASSISTANT -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  }
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = accent.copy(alpha = 0.08f),
                  border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Surface(shape = CircleShape, color = accent.copy(alpha = 0.18f)) {
                          Text(
                            text = msg.role.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                          )
                        }
                        if (msg.isBlocked) {
                          Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                          )
                        }
                      }
                      Text(
                        text = timeFormatter.format(Date(msg.timestampMs)),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Text(
                      text = msg.content,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          } else {
            if (chatTurns.isEmpty()) {
              Text(
                text = stringResource(R.string.console_history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              chatTurns.takeLast(12).forEach { turn ->
                val bg =
                  if (turn.isUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                val fg =
                  if (turn.isUser) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurface
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = bg,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Text(
                      text =
                        if (turn.isUser) stringResource(R.string.console_role_you)
                        else stringResource(R.string.console_agent_gemini),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = fg,
                    )
                    Text(
                      text = turn.text,
                      style = MaterialTheme.typography.bodySmall,
                      color = fg,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
