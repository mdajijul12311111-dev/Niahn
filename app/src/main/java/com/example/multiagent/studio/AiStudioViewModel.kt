package com.example.multiagent.studio

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "AiStudioViewModel"

class AiStudioViewModel(
  private val repository: AiStudioRepository = AiStudioRepository(),
) : ViewModel() {

  private val _selectedTool = MutableStateFlow(StudioTool.SEARCH)
  val selectedTool: StateFlow<StudioTool> = _selectedTool.asStateFlow()

  private val _searchState = MutableStateFlow<StudioResultState<GroundedResult>>(StudioResultState.Idle)
  val searchState: StateFlow<StudioResultState<GroundedResult>> = _searchState.asStateFlow()

  private val _researchState = MutableStateFlow<StudioResultState<ResearchReport>>(StudioResultState.Idle)
  val researchState: StateFlow<StudioResultState<ResearchReport>> = _researchState.asStateFlow()

  private val _mapsState = MutableStateFlow<StudioResultState<GroundedResult>>(StudioResultState.Idle)
  val mapsState: StateFlow<StudioResultState<GroundedResult>> = _mapsState.asStateFlow()

  private val _chatMode = MutableStateFlow(StudioChatMode.GENERAL)
  val chatMode: StateFlow<StudioChatMode> = _chatMode.asStateFlow()

  private val _chatMessages = MutableStateFlow<List<StudioChatMessage>>(emptyList())
  val chatMessages: StateFlow<List<StudioChatMessage>> = _chatMessages.asStateFlow()

  private val _chatBusy = MutableStateFlow(false)
  val chatBusy: StateFlow<Boolean> = _chatBusy.asStateFlow()

  private val _chatError = MutableStateFlow<String?>(null)
  val chatError: StateFlow<String?> = _chatError.asStateFlow()

  private val chatHistory = mutableListOf<Content>()
  private var nextMsgId = 1L

  private val _docsState = MutableStateFlow<StudioResultState<String>>(StudioResultState.Idle)
  val docsState: StateFlow<StudioResultState<String>> = _docsState.asStateFlow()

  private val _audioState = MutableStateFlow<StudioResultState<String>>(StudioResultState.Idle)
  val audioState: StateFlow<StudioResultState<String>> = _audioState.asStateFlow()

  private val _translateState = MutableStateFlow<StudioResultState<String>>(StudioResultState.Idle)
  val translateState: StateFlow<StudioResultState<String>> = _translateState.asStateFlow()

  private val _decisionState = MutableStateFlow<StudioResultState<DecisionResult>>(StudioResultState.Idle)
  val decisionState: StateFlow<StudioResultState<DecisionResult>> = _decisionState.asStateFlow()

  private val _matchState = MutableStateFlow<StudioResultState<List<MatchEntry>>>(StudioResultState.Idle)
  val matchState: StateFlow<StudioResultState<List<MatchEntry>>> = _matchState.asStateFlow()

  private val _imageState = MutableStateFlow<StudioResultState<ImageOutput>>(StudioResultState.Idle)
  val imageState: StateFlow<StudioResultState<ImageOutput>> = _imageState.asStateFlow()

  fun selectTool(tool: StudioTool) {
    _selectedTool.value = tool
  }

  fun selectChatMode(mode: StudioChatMode) {
    _chatMode.value = mode
  }

  fun clearChat() {
    chatHistory.clear()
    _chatMessages.value = emptyList()
    _chatError.value = null
  }

  fun runSearch(query: String) {
    if (query.isBlank()) {
      _searchState.value = StudioResultState.Error("Please enter a search question.")
      return
    }
    viewModelScope.launch {
      _searchState.value = StudioResultState.Loading("Searching Google with Gemini…")
      try {
        _searchState.value = StudioResultState.Success(repository.searchGrounded(query))
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Search timed out", e)
        _searchState.value = StudioResultState.Error("Search timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Search failed", e)
        _searchState.value = StudioResultState.Error(e.localizedMessage ?: "Search failed.")
      }
    }
  }

  fun runResearch(topic: String) {
    if (topic.isBlank()) {
      _researchState.value = StudioResultState.Error("Please enter a research topic.")
      return
    }
    viewModelScope.launch {
      _researchState.value = StudioResultState.Loading("Starting multi-step web research…")
      try {
        val report =
          repository.runDeepResearch(topic) { status ->
            _researchState.value = StudioResultState.Loading(status)
          }
        _researchState.value = StudioResultState.Success(report)
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Research timed out", e)
        _researchState.value = StudioResultState.Error("Research timed out. Please try a narrower topic.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Research failed", e)
        _researchState.value = StudioResultState.Error(e.localizedMessage ?: "Research failed.")
      }
    }
  }

  fun runMaps(query: String) {
    if (query.isBlank()) {
      _mapsState.value = StudioResultState.Error("Please enter a place or Maps question.")
      return
    }
    viewModelScope.launch {
      _mapsState.value = StudioResultState.Loading("Querying Google Maps grounding…")
      try {
        _mapsState.value = StudioResultState.Success(repository.mapsGrounded(query))
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Maps query timed out", e)
        _mapsState.value = StudioResultState.Error("Maps query timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Maps query failed", e)
        _mapsState.value = StudioResultState.Error(e.localizedMessage ?: "Maps query failed.")
      }
    }
  }

  fun sendChatMessage(prompt: String) {
    val clean = prompt.trim()
    if (clean.isEmpty() || _chatBusy.value) return
    val mode = _chatMode.value
    val userMsg = StudioChatMessage(id = nextMsgId++, isUser = true, text = clean)
    val replyId = nextMsgId++
    _chatMessages.value =
      _chatMessages.value + userMsg + StudioChatMessage(id = replyId, isUser = false, text = "", modeLabel = mode.label)
    _chatBusy.value = true
    _chatError.value = null

    viewModelScope.launch {
      try {
        val reply =
          repository.streamChatTurn(
            mode = mode,
            history = chatHistory.toList(),
            userMessage = clean,
            onPartialText = { partial ->
              _chatMessages.value =
                _chatMessages.value.map { msg ->
                  if (msg.id == replyId) msg.copy(text = partial) else msg
                }
            },
          )
        if (reply.isNotBlank()) {
          chatHistory.add(content("user") { text(clean) })
          chatHistory.add(content("model") { text(reply) })
          if (chatHistory.size > 20) {
            chatHistory.subList(0, chatHistory.size - 20).clear()
          }
          _chatMessages.value =
            _chatMessages.value.map { msg ->
              if (msg.id == replyId) msg.copy(text = reply) else msg
            }
        } else {
          _chatMessages.value = _chatMessages.value.filterNot { it.id == replyId }
          _chatError.value = "Model returned an empty response."
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Chat turn timed out", e)
        _chatMessages.value = _chatMessages.value.filterNot { it.id == replyId && it.text.isBlank() }
        _chatError.value = "Response timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Chat turn failed", e)
        _chatMessages.value = _chatMessages.value.filterNot { it.id == replyId && it.text.isBlank() }
        _chatError.value = e.localizedMessage ?: "Chat request failed."
      } finally {
        _chatBusy.value = false
      }
    }
  }

  fun analyzeDocument(file: PickedFileInfo?, question: String) {
    if (file == null) {
      _docsState.value = StudioResultState.Error("Please select a file first (under 20 MB).")
      return
    }
    viewModelScope.launch {
      _docsState.value = StudioResultState.Loading("Analyzing ${file.displayName}…")
      try {
        val result =
          repository.analyzeDocument(file, question) { partial ->
            _docsState.value = StudioResultState.Success(partial)
          }
        if (result.isBlank()) {
          _docsState.value = StudioResultState.Error("Model returned an empty response.")
        } else {
          _docsState.value = StudioResultState.Success(result)
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Document analysis timed out", e)
        _docsState.value = StudioResultState.Error("Document analysis timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Document analysis failed", e)
        _docsState.value = StudioResultState.Error(e.localizedMessage ?: "Document analysis failed.")
      }
    }
  }

  fun transcribeAudio(file: PickedFileInfo?, instruction: String) {
    if (file == null) {
      _audioState.value = StudioResultState.Error("Please select an audio file first (under 20 MB).")
      return
    }
    viewModelScope.launch {
      _audioState.value = StudioResultState.Loading("Transcribing ${file.displayName}…")
      try {
        val result =
          repository.transcribeAudio(file, instruction) { partial ->
            _audioState.value = StudioResultState.Success(partial)
          }
        if (result.isBlank()) {
          _audioState.value = StudioResultState.Error("Model returned an empty transcript.")
        } else {
          _audioState.value = StudioResultState.Success(result)
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Audio transcription timed out", e)
        _audioState.value = StudioResultState.Error("Audio transcription timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Audio transcription failed", e)
        _audioState.value = StudioResultState.Error(e.localizedMessage ?: "Audio transcription failed.")
      }
    }
  }

  fun translate(sourceText: String, targetLanguage: StudioLanguage, onComplete: (String) -> Unit = {}) {
    if (sourceText.isBlank()) {
      _translateState.value = StudioResultState.Error("Enter text or tap Speak to translate.")
      return
    }
    viewModelScope.launch {
      _translateState.value = StudioResultState.Loading("Translating to ${targetLanguage.label}…")
      try {
        val result =
          repository.translateText(sourceText, targetLanguage) { partial ->
            _translateState.value = StudioResultState.Success(partial)
          }
        if (result.isBlank()) {
          _translateState.value = StudioResultState.Error("Translation returned empty text.")
        } else {
          _translateState.value = StudioResultState.Success(result)
          onComplete(result)
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Translation timed out", e)
        _translateState.value = StudioResultState.Error("Translation timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Translation failed", e)
        _translateState.value = StudioResultState.Error(e.localizedMessage ?: "Translation failed.")
      }
    }
  }

  fun evaluateDecision(statement: String, criteria: String) {
    if (statement.isBlank()) {
      _decisionState.value = StudioResultState.Error("Please enter a statement or proposal to evaluate.")
      return
    }
    viewModelScope.launch {
      _decisionState.value = StudioResultState.Loading("Evaluating with structured rubric…")
      try {
        _decisionState.value = StudioResultState.Success(repository.evaluateDecision(statement, criteria))
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Decision evaluation timed out", e)
        _decisionState.value = StudioResultState.Error("Evaluation timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Decision evaluation failed", e)
        _decisionState.value = StudioResultState.Error(e.localizedMessage ?: "Evaluation failed.")
      }
    }
  }

  fun runSemanticMatch(query: String, candidates: List<String>) {
    if (query.isBlank()) {
      _matchState.value = StudioResultState.Error("Please enter a search query.")
      return
    }
    if (candidates.isEmpty()) {
      _matchState.value = StudioResultState.Error("No saved items yet. Add at least one note below or in Settings.")
      return
    }
    viewModelScope.launch {
      _matchState.value = StudioResultState.Loading("Ranking ${candidates.size} items semantically…")
      try {
        _matchState.value = StudioResultState.Success(repository.semanticMatch(query, candidates))
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Semantic match timed out", e)
        _matchState.value = StudioResultState.Error("Semantic match timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Semantic match failed", e)
        _matchState.value = StudioResultState.Error(e.localizedMessage ?: "Semantic match failed.")
      }
    }
  }

  fun generateImage(prompt: String) {
    if (prompt.isBlank()) {
      _imageState.value = StudioResultState.Error("Please describe the image you want to generate.")
      return
    }
    viewModelScope.launch {
      _imageState.value = StudioResultState.Loading("Generating image (may take 30–60s)…")
      try {
        val bitmap = repository.generateImage(prompt)
        _imageState.value = StudioResultState.Success(ImageOutput(bitmap = bitmap, prompt = prompt.trim()))
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Image generation timed out", e)
        _imageState.value = StudioResultState.Error("Image generation timed out after 60 seconds.")
      } catch (e: QuotaExceededException) {
        Log.e(TAG, "Image generation quota exceeded", e)
        _imageState.value = StudioResultState.Error("Rate limit exceeded or Blaze plan required for image generation.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Image generation failed", e)
        _imageState.value = StudioResultState.Error(e.localizedMessage ?: "Image generation failed.")
      }
    }
  }
}
