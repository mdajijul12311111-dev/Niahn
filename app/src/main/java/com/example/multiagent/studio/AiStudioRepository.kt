package com.example.multiagent.studio

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStudioRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
const val MAX_INLINE_FILE_BYTES = 20L * 1024L * 1024L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

class AiStudioRepository {

  private fun baseModel(
    modelName: String,
    level: ThinkingLevel,
    systemInstructionText: String? = null,
    tools: List<Tool>? = null,
    schema: Schema? = null,
    maxTokens: Int? = null,
  ): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig { thinkingLevel = level }
          if (schema != null) {
            responseMimeType = "application/json"
            responseSchema = schema
          }
          if (maxTokens != null) {
            maxOutputTokens = maxTokens
          }
        },
      tools = tools,
      systemInstruction = systemInstructionText?.let { text -> content { text(text) } },
    )

  private val generalPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      systemInstructionText =
        "You are Elena AI Studio, a precise, helpful Android assistant. Respond clearly in Bengali or English matching the user's language.",
    )
  }

  private val generalFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      systemInstructionText =
        "You are Elena AI Studio, a precise, helpful Android assistant. Respond clearly in Bengali or English matching the user's language.",
    )
  }

  private val deepReasoningPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.MEDIUM,
      systemInstructionText =
        "You are Elena AI Studio in Deep Reasoning mode. Break down complex problems step by step clearly and thoroughly.",
    )
  }

  private val searchPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      tools = listOf(Tool.googleSearch()),
      systemInstructionText =
        "Provide accurate, up-to-date answers grounded in Google Search results. Summarize concisely and accurately.",
    )
  }

  private val searchFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      tools = listOf(Tool.googleSearch()),
      systemInstructionText =
        "Provide accurate, up-to-date answers grounded in Google Search results. Summarize concisely and accurately.",
    )
  }

  private val mapsPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      tools = listOf(Tool.googleMaps()),
      systemInstructionText =
        "Provide real-world place and location insights grounded in Google Maps results. Highlight names, helpful details, and directions when asked.",
    )
  }

  private val mapsFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      tools = listOf(Tool.googleMaps()),
      systemInstructionText =
        "Provide real-world place and location insights grounded in Google Maps results. Highlight names, helpful details, and directions when asked.",
    )
  }

  private val translateModel by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      systemInstructionText =
        "You are a fast, accurate translator. Output ONLY the translated text with natural tone and no extra commentary.",
    )
  }

  private val decisionSchema =
    Schema.obj(
      properties =
        mapOf(
          "verdict" to Schema.boolean(description = "True for Yes/Approve/Pass, false for No/Reject/Fail"),
          "confidenceScore" to Schema.integer(description = "Confidence from 0 to 100"),
          "category" to Schema.string(description = "Short classification label"),
          "rubricScore" to Schema.integer(description = "Overall rubric score from 0 to 100"),
          "reasoning" to Schema.string(description = "Brief 1-3 sentence justification"),
        )
    )

  private val decisionPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      schema = decisionSchema,
      maxTokens = 4096,
      systemInstructionText =
        "Evaluate the user's statement against their criteria with calibrated objectivity.",
    )
  }

  private val decisionFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      schema = decisionSchema,
      maxTokens = 4096,
      systemInstructionText =
        "Evaluate the user's statement against their criteria with calibrated objectivity.",
    )
  }

  private val matchSchema =
    Schema.obj(
      properties =
        mapOf(
          "matches" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "index" to Schema.integer(description = "0-based index of the candidate item"),
                      "score" to Schema.integer(description = "Semantic relevance score from 0 to 100"),
                      "reason" to Schema.string(description = "Short reason for the match"),
                    )
                ),
              description = "Ranked matching candidates ordered from highest score to lowest",
            )
        )
    )

  private val matchPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      schema = matchSchema,
      maxTokens = 4096,
      systemInstructionText =
        "Rank the provided candidate notes by semantic relevance to the search query. Include every candidate with score >= 20.",
    )
  }

  private val matchFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      schema = matchSchema,
      maxTokens = 4096,
      systemInstructionText =
        "Rank the provided candidate notes by semantic relevance to the search query. Include every candidate with score >= 20.",
    )
  }

  private val researchPlanSchema =
    Schema.obj(
      properties =
        mapOf(
          "queries" to
            Schema.array(
              items = Schema.string(),
              description = "2 to 3 focused web search queries covering distinct angles of the research topic",
            )
        )
    )

  private val researchPlanPrimary by lazy {
    baseModel(
      modelName = PRIMARY_MODEL,
      level = ThinkingLevel.LOW,
      schema = researchPlanSchema,
      maxTokens = 2048,
      systemInstructionText = "Break a research topic into 3 sharp, non-overlapping Google Search queries.",
    )
  }

  private val researchPlanFallback by lazy {
    baseModel(
      modelName = FALLBACK_MODEL,
      level = ThinkingLevel.MINIMAL,
      schema = researchPlanSchema,
      maxTokens = 2048,
      systemInstructionText = "Break a research topic into 3 sharp, non-overlapping Google Search queries.",
    )
  }

  private val imageModel by lazy {
    Firebase.ai.generativeModel(
      modelName = IMAGE_MODEL,
      generationConfig =
        generationConfig {
          responseModalities = listOf(ResponseModality.IMAGE)
          imageConfig =
            ImageConfig.builder()
              .setAspectRatio(AspectRatio.SQUARE_1x1)
              .setImageSize(ImageSize.SIZE_1K)
              .build()
        },
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  private fun extractGroundingSources(
    chunks: List<com.google.firebase.ai.type.GroundingChunk>?
  ): List<GroundingSource> {
    if (chunks.isNullOrEmpty()) return emptyList()
    return buildList {
      chunks.forEach { chunk ->
        chunk.web?.let { web ->
          val uri = web.uri.orEmpty().trim()
          if (uri.startsWith("https://") || uri.startsWith("http://")) {
            add(
              GroundingSource(
                title = web.title?.takeIf { it.isNotBlank() } ?: web.domain.orEmpty().ifBlank { uri },
                uri = uri,
                kind = "web",
              )
            )
          }
        }
        chunk.maps?.let { maps ->
          val uri = maps.uri.orEmpty().trim()
          if (uri.startsWith("https://") || uri.startsWith("http://")) {
            add(
              GroundingSource(
                title = maps.title?.takeIf { it.isNotBlank() } ?: "Google Maps Place",
                uri = uri,
                kind = "maps",
              )
            )
          }
        }
      }
    }.distinctBy { it.uri }
  }

  suspend fun searchGrounded(query: String): GroundedResult =
    runWithFallback(searchPrimary, searchFallback) { model ->
      val response = model.generateContent(query.trim())
      val text = response.text?.trim().orEmpty()
      val metadata = response.candidates.firstOrNull()?.groundingMetadata
      GroundedResult(
        text = text.ifBlank { "No grounded response returned." },
        sources = extractGroundingSources(metadata?.groundingChunks),
        queries = metadata?.webSearchQueries.orEmpty(),
      )
    }

  suspend fun mapsGrounded(query: String): GroundedResult =
    runWithFallback(mapsPrimary, mapsFallback) { model ->
      val response = model.generateContent(query.trim())
      val text = response.text?.trim().orEmpty()
      val metadata = response.candidates.firstOrNull()?.groundingMetadata
      GroundedResult(
        text = text.ifBlank { "No Maps response returned." },
        sources = extractGroundingSources(metadata?.groundingChunks),
        queries = metadata?.retrievalQueries.orEmpty(),
      )
    }

  suspend fun runDeepResearch(
    topic: String,
    onProgress: (String) -> Unit,
  ): ResearchReport {
    val cleanTopic = topic.trim()
    onProgress("Step 1/3: Planning focused research angles…")
    val planJson =
      runWithFallback(researchPlanPrimary, researchPlanFallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream("Research topic: $cleanTopic").collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
    val subQueries =
      runCatching {
        val arr = JSONObject(planJson).optJSONArray("queries")
        buildList {
          if (arr != null) {
            for (i in 0 until arr.length().coerceAtMost(3)) {
              val q = arr.optString(i).trim()
              if (q.isNotEmpty()) add(q)
            }
          }
        }
      }.getOrDefault(emptyList()).ifEmpty { listOf(cleanTopic) }

    val findings = mutableListOf<String>()
    val allSources = mutableListOf<GroundingSource>()
    subQueries.forEachIndexed { idx, q ->
      onProgress("Step 2/3: Researching (${idx + 1}/${subQueries.size}): $q")
      val res = searchGrounded(q)
      findings.add("### Angle ${idx + 1}: $q\n${res.text}")
      allSources.addAll(res.sources)
    }

    onProgress("Step 3/3: Synthesizing cited research report…")
    val synthesisPrompt = buildString {
      appendLine("Topic: $cleanTopic")
      appendLine()
      appendLine("Grounded findings from multiple Google Search queries:")
      findings.forEach {
        appendLine(it)
        appendLine()
      }
      appendLine("Write a concise, well-structured research brief with clear headings, key takeaways, and verified facts only.")
    }
    val reportText =
      runWithFallback(deepReasoningPrimary, generalFallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(synthesisPrompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString().trim()
      }

    return ResearchReport(
      topic = cleanTopic,
      subQueries = subQueries,
      summaryMarkdown = reportText.ifBlank { findings.joinToString("\n\n") },
      sources = allSources.distinctBy { it.uri },
    )
  }

  suspend fun streamChatTurn(
    mode: StudioChatMode,
    history: List<Content>,
    userMessage: String,
    onPartialText: (String) -> Unit,
  ): String {
    val primary =
      when (mode) {
        StudioChatMode.FAST -> generalFallback
        StudioChatMode.GENERAL -> generalPrimary
        StudioChatMode.DEEP -> deepReasoningPrimary
      }
    return if (mode == StudioChatMode.FAST) {
      withTimeout(FALLBACK_TIMEOUT_MS) {
        val chat = primary.startChat(history = history)
        val buffer = StringBuilder()
        chat.sendMessageStream(userMessage).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            buffer.append(delta)
            onPartialText(buffer.toString())
          }
        }
        buffer.toString().trim()
      }
    } else {
      runWithFallback(primary, generalFallback) { model ->
        val chat = model.startChat(history = history)
        val buffer = StringBuilder()
        chat.sendMessageStream(userMessage).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            buffer.append(delta)
            onPartialText(buffer.toString())
          }
        }
        buffer.toString().trim()
      }
    }
  }

  suspend fun analyzeDocument(
    file: PickedFileInfo,
    question: String,
    onPartialText: (String) -> Unit,
  ): String {
    val promptText =
      question.trim().ifEmpty {
        "Summarize the key points, extract important facts or structured items, and highlight action items from this document."
      }
    val payload =
      content {
        inlineData(file.bytes, file.mimeType)
        text(promptText)
      }
    return runWithFallback(generalPrimary, generalFallback) { model ->
      val buffer = StringBuilder()
      model.generateContentStream(payload).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onPartialText(buffer.toString())
        }
      }
      buffer.toString().trim()
    }
  }

  suspend fun transcribeAudio(
    file: PickedFileInfo,
    instruction: String,
    onPartialText: (String) -> Unit,
  ): String {
    val promptText =
      instruction.trim().ifEmpty {
        "Transcribe this audio accurately in its original language, then provide a brief 2-sentence summary at the end."
      }
    val payload =
      content {
        inlineData(file.bytes, file.mimeType)
        text(promptText)
      }
    return runWithFallback(generalPrimary, generalFallback) { model ->
      val buffer = StringBuilder()
      model.generateContentStream(payload).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onPartialText(buffer.toString())
        }
      }
      buffer.toString().trim()
    }
  }

  suspend fun translateText(
    sourceText: String,
    targetLanguage: StudioLanguage,
    onPartialText: (String) -> Unit,
  ): String =
    withTimeout(FALLBACK_TIMEOUT_MS) {
      val prompt = "Translate the following text into ${targetLanguage.label}:\n\n${sourceText.trim()}"
      val buffer = StringBuilder()
      translateModel.generateContentStream(prompt).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onPartialText(buffer.toString())
        }
      }
      buffer.toString().trim()
    }

  suspend fun evaluateDecision(statement: String, criteria: String): DecisionResult {
    val prompt = buildString {
      appendLine("Statement / Item to evaluate:")
      appendLine(statement.trim())
      appendLine()
      appendLine("Evaluation criteria / question:")
      appendLine(criteria.trim().ifEmpty { "Should this be approved as clear, safe, and actionable?" })
    }
    val rawJson =
      runWithFallback(decisionPrimary, decisionFallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
    if (rawJson.isBlank()) throw IllegalStateException("Model returned empty JSON.")
    val json = JSONObject(rawJson)
    return DecisionResult(
      verdict = json.optBoolean("verdict", false),
      confidenceScore = json.optInt("confidenceScore", 0).coerceIn(0, 100),
      category = json.optString("category", "General"),
      rubricScore = json.optInt("rubricScore", 0).coerceIn(0, 100),
      reasoning = json.optString("reasoning", ""),
    )
  }

  suspend fun semanticMatch(query: String, candidates: List<String>): List<MatchEntry> {
    if (candidates.isEmpty()) return emptyList()
    val prompt = buildString {
      appendLine("Search query: ${query.trim()}")
      appendLine()
      appendLine("Candidates:")
      candidates.forEachIndexed { index, text ->
        appendLine("[$index] ${text.trim()}")
      }
    }
    val rawJson =
      runWithFallback(matchPrimary, matchFallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
    if (rawJson.isBlank()) throw IllegalStateException("Model returned empty JSON.")
    val root = JSONObject(rawJson)
    val array = root.optJSONArray("matches") ?: return emptyList()
    return buildList {
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val idx = obj.optInt("index", -1)
        if (idx in candidates.indices) {
          add(
            MatchEntry(
              index = idx,
              noteText = candidates[idx],
              score = obj.optInt("score", 0).coerceIn(0, 100),
              reason = obj.optString("reason", ""),
            )
          )
        }
      }
    }.sortedByDescending { it.score }
  }

  suspend fun generateImage(prompt: String): Bitmap {
    val response = withTimeout(IMAGE_TIMEOUT_MS) { imageModel.generateContent(prompt.trim()) }
    val imagePart =
      response.candidates
        .firstOrNull()
        ?.content
        ?.parts
        ?.filterIsInstance<ImagePart>()
        ?.firstOrNull()
    return imagePart?.image
      ?: throw IllegalStateException("No image was returned by the model.")
  }
}
