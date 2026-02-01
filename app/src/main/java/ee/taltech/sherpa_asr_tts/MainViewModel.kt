package ee.taltech.sherpa_asr_tts

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.service.LLMService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class MainViewModel(
    private val asr: SharedAsr,
    private val context: Context,
    private val externalScope: CoroutineScope
) : ViewModel() {
    private var sharedTts: SharedTts? = null
    private var autoPlayTts: Boolean = false
    private var muteAsrDuringTts: Boolean = true
    private var autoProcessLlm: Boolean = true // New: auto-process LLM
    private val llmService = LLMService()
    
    // Conversation history for chatbot memory
    private val conversationHistory = mutableListOf<ChatMessage>()
    
    // Maximum number of messages to keep in history (to prevent token overflow)
    private val maxHistorySize = 20
    
    // LLM response state
    private val _llmResponse = MutableStateFlow("")
    val llmResponse: StateFlow<String> = _llmResponse.asStateFlow()
    
    // LLM processing state
    private val _isLlmProcessing = MutableStateFlow(false)
    val isLlmProcessing: StateFlow<Boolean> = _isLlmProcessing.asStateFlow()
    
    // Tool execution status state
    private val _toolExecutionStatus = MutableStateFlow("")
    val toolExecutionStatus: StateFlow<String> = _toolExecutionStatus.asStateFlow()
    
    // Current tool being executed
    private val _currentToolName = MutableStateFlow<String?>(null)
    val currentToolName: StateFlow<String?> = _currentToolName.asStateFlow()

    init {
        // Initialize TTS
        sharedTts = SharedTts(context, externalScope)
    }

    fun getAsrText(): Flow<String> {
        return asr.textFlow()
    }

    fun setAutoPlayTts(enabled: Boolean) {
        autoPlayTts = enabled
    }

    fun getAutoPlayTts(): Boolean {
        return autoPlayTts
    }

    fun setMuteAsrDuringTts(enabled: Boolean) {
        muteAsrDuringTts = enabled
    }

    fun getMuteAsrDuringTts(): Boolean {
        return muteAsrDuringTts
    }
    
    // New: Set auto-process LLM
    fun setAutoProcessLlm(enabled: Boolean) {
        autoProcessLlm = enabled
    }
    
    // New: Get auto-process LLM setting
    fun getAutoProcessLlm(): Boolean {
        return autoProcessLlm
    }

    fun playFinalSentence(text: String) {
        if (muteAsrDuringTts) {
            asr.pauseAsr()
        }

        // Set up TTS completion callback to resume ASR when TTS finishes
        sharedTts?.setTtsCompletionCallback {
            if (muteAsrDuringTts) {
                asr.resumeAsr()
            }
        }

        sharedTts?.generateAndPlay(text, 0, 1f)
    }
    
    // New: Process text with LLM and speak response
    fun processWithLlmAndSpeak(text: String) {
        viewModelScope.launch {
            _isLlmProcessing.value = true
            _llmResponse.value = "Thinking..."
            _toolExecutionStatus.value = ""
            _currentToolName.value = null
            
            try {
                // Add user message to conversation history
                conversationHistory.add(ChatMessage.user(text))
                
                // Trim history if it exceeds max size (keep recent messages)
                trimConversationHistory()
                
                // Send message to LLM with conversation history and tool status callback
                val result = llmService.sendMessageWithTools(
                    messages = conversationHistory.toList(),
                    onToolExecution = { status ->
                        _toolExecutionStatus.value = status
                        // Extract tool name from status if possible
                        when {
                            status.contains("search_web") -> _currentToolName.value = "search_web"
                            status.contains("fetch_web_content") -> _currentToolName.value = "fetch_web_content"
                        }
                    }
                )
                
                result.fold(
                    onSuccess = { toolCallResult ->
                        val response = toolCallResult.response
                        _llmResponse.value = response
                        _toolExecutionStatus.value = "" // Clear tool status
                        _currentToolName.value = null
                        
                        // Update conversation history with the response
                        // The sendMessageWithTools already adds assistant messages to its internal history
                        // but we need to add the final assistant response to our maintained history
                        if (response.isNotBlank()) {
                            conversationHistory.add(ChatMessage.assistant(response))
                        }
                        
                        // Speak the LLM response
                        if (response.isNotBlank()) {
                            playFinalSentence(response)
                        }
                    },
                    onFailure = { error ->
                        _llmResponse.value = "Error: ${error.message}"
                        _toolExecutionStatus.value = ""
                        _currentToolName.value = null
                        // Remove the user message if we got an error
                        if (conversationHistory.isNotEmpty() &&
                            conversationHistory.last().role == "user") {
                            conversationHistory.removeAt(conversationHistory.size - 1)
                        }
                    }
                )
            } catch (e: Exception) {
                _llmResponse.value = "Error: ${e.message}"
                _toolExecutionStatus.value = ""
                _currentToolName.value = null
                // Remove the user message if we got an error
                if (conversationHistory.isNotEmpty() &&
                    conversationHistory.last().role == "user") {
                    conversationHistory.removeAt(conversationHistory.size - 1)
                }
            } finally {
                _isLlmProcessing.value = false
                _toolExecutionStatus.value = ""
                _currentToolName.value = null
            }
        }
    }
    
    /**
     * Trim conversation history to keep it within maxHistorySize
     * Keeps the most recent messages
     */
    private fun trimConversationHistory() {
        while (conversationHistory.size > maxHistorySize) {
            conversationHistory.removeAt(0)
        }
    }
    
    /**
     * Clear conversation history (start fresh conversation)
     */
    fun clearConversationHistory() {
        conversationHistory.clear()
        _llmResponse.value = ""
        _toolExecutionStatus.value = ""
        _currentToolName.value = null
    }
    
    /**
     * Get the current conversation history size
     */
    fun getConversationHistorySize(): Int {
        return conversationHistory.size
    }
    
    // New: Process final sentence with LLM (called automatically or manually)
    fun processFinalSentenceWithLlm(text: String) {
        if (text.isNotBlank()) {
            processWithLlmAndSpeak(text)
        }
    }

    fun startListeningForFinalSentences() {
        getAsrText()
            .filter { it.startsWith("final: ") }
            .map { it.removePrefix("final: ") }
            .onEach { finalText ->
                if (autoPlayTts && finalText.isNotBlank()) {
                    playFinalSentence(finalText)
                }
                // New: Auto-process with LLM if enabled
                if (autoProcessLlm && finalText.isNotBlank()) {
                    processFinalSentenceWithLlm(finalText)
                }
            }
            .launchIn(viewModelScope)
    }
}