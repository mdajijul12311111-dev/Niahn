package com.example.multiagent.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

enum class AppLanguage(val tag: String, val shortLabel: String) {
  ENGLISH("en", "EN"),
  BENGALI("bn-BD", "বাং");

  fun toggled(): AppLanguage = if (this == ENGLISH) BENGALI else ENGLISH

  companion object {
    fun fromTag(tag: String?): AppLanguage =
      if (tag != null && tag.trim().lowercase(Locale.ROOT).startsWith("en")) ENGLISH
      else BENGALI
  }
}

/**
 * Applies the selected in-app locale (EN or BN) dynamically to all Compose
 * `stringResource(...)` lookups without recreating the host Activity.
 */
@Composable
fun ProvideAppLocale(
  languageTag: String,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val baseConfig = LocalConfiguration.current
  val language = AppLanguage.fromTag(languageTag)

  val (localizedContext, localizedConfig) =
    remember(baseContext, baseConfig, language) {
      val locale =
        if (language == AppLanguage.ENGLISH) Locale.ENGLISH
        else Locale.forLanguageTag("bn-BD")
      val config = Configuration(baseConfig)
      config.setLocale(locale)
      config.setLayoutDirection(locale)
      val ctx = baseContext.createConfigurationContext(config)
      ctx to config
    }

  CompositionLocalProvider(
    LocalContext provides localizedContext,
    LocalConfiguration provides localizedConfig,
    content = content,
  )
}
