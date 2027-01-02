package com.example.multiagent

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.multiagent.console.sanitizeTextForSpeech
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun mainActivity_launchesWithoutCrashing_whenFirebaseMissingOrConfigured() {
    composeTestRule.waitForIdle()
    val hasFirebase = FirebaseApp.getApps(RuntimeEnvironment.getApplication()).isNotEmpty()
    // Either the auth screen or the Firebase config error screen must render without crashing.
    assertTrue("Activity should be active after launch (hasFirebase=$hasFirebase)", !composeTestRule.activity.isFinishing)
  }

  @Test
  fun sanitizeTextForSpeech_stripsMarkdownAndCapsLength() {
    val cleaned = sanitizeTextForSpeech("### **Hello** `world` ~~test~~ _done_")
    assertEquals("Hello world test done", cleaned)

    val truncated = sanitizeTextForSpeech("a".repeat(20), maxChars = 10)
    assertEquals("aaaaaaaaaa…", truncated)
  }
}
