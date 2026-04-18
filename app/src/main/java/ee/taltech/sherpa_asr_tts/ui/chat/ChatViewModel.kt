package ee.taltech.sherpa_asr_tts.ui.chat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ee.taltech.sherpa_asr_tts.AsrListeningState
import ee.taltech.sherpa_asr_tts.SharedAsr
import ee.taltech.sherpa_asr_tts.SharedTts
import ee.taltech.sherpa_asr_tts.VadState
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.ChatSession
import ee.taltech.sherpa_asr_tts.data.repository.ChatRepository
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

/**
 * ViewModel for chat functionality with persistence support
 * Extends MainViewModel functionality with session management and message persistence
 */
class ChatViewModel(
    private val asr: SharedAsr,
    private val context: Context,
    private val externalScope: CoroutineScope,
    private val chatRepository: ChatRepository,
    private val userId: String
) : ViewModel() {
    
    private var sharedTts: SharedTts? = null
    private var autoPlayTts: Boolean = false
    private var muteAsrDuringTts: Boolean = true
    private var autoProcessLlm: Boolean = true
    private var manualMuteAsr: Boolean = false
    private var wakeWordEnabled: Boolean = true
    private val llmService = LLMService()
    
    // In-memory conversation history (synced with database)
    private val conversationHistory = mutableListOf<ChatMessage>()
    
    // Maximum number of messages to keep in history (to prevent token overflow)
    private val maxHistorySize = 20
    
    // ==================== State Flows ====================
    
    // Current active session
    private val _currentSession = MutableStateFlow<ChatSession?>(null)
    val currentSession: StateFlow<ChatSession?> = _currentSession.asStateFlow()
    
    // Conversation history flow
    private val _conversationHistoryFlow = MutableStateFlow<List<ChatMessage>>(emptyList())
    val conversationHistoryFlow: StateFlow<List<ChatMessage>> = _conversationHistoryFlow.asStateFlow()
    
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
    
    // Available sessions for this user
    private val _userSessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val userSessions: StateFlow<List<ChatSession>> = _userSessions.asStateFlow()
    
    // Session loading state
    private val _isLoadingSession = MutableStateFlow(false)
    val isLoadingSession: StateFlow<Boolean> = _isLoadingSession.asStateFlow()

    init {
        // Initialize TTS
        sharedTts = SharedTts(context, externalScope)
        
        // ASR starts in STOPPED state by default - user must explicitly activate
        // No need to call manualUnmuteAsr() as ASR is already in STOPPED state
        
        // Load or create initial session
        viewModelScope.launch {
            loadOrCreateSession()
            loadUserSessions()
        }
    }
    
    // ==================== Listening State ====================
    
    fun getListeningState(): StateFlow<AsrListeningState> {
        return asr.listeningState
    }
    
    /**
     * Get VAD state flow for UI visualization
     */
    fun getVadState(): StateFlow<VadState> {
        return asr.vadState
    }
    
    /**
     * Check if VAD is enabled
     */
    fun isVadEnabled(): Boolean {
        return asr.isVadEnabled()
    }
    
    /**
     * Enable or disable VAD
     */
    fun setVadEnabled(enabled: Boolean) {
        asr.setVadEnabled(enabled)
    }
    
    /**
     * Set VAD sensitivity preset
     */
    fun setVadPreset(preset: String) {
        asr.setVadPreset(preset)
    }
    
    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        asr.setWakeWordEnabled(enabled)
    }
    
    fun isWakeWordEnabled(): Boolean {
        return wakeWordEnabled
    }
    
    /**
     * Manually activate listening mode (alternative to saying wake word)
     * Can be triggered by tapping the microphone icon
     */
    fun activateListening() {
        asr.activateListening()
    }
    
    /**
     * Stop listening and return to STOPPED state
     * Can be triggered by tapping the microphone icon when already listening
     */
    fun stopListening() {
        asr.stopListening()
    }
    
    /**
     * Check if ASR is currently stopped (not listening at all)
     */
    fun isAsrStopped(): Boolean {
        return asr.isAsrStopped()
    }
    
    // ==================== Session Management ====================
    
    /**
     * Load an existing session or create a new one
     */
    private suspend fun loadOrCreateSession() {
        _isLoadingSession.value = true
        try {
            val session = chatRepository.getOrCreateActiveSession(userId)
            _currentSession.value = session
            
            // Load messages for this session
            val messages = chatRepository.getMessagesForSessionOnce(session.id)
            conversationHistory.clear()
            conversationHistory.addAll(messages)
            _conversationHistoryFlow.value = conversationHistory.toList()
        } finally {
            _isLoadingSession.value = false
        }
    }
    
    /**
     * Load all user sessions
     */
    private suspend fun loadUserSessions() {
        _userSessions.value = chatRepository.getSessionsForUserOnce(userId)
    }
    
    /**
     * Observe user sessions as a flow
     */
    fun observeUserSessions(): Flow<List<ChatSession>> {
        return chatRepository.getSessionsForUser(userId)
    }
    
    /**
     * Load a specific session by ID
     */
    fun loadSession(sessionId: String) {
        viewModelScope.launch {
            _isLoadingSession.value = true
            try {
                val session = chatRepository.getSessionById(sessionId)
                if (session != null) {
                    _currentSession.value = session
                    
                    // Load messages for this session
                    val messages = chatRepository.getMessagesForSessionOnce(sessionId)
                    conversationHistory.clear()
                    conversationHistory.addAll(messages)
                    _conversationHistoryFlow.value = conversationHistory.toList()
                    
                    _llmResponse.value = ""
                }
            } finally {
                _isLoadingSession.value = false
            }
        }
    }
    
    /**
     * Start a new chat session
     */
    fun startNewSession() {
        viewModelScope.launch {
            _isLoadingSession.value = true
            try {
                val newSession = chatRepository.startNewSession(userId)
                _currentSession.value = newSession
                
                // Clear in-memory history
                conversationHistory.clear()
                _conversationHistoryFlow.value = emptyList()
                _llmResponse.value = ""
                _toolExecutionStatus.value = ""
                _currentToolName.value = null
                
                // Refresh sessions list
                loadUserSessions()
            } finally {
                _isLoadingSession.value = false
            }
        }
    }
    
    /**
     * Delete a session
     */
    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            chatRepository.deleteSession(sessionId)
            
            // If we deleted the current session, start a new one
            if (_currentSession.value?.id == sessionId) {
                loadOrCreateSession()
            }
            
            // Refresh sessions list
            loadUserSessions()
        }
    }
    
    // ==================== ASR/TTS Functions ====================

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
    
    fun setAutoProcessLlm(enabled: Boolean) {
        autoProcessLlm = enabled
    }
    
    fun getAutoProcessLlm(): Boolean {
        return autoProcessLlm
    }
    
    fun setManualMuteAsr(enabled: Boolean) {
        manualMuteAsr = enabled
        if (enabled) {
            asr.manualMuteAsr()
        } else {
            asr.manualUnmuteAsr()
        }
    }
    
    fun getManualMuteAsr(): Boolean {
        return manualMuteAsr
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
    
    // ==================== LLM Processing ====================
    
    /**
     * Process text with LLM and speak response
     */
    fun processWithLlmAndSpeak(text: String) {
        viewModelScope.launch {
            _isLlmProcessing.value = true
            _llmResponse.value = "Thinking..."
            _toolExecutionStatus.value = ""
            _currentToolName.value = null
            
            val currentSessionId = _currentSession.value?.id ?: return@launch
            
            try {
                // Add user message to conversation history
                val userMessage = ChatMessage.user(text)
                conversationHistory.add(userMessage)
                _conversationHistoryFlow.value = conversationHistory.toList()
                
                // Save user message to database
                chatRepository.saveMessage(currentSessionId, userMessage)
                
                // Trim history if it exceeds max size (keep recent messages)
                trimConversationHistory()
                
                // Send message to LLM with conversation history and tool status callback
                val result = llmService.sendMessageWithTools(
                    messages = conversationHistory.toList(),
                    onToolExecution = { status ->
                        _toolExecutionStatus.value = status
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
                        _toolExecutionStatus.value = ""
                        _currentToolName.value = null
                        
                        // Update conversation history with the response
                        if (response.isNotBlank()) {
                            val assistantMessage = ChatMessage.assistant(response)
                            conversationHistory.add(assistantMessage)
                            _conversationHistoryFlow.value = conversationHistory.toList()
                            
                            // Save assistant message to database
                            chatRepository.saveMessage(currentSessionId, assistantMessage)
                        }
                        
                        // Speak the LLM response
                        if (response.isNotBlank()) {
                            playFinalSentence(response)
                        }
                        
                        // Refresh sessions list (title may have been updated)
                        loadUserSessions()
                    },
                    onFailure = { error ->
                        _llmResponse.value = "Error: ${error.message}"
                        _toolExecutionStatus.value = ""
                        _currentToolName.value = null
                        // Remove the user message if we got an error
                        if (conversationHistory.isNotEmpty() &&
                            conversationHistory.last().role == "user") {
                            conversationHistory.removeAt(conversationHistory.size - 1)
                            _conversationHistoryFlow.value = conversationHistory.toList()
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
                    _conversationHistoryFlow.value = conversationHistory.toList()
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
        _conversationHistoryFlow.value = conversationHistory.toList()
    }
    
    /**
     * Clear conversation history (start fresh in current session)
     */
    fun clearConversationHistory() {
        viewModelScope.launch {
            _currentSession.value?.let { session ->
                chatRepository.clearSessionMessages(session.id)
            }
            conversationHistory.clear()
            _conversationHistoryFlow.value = emptyList()
            _llmResponse.value = ""
            _toolExecutionStatus.value = ""
            _currentToolName.value = null
        }
    }
    
    /**
     * Get the current conversation history size
     */
    fun getConversationHistorySize(): Int {
        return conversationHistory.size
    }
    
    /**
     * Get the current conversation history
     */
    fun getConversationHistory(): List<ChatMessage> {
        return conversationHistory.toList()
    }
    
    /**
     * Process final sentence with LLM (called automatically or manually)
     */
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
                // Auto-process with LLM if enabled
                if (autoProcessLlm && finalText.isNotBlank()) {
                    processFinalSentenceWithLlm(finalText)
                }
            }
            .launchIn(viewModelScope)
    }
}