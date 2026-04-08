package ee.taltech.sherpa_asr_tts.ui.testing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ee.taltech.sherpa_asr_tts.SharedAsr
import ee.taltech.sherpa_asr_tts.SharedTts
import ee.taltech.sherpa_asr_tts.VadState
import ee.taltech.sherpa_asr_tts.data.models.AsrLogEntry
import ee.taltech.sherpa_asr_tts.data.models.AsrStatus
import ee.taltech.sherpa_asr_tts.data.models.TtsLogEntry
import ee.taltech.sherpa_asr_tts.data.models.TtsStatus
import ee.taltech.sherpa_asr_tts.data.repository.PipelineLogRepository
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
import java.util.UUID

/**
 * ViewModel for testing ASR and TTS independently without LLM
 * Includes comprehensive logging for latency analysis
 */
class AsrTtsTestViewModel(
    private val context: Context,
    private val externalScope: CoroutineScope,
    hasAudioPermission: Boolean = false
) : ViewModel() {
    
    // ASR instance for speech recognition testing
    private val asr: SharedAsr = SharedAsr(
        context = context,
        externalScope = externalScope,
        hasAudioPermission = hasAudioPermission,
        enableVad = true
    )
    
    // TTS instance for text-to-speech testing
    private val tts: SharedTts = SharedTts(context, externalScope)
    
    // Pipeline log repository for structured logging
    private val logRepository: PipelineLogRepository = PipelineLogRepository(context)
    
    // ASR recording state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()
    
    // ASR recognized text (final result)
    private val _recognizedText = MutableStateFlow("")
    val recognizedText: StateFlow<String> = _recognizedText.asStateFlow()
    
    // ASR partial text (while speaking)
    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()
    
    // TTS playing state
    private val _isTtsPlaying = MutableStateFlow(false)
    val isTtsPlaying: StateFlow<Boolean> = _isTtsPlaying.asStateFlow()
    
    // TTS input text
    private val _ttsInputText = MutableStateFlow("")
    val ttsInputText: StateFlow<String> = _ttsInputText.asStateFlow()
    
    // VAD state for visualization
    val vadState: StateFlow<VadState> = asr.vadState
    
    // Audio level for visualization
    val audioLevel: StateFlow<Float> = asr.audioLevel
    
    // Logging state
    private val _isLoggingEnabled = MutableStateFlow(false)
    val isLoggingEnabled: StateFlow<Boolean> = _isLoggingEnabled.asStateFlow()
    
    // Current session ID for logging
    private val _currentSessionId = MutableStateFlow("")
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()
    
    // Test case counter
    private var testCaseCounter = 0
    
    // Log entries for display
    private val _asrLogEntries = MutableStateFlow<List<AsrLogEntry>>(emptyList())
    val asrLogEntries: StateFlow<List<AsrLogEntry>> = _asrLogEntries.asStateFlow()
    
    private val _ttsLogEntries = MutableStateFlow<List<TtsLogEntry>>(emptyList())
    val ttsLogEntries: StateFlow<List<TtsLogEntry>> = _ttsLogEntries.asStateFlow()
    
    init {
        // Disable wake word for testing - we want direct control
        asr.setWakeWordEnabled(false)
        
        // Set up TTS completion callback
        tts.setTtsCompletionCallback {
            _isTtsPlaying.value = false
        }
        
        // Listen for ASR results
        setupAsrListeners()
        
        // Listen for log entries
        setupLogListeners()
        
        // Automatically enable logging for the test screen
        enableLogging()
    }
    
    private fun setupAsrListeners() {
        // Listen for partial text updates
        asr.textFlow()
            .filter { !it.startsWith("final:") }
            .onEach { text ->
                if (_isRecording.value && text != "-") {
                    _partialText.value = text
                }
            }
            .launchIn(viewModelScope)
        
        // Listen for final text
        asr.textFlow()
            .filter { it.startsWith("final: ") }
            .map { it.removePrefix("final: ") }
            .onEach { text ->
                if (_isRecording.value) {
                    _recognizedText.value = text
                    _partialText.value = ""
                }
            }
            .launchIn(viewModelScope)
    }
    
    private fun setupLogListeners() {
        // Listen for ASR log entries
        asr.asrLogEntries
            .onEach { entry ->
                // Add to repository
                logRepository.logAsr(entry)
                // Update UI list
                _asrLogEntries.value = _asrLogEntries.value + entry
            }
            .launchIn(viewModelScope)
        
        // Listen for TTS log entries
        tts.ttsLogEntries
            .onEach { entry ->
                // Add to repository
                logRepository.logTts(entry)
                // Update UI list
                _ttsLogEntries.value = _ttsLogEntries.value + entry
            }
            .launchIn(viewModelScope)
    }
    
    /**
     * Enable logging for ASR and TTS pipelines
     */
    fun enableLogging() {
        val sessionId = logRepository.startNewSession()
        _currentSessionId.value = sessionId
        testCaseCounter = 0
        
        asr.enableLogging(sessionId)
        tts.enableLogging(sessionId)
        
        _isLoggingEnabled.value = true
    }
    
    /**
     * Disable logging
     */
    fun disableLogging() {
        asr.disableLogging()
        tts.disableLogging()
        _isLoggingEnabled.value = false
    }
    
    /**
     * Start a new test case (resets timestamps for fresh measurement)
     */
    fun startNewTestCase(): String {
        testCaseCounter++
        val testCaseId = "test_$testCaseCounter"
        
        asr.startNewLoggingSession(testCaseId)
        tts.startNewLoggingSession(testCaseId)
        
        return testCaseId
    }
    
    /**
     * Start ASR recording
     */
    fun startRecording() {
        _isRecording.value = true
        _partialText.value = ""
        
        // Start new test case if logging is enabled
        if (_isLoggingEnabled.value) {
            startNewTestCase()
        }
        
        // Activate listening mode directly (bypassing wake word)
        asr.activateListening()
    }
    
    /**
     * Stop ASR recording
     */
    fun stopRecording() {
        _isRecording.value = false
        asr.pauseAsr()
        
        // If no final result was received, log as empty/timeout
        if (_isLoggingEnabled.value && _recognizedText.value.isEmpty()) {
            asr.finalizeLogWithError(AsrStatus.EMPTY, "No speech detected")
        }
    }
    
    /**
     * Clear recognized text
     */
    fun clearRecognizedText() {
        _recognizedText.value = ""
        _partialText.value = ""
    }
    
    /**
     * Update TTS input text
     */
    fun updateTtsInputText(text: String) {
        _ttsInputText.value = text
    }
    
    /**
     * Play TTS for the input text
     */
    fun playTts() {
        val text = _ttsInputText.value.trim()
        if (text.isNotEmpty()) {
            _isTtsPlaying.value = true
            
            // Start new test case if logging is enabled
            if (_isLoggingEnabled.value) {
                startNewTestCase()
            }
            
            tts.generateAndPlay(text, speakerId = 0, speed = 1.0f)
        }
    }
    
    /**
     * Play TTS for custom text (e.g., recognized text)
     */
    fun playTtsForText(text: String) {
        if (text.isNotEmpty()) {
            _isTtsPlaying.value = true
            
            // Start new test case if logging is enabled
            if (_isLoggingEnabled.value) {
                startNewTestCase()
            }
            
            tts.generateAndPlay(text.trim(), speakerId = 0, speed = 1.0f)
        }
    }
    
    /**
     * Stop TTS playback
     */
    fun stopTts() {
        tts.stopAndLogInterrupted()
        _isTtsPlaying.value = false
    }
    
    /**
     * Get ASR statistics
     */
    fun getAsrStatistics(): Map<String, Any> {
        return logRepository.getAsrStatistics()
    }
    
    /**
     * Get TTS statistics
     */
    fun getTtsStatistics(): Map<String, Any> {
        return logRepository.getTtsStatistics()
    }
    
    /**
     * Print summary to logcat
     */
    fun printLogSummary() {
        logRepository.printSummary()
    }
    
    /**
     * Export logs to file
     */
    suspend fun exportLogs() {
        logRepository.exportLogsToFile()
        logRepository.exportLogsToJsonl()
    }
    
    /**
     * Clear all log entries
     */
    fun clearLogs() {
        logRepository.clearLogs()
        _asrLogEntries.value = emptyList()
        _ttsLogEntries.value = emptyList()
    }
    
    /**
     * Get the log repository for direct access
     */
    fun getLogRepository(): PipelineLogRepository = logRepository
    
    override fun onCleared() {
        super.onCleared()
        // Clean up resources
        asr.pauseAsr()
        asr.disableLogging()
        tts.clearTtsCompletionCallback()
        tts.disableLogging()
    }
}
