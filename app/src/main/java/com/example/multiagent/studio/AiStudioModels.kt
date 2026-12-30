package com.example.multiagent.studio

import android.graphics.Bitmap

enum class StudioTool(
  val label: String,
  val subtitle: String,
  val testTag: String,
) {
  SEARCH("Search", "Google Search grounded answers & sources", "studio_tool_search"),
  GUARD("Guard", "Agent loop protection, ActionGuard & Gemini console", "studio_tool_guard"),
  RESEARCH("Research", "Multi-step Search-grounded cited report", "studio_tool_research"),
  MAPS("Maps", "Google Maps places & location insights", "studio_tool_maps"),
  CHAT("AI Chat", "Multi-turn Gemini chat with mode switcher", "studio_tool_chat"),
  DOCS("Docs", "Analyze PDF, TXT, DOCX, CSV or XLSX files", "studio_tool_docs"),
  AUDIO("Audio", "Transcribe audio files or live microphone", "studio_tool_audio"),
  TRANSLATE("Translate", "Live voice-to-voice & text translation", "studio_tool_translate"),
  DECIDE("Decide", "Yes/No check, category & rubric score", "studio_tool_decide"),
  MATCH("Match", "Semantic search & ranking on your notes", "studio_tool_match"),
  IMAGE("Image", "Generate AI images with Nano Banana 2.1", "studio_tool_image"),
  SCENE_3D("3D Hub", "Interactive native 3D neural core scene", "studio_tool_3d"),
  GAME("Game", "Play Orbit Pulse 2D arcade mini-game", "studio_tool_game"),
}

enum class StudioChatMode(
  val label: String,
  val modelHint: String,
  val testTag: String,
) {
  FAST("Fast", "gemini-3.5-flash-lite", "studio_chat_mode_fast"),
  GENERAL("General", "gemini-4-hydrogen (Low)", "studio_chat_mode_general"),
  DEEP("Deep", "gemini-4-hydrogen (Medium)", "studio_chat_mode_deep"),
}

enum class StudioLanguage(val label: String, val bcp47: String) {
  BENGALI("বাংলা (Bengali)", "bn-BD"),
  ENGLISH("English", "en-US"),
  HINDI("हिन्दी (Hindi)", "hi-IN"),
  ARABIC("العربية (Arabic)", "ar-SA"),
  SPANISH("Español (Spanish)", "es-ES"),
  JAPANESE("日本語 (Japanese)", "ja-JP"),
  FRENCH("Français (French)", "fr-FR"),
}

data class GroundingSource(
  val title: String,
  val uri: String,
  val kind: String,
)

data class GroundedResult(
  val text: String,
  val sources: List<GroundingSource>,
  val queries: List<String>,
)

data class ResearchReport(
  val topic: String,
  val subQueries: List<String>,
  val summaryMarkdown: String,
  val sources: List<GroundingSource>,
)

data class DecisionResult(
  val verdict: Boolean,
  val confidenceScore: Int,
  val category: String,
  val rubricScore: Int,
  val reasoning: String,
)

data class MatchEntry(
  val index: Int,
  val noteText: String,
  val score: Int,
  val reason: String,
)

data class StudioChatMessage(
  val id: Long,
  val isUser: Boolean,
  val text: String,
  val modeLabel: String = "",
)

data class PickedFileInfo(
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val bytes: ByteArray,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PickedFileInfo) return false
    return displayName == other.displayName &&
      mimeType == other.mimeType &&
      sizeBytes == other.sizeBytes &&
      bytes.contentEquals(other.bytes)
  }

  override fun hashCode(): Int {
    var result = displayName.hashCode()
    result = 31 * result + mimeType.hashCode()
    result = 31 * result + sizeBytes.hashCode()
    result = 31 * result + bytes.contentHashCode()
    return result
  }
}

sealed interface StudioResultState<out T> {
  data object Idle : StudioResultState<Nothing>
  data class Loading(val statusText: String = "Processing…") : StudioResultState<Nothing>
  data class Success<T>(val data: T) : StudioResultState<T>
  data class Error(val message: String) : StudioResultState<Nothing>
}

data class ImageOutput(
  val bitmap: Bitmap,
  val prompt: String,
)
