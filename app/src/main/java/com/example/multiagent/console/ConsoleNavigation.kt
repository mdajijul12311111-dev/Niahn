package com.example.multiagent.console

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VoiceChat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiagent.settings.AppLanguage
import java.util.Locale

enum class ConsoleDestination(
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  CONSOLE(
    labelRes = R.string.nav_console,
    selectedIcon = Icons.Filled.Terminal,
    unselectedIcon = Icons.Outlined.Terminal,
  ),
  ACTIVITY(
    labelRes = R.string.nav_activity,
    selectedIcon = Icons.Filled.Insights,
    unselectedIcon = Icons.Outlined.Insights,
  ),
  PERSONAS(
    labelRes = R.string.nav_personas,
    selectedIcon = Icons.Filled.RecordVoiceOver,
    unselectedIcon = Icons.Outlined.RecordVoiceOver,
  ),
  GUARD(
    labelRes = R.string.nav_guard,
    selectedIcon = Icons.Filled.Tune,
    unselectedIcon = Icons.Outlined.Tune,
  ),
  STUDIO(
    labelRes = R.string.nav_studio,
    selectedIcon = Icons.Filled.VoiceChat,
    unselectedIcon = Icons.Outlined.VoiceChat,
  ),
}

@Composable
fun ConsoleBottomNavBar(
  selected: ConsoleDestination,
  onSelect: (ConsoleDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  NavigationBar(
    modifier = modifier.testTag("console_bottom_nav"),
    containerColor = MaterialTheme.colorScheme.surface,
    tonalElevation = 4.dp,
  ) {
    ConsoleDestination.entries.forEach { dest ->
      val isSelected = dest == selected
      val label = stringResource(dest.labelRes)
      NavigationBarItem(
        selected = isSelected,
        onClick = { onSelect(dest) },
        icon = {
          Icon(
            imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = label,
          )
        },
        label = {
          Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        alwaysShowLabel = true,
        modifier = Modifier.testTag("nav_item_${dest.name.lowercase(Locale.US)}"),
      )
    }
  }
}

@Composable
fun ConsoleNavRail(
  selected: ConsoleDestination,
  onSelect: (ConsoleDestination) -> Unit,
  language: AppLanguage,
  onToggleLanguage: () -> Unit,
  modifier: Modifier = Modifier,
) {
  NavigationRail(
    modifier = modifier.testTag("console_nav_rail"),
    containerColor = MaterialTheme.colorScheme.surface,
    header = {
      LanguageSwitchChip(
        language = language,
        onToggle = onToggleLanguage,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
      )
    },
  ) {
    ConsoleDestination.entries.forEach { dest ->
      val isSelected = dest == selected
      val label = stringResource(dest.labelRes)
      NavigationRailItem(
        selected = isSelected,
        onClick = { onSelect(dest) },
        icon = {
          Icon(
            imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = label,
          )
        },
        label = {
          Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        alwaysShowLabel = true,
        modifier = Modifier.testTag("nav_rail_item_${dest.name.lowercase(Locale.US)}"),
      )
    }
  }
}

@Composable
fun LanguageSwitchChip(
  language: AppLanguage,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onToggle,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
    modifier = modifier.heightIn(min = 48.dp).testTag("language_switch_button"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Language,
        contentDescription = stringResource(R.string.lang_switch_cd),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = language.shortLabel,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}
