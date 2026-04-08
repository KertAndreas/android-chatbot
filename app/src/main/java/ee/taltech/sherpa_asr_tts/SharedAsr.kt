package ee.taltech.sherpa_asr_tts

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import ee.taltech.sherpa_asr_tts.data.models.AsrLogBuilder
import ee.taltech.sherpa_asr_tts.data.models.AsrLogEntry
import ee.taltech.sherpa_asr_tts.data.models.AsrStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.shareIn
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class AsrListeningState {
    STOPPED,           // ASR is completely stopped, not recording or processing
    WAITING_FOR_WAKE_WORD,
    ACTIVELY_LISTENING,
    FOLLOW_UP_WINDOW,  // 5 second window after response where user can speak without wake word
    PAUSED
}

@SuppressLint("MissingPermission")
class SharedAsr(
    val context: Context,
    externalScope: CoroutineScope,
    private val hasAudioPermission: Boolean = false,
    private val enableVad: Boolean = true  // Enable VAD by default
) {
    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
        // Wake word variations (lowercase for comparison)
        val WAKE_WORDS = listOf("hei robot", "hey robot", "ei robot", "hei roboti")
    }

    private val sampleRateInHz = 16000
    private var audioRecord: AudioRecord? = null
    // Use VOICE_RECOGNITION for better speech capture with external mics
    // It applies less processing than MIC and is optimized for speech
    private val audioSource = MediaRecorder.AudioSource.VOICE_RECOGNITION
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO

    // Note: We don't use AudioFormat.ENCODING_PCM_FLOAT
    // since the AudioRecord.read(float[]) needs API level >= 23
    // but we are targeting API level >= 21
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private lateinit var recognizer: OnlineRecognizer
    private var isPaused: Boolean = false
    private var isManuallyMuted: Boolean = false
    private var isTtsPaused: Boolean = false  // Separate flag for TTS pause (doesn't affect UI state)
    
    // Audio effects for better capture quality
    private var noiseSuppressor: NoiseSuppressor? = null
    private var automaticGainControl: AutomaticGainControl? = null
    
    // Audio preprocessing settings
    private var enableSoftwareAgc: Boolean = true
    private var targetRmsLevel: Float = 0.15f  // Target RMS level for normalization
    private var agcAttackTime: Float = 0.01f   // Fast attack for speech
    private var agcReleaseTime: Float = 0.1f   // Slower release
    private var currentGain: Float = 1.0f
    private val maxGain: Float = 10.0f         // Maximum gain to apply
    private val minGain: Float = 0.5f          // Minimum gain
    
    // Audio level monitoring
    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()
    
    // Voice Activity Detection (using simple energy-based VAD)
    private var simpleVad: SimpleVad? = null
    private var vadEnabled: Boolean = enableVad
    
    // VAD state flow for UI
    private val _vadState = MutableStateFlow(VadState.SILENCE)
    val vadState: StateFlow<VadState> = _vadState.asStateFlow()
    
    // Wake word detection
    private var wakeWordEnabled: Boolean = true
    private val _listeningState = MutableStateFlow(AsrListeningState.STOPPED)
    val listeningState: StateFlow<AsrListeningState> = _listeningState.asStateFlow()
    
    // Follow-up window timing
    private var followUpWindowStartTime: Long = 0
    private val followUpWindowDurationMs: Long = 5000 // 5 seconds
    
    // Performance monitoring for slow hardware
    private val _processingLatency = MutableStateFlow(0L)
    val processingLatency: StateFlow<Long> = _processingLatency.asStateFlow()
    private var lastProcessingTime = AtomicLong(0)
    private var droppedFrames = AtomicLong(0)
    
    // Audio buffer queue for handling slow processing
    private val audioQueue = ConcurrentLinkedQueue<FloatArray>()
    private val maxQueueSize = 10  // Max ~1 second of audio at 100ms chunks
    private val isProcessingBehind = AtomicBoolean(false)
    
    // ASR Logging - timestamp tracking for latency analysis
    private var loggingEnabled: Boolean = false
    private var currentSessionId: String = ""
    private var currentTestCaseId: String? = null
    private var asrLogBuilder: AsrLogBuilder? = null
    
    // ASR log entry flow for external consumers
    private val _asrLogEntries = MutableSharedFlow<AsrLogEntry>(replay = 0)
    val asrLogEntries = _asrLogEntries.asSharedFlow()
    
    // Unique recognizer instance ID for diagnostic logging
    private val recognizerInstanceId: String = UUID.randomUUID().toString().take(8)
    
    /**
     * Per-utterance session state to prevent duplicate log emissions.
     * Each spoken utterance has exactly one session with one lifecycle:
     * recording starts -> speech detected -> partial results -> speech ends -> final result
     * 
     * IMPORTANT: This class stores ALL timestamps and data needed for the ASR log entry.
     * The final log entry is built DIRECTLY from this session object, not from any shared
     * mutable state like AsrLogBuilder. This ensures that when a final result is produced
     * for session X, the emitted log entry contains only data from session X.
     */
    private data class UtteranceSession(
        val utteranceId: String = UUID.randomUUID().toString().take(8),
        val createdAtTs: Long = System.currentTimeMillis(),
        val creationReason: String,
        // Session identification - captured at session creation time
        val sessionId: String,
        val testCaseId: String?,
        // Model info - captured at session creation time
        val asrModelName: String?,
        val sampleRate: Int,
        val vadEnabled: Boolean,
        // Timestamps - all stored directly in this session object
        var audioCaptureStartTs: Long? = null,
        var speechDetectedTs: Long? = null,
        var firstPartialTs: Long? = null,
        var speechEndTs: Long? = null,
        var finalResultTs: Long? = null,
        // Final result data
        var finalTranscript: String? = null,
        var confidenceScore: Float? = null,
        var asrStatus: AsrStatus = AsrStatus.SUCCESS,
        var errorMessage: String? = null,
        // Session lifecycle flags
        var finalLogEmitted: Boolean = false,
        var isActive: Boolean = true
    ) {
        fun toDebugString(): String = "UtteranceSession(id=$utteranceId, sessionId=$sessionId, testCaseId=$testCaseId, " +
            "created=$createdAtTs, reason=$creationReason, " +
            "audioCaptureStart=$audioCaptureStartTs, speechDetected=$speechDetectedTs, " +
            "firstPartial=$firstPartialTs, speechEnd=$speechEndTs, finalResult=$finalResultTs, " +
            "transcript=${finalTranscript?.take(20)}, finalEmitted=$finalLogEmitted, active=$isActive)"
        
        /**
         * Build an AsrLogEntry directly from this session's data.
         * This ensures the log entry is a direct serialization of this exact session,
         * with no fields copied from previous or parallel sessions.
         */
        fun buildLogEntry(): AsrLogEntry {
            return AsrLogEntry(
                sessionId = this.sessionId,
                testCaseId = this.testCaseId,
                audioCaptureStartTs = this.audioCaptureStartTs,
                speechDetectedTs = this.speechDetectedTs,
                firstPartialTs = this.firstPartialTs,
                speechEndTs = this.speechEndTs,
                finalResultTs = this.finalResultTs,
                finalTranscript = this.finalTranscript,
                confidenceScore = this.confidenceScore,
                asrStatus = this.asrStatus,
                errorMessage = this.errorMessage,
                asrModelName = this.asrModelName,
                sampleRate = this.sampleRate,
                vadEnabled = this.vadEnabled
            )
        }
    }
    
    // Current utterance session - null when no active utterance
    @Volatile
    private var currentUtteranceSession: UtteranceSession? = null
    private val utteranceSessionLock = Any()
    
    /**
     * Create a new UtteranceSession with current session info captured at creation time.
     * This ensures all session identification and model info is immutably captured.
     */
    private fun createUtteranceSession(reason: String): UtteranceSession {
        return UtteranceSession(
            creationReason = reason,
            sessionId = currentSessionId,
            testCaseId = currentTestCaseId,
            asrModelName = "streaming-zipformer",
            sampleRate = sampleRateInHz,
            vadEnabled = vadEnabled
        )
    }

    init {
        initModel()
        initVad()
    }
    
    /**
     * Initialize Voice Activity Detection
     * Using ultra-sensitive settings for Temi robot environment with external mic
     */
    private fun initVad() {
        if (vadEnabled) {
            try {
                // Use ultra-sensitive VAD for Temi robot with external mic
                // This preset has very low thresholds to detect quieter speech
                simpleVad = SimpleVad.createUltraSensitive()
                Log.i(TAG, "Simple VAD initialized with ultra-sensitive settings for Temi")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize VAD: ${e.message}", e)
                simpleVad = null
                vadEnabled = false
            }
        }
    }
    
    /**
     * Apply software automatic gain control to normalize audio levels
     * This helps when the mic input is too quiet or varies in volume
     */
    private fun applyAgc(samples: FloatArray): FloatArray {
        if (!enableSoftwareAgc) return samples
        
        // Calculate current RMS level
        var sumSquares = 0.0
        for (sample in samples) {
            sumSquares += sample * sample
        }
        val rms = sqrt(sumSquares / samples.size).toFloat()
        
        // Update audio level for monitoring
        _audioLevel.value = rms
        
        // Skip AGC if signal is too quiet (likely noise)
        if (rms < 0.001f) return samples
        
        // Calculate desired gain
        val desiredGain = targetRmsLevel / rms
        
        // Smooth gain changes to avoid artifacts
        val alpha = if (desiredGain > currentGain) agcAttackTime else agcReleaseTime
        currentGain = currentGain + alpha * (desiredGain - currentGain)
        
        // Clamp gain to reasonable range
        currentGain = max(minGain, min(maxGain, currentGain))
        
        // Apply gain with soft clipping to prevent distortion
        return FloatArray(samples.size) { i ->
            val amplified = samples[i] * currentGain
            // Soft clipping using tanh-like function
            when {
                amplified > 0.9f -> 0.9f + 0.1f * (1f - 1f / (1f + (amplified - 0.9f) * 10f))
                amplified < -0.9f -> -0.9f - 0.1f * (1f - 1f / (1f - (amplified + 0.9f) * 10f))
                else -> amplified
            }
        }
    }
    
    /**
     * Apply a simple noise gate to reduce background noise
     * Samples below threshold are attenuated
     */
    private fun applyNoiseGate(samples: FloatArray, threshold: Float = 0.005f): FloatArray {
        return FloatArray(samples.size) { i ->
            val sample = samples[i]
            if (abs(sample) < threshold) {
                sample * 0.1f  // Attenuate noise
            } else {
                sample
            }
        }
    }
    
    /**
     * Preprocess audio samples for better ASR performance
     */
    private fun preprocessAudio(samples: FloatArray): FloatArray {
        // Apply noise gate first
        val gated = applyNoiseGate(samples)
        // Then apply AGC
        return applyAgc(gated)
    }

    private val _textUpdates = callbackFlow<String>
    {
        if (!hasAudioPermission) {
            Log.e(TAG, "Cannot start ASR: RECORD_AUDIO permission not granted")
            awaitClose { }
            return@callbackFlow
        }
        
        val micOk = initMicrophone()
        if (!micOk) {
            Log.e(TAG, "Failed to initialize microphone")
            awaitClose { }
            return@callbackFlow
        }
        Log.i(TAG, "state: ${audioRecord?.state}")
        audioRecord!!.startRecording()
        
        // ASR Logging: Record audio capture start timestamp at exact moment
        // Store this temporarily - it will be copied to the UtteranceSession when created
        var pendingAudioCaptureStartTs: Long? = null
        if (loggingEnabled) {
            pendingAudioCaptureStartTs = System.currentTimeMillis()
            Log.d(TAG, "ASR_LOG: audio_capture_start_ts recorded: $pendingAudioCaptureStartTs")
        }

        val stream = recognizer.createStream()
        // Use larger interval (200ms) for slow hardware to reduce CPU load
        // This gives more time for processing between audio reads
        val interval = 0.2// 200 ms chunks for slow hardware
        val bufferSize = (interval * sampleRateInHz).toInt() // in samples
        val buffer = ShortArray(bufferSize)

        var prevText: String = ""
        
        // Track VAD-based speech detection for smarter endpoint handling
        var vadSpeechStarted = false
        var vadSilenceFrames = 0
        val vadSilenceThreshold = 8 // ~1.6 seconds of silence at 200ms intervals
        
        // Performance tracking
        var frameCount = 0L
        var totalProcessingTime = 0L

        // Main audio processing loop
        while (true) {
            // Skip processing when ASR is stopped (user hasn't pressed the button)
            if (_listeningState.value == AsrListeningState.STOPPED) {
                // Clear any queued audio to prevent stale data
                audioQueue.clear()
                try {
                    Thread.sleep(100) // Sleep to avoid busy waiting
                } catch (e: InterruptedException) {
                    // Continue loop
                }
                continue
            }
            
            if (isPaused) {
                // Skip processing when paused to prevent feedback loops
                // Only show PAUSED state if manually muted, not during TTS playback
                if (isManuallyMuted) {
                    _listeningState.value = AsrListeningState.PAUSED
                }
                // During TTS pause, keep the current state (WAITING_FOR_WAKE_WORD)
                // Clear any queued audio to prevent stale data
                audioQueue.clear()
                try {
                    Thread.sleep(50) // Sleep briefly to avoid busy waiting
                } catch (e: InterruptedException) {
                    // Continue loop
                }
                continue
            }

            val frameStartTime = System.currentTimeMillis()
            
            val ret = audioRecord?.read(buffer, 0, buffer.size)
            // Check if recording is active and we have data
            if (ret != null && ret > 0) {
                // Convert to float and apply lightweight preprocessing
                // Skip heavy preprocessing if we're falling behind
                val rawSamples = FloatArray(ret) { buffer[it] / 32768.0f }
                val samples = if (isProcessingBehind.get()) {
                    // Skip preprocessing when behind to catch up
                    rawSamples
                } else {
                    preprocessAudio(rawSamples)
                }
                
                // Process through VAD if enabled
                var shouldProcessAsr = true
                var vadDetectedSpeech = false
                
                if (vadEnabled && simpleVad != null) {
                    // Use preprocessed samples for VAD too
                    val vadResult = simpleVad!!.processAudio(samples)
                    _vadState.value = vadResult.state
                    vadDetectedSpeech = vadResult.isSpeechDetected
                    
                    when (vadResult.state) {
                        VadState.SILENCE -> {
                            // In wake word mode, we still need to process to detect wake word
                            // but we can be more aggressive about resetting
                            if (_listeningState.value == AsrListeningState.WAITING_FOR_WAKE_WORD) {
                                // Only process if we recently had speech (to catch trailing words)
                                if (!vadSpeechStarted) {
                                    shouldProcessAsr = false
                                } else {
                                    vadSilenceFrames++
                                    if (vadSilenceFrames > vadSilenceThreshold) {
                                        vadSpeechStarted = false
                                        vadSilenceFrames = 0
                                    }
                                }
                            }
                        }
                        VadState.SPEECH_START -> {
                            vadSpeechStarted = true
                            vadSilenceFrames = 0
                            Log.d(TAG, "VAD: Speech started")
                            // ASR Logging: Create new utterance session and record speech detected timestamp
                            // All timestamps are stored directly in the UtteranceSession, not in AsrLogBuilder
                            if (loggingEnabled) {
                                synchronized(utteranceSessionLock) {
                                    // Only create a new session if there's no active session or the previous one has emitted its final log
                                    val session = currentUtteranceSession
                                    if (session == null || session.finalLogEmitted || !session.isActive) {
                                        // Create new utterance session with all session info captured at creation time
                                        val newSession = createUtteranceSession("VAD_SPEECH_START")
                                        newSession.audioCaptureStartTs = pendingAudioCaptureStartTs
                                        newSession.speechDetectedTs = System.currentTimeMillis()
                                        currentUtteranceSession = newSession
                                        Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "New utterance session created: ${newSession.utteranceId}, sessionId=${newSession.sessionId}, " +
                                            "reason=VAD_SPEECH_START, audioCaptureStartTs=${newSession.audioCaptureStartTs}, " +
                                            "speechDetectedTs=${newSession.speechDetectedTs}")
                                    } else if (session.speechDetectedTs == null) {
                                        // Session exists but speech not yet detected (shouldn't happen normally)
                                        session.speechDetectedTs = System.currentTimeMillis()
                                        Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Speech detected for existing session: ${session.utteranceId}, " +
                                            "speechDetectedTs=${session.speechDetectedTs}")
                                    } else {
                                        Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Ignoring duplicate SPEECH_START for session: ${session.utteranceId}")
                                    }
                                }
                            }
                        }
                        VadState.SPEECH -> {
                            vadSpeechStarted = true
                            vadSilenceFrames = 0
                        }
                        VadState.SPEECH_END -> {
                            Log.d(TAG, "VAD: Speech ended")
                            // ASR Logging: Record speech end timestamp directly in current session
                            if (loggingEnabled) {
                                synchronized(utteranceSessionLock) {
                                    val session = currentUtteranceSession
                                    if (session != null && session.isActive && session.speechEndTs == null) {
                                        session.speechEndTs = System.currentTimeMillis()
                                        Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Speech end recorded for session: ${session.utteranceId}, " +
                                            "speechEndTs=${session.speechEndTs}")
                                    } else if (session == null) {
                                        Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "SPEECH_END received but no active session")
                                    } else {
                                        Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Ignoring duplicate SPEECH_END for session: ${session.utteranceId}")
                                    }
                                }
                            }
                            // Don't immediately stop - let ASR finish processing
                        }
                    }
                }
                
                // Skip ASR processing if VAD says no speech (and we're in wake word mode)
                if (!shouldProcessAsr) {
                    // Track frame processing time even when skipping
                    val frameEndTime = System.currentTimeMillis()
                    val frameTime = frameEndTime - frameStartTime
                    _processingLatency.value = frameTime
                    continue
                }
                
                // Feed audio to ASR
                stream.acceptWaveform(samples, sampleRate = sampleRateInHz)
                
                // Decode with timing - limit decode iterations on slow hardware
                val decodeStartTime = System.currentTimeMillis()
                var decodeIterations = 0
                val maxDecodeIterations = 5  // Limit iterations to prevent blocking
                
                while (recognizer.isReady(stream) && decodeIterations < maxDecodeIterations) {
                    recognizer.decode(stream)
                    decodeIterations++
                }
                
                val decodeTime = System.currentTimeMillis() - decodeStartTime
                
                // Track if we're falling behind (decode takes longer than audio chunk)
                val expectedFrameTime = (interval * 1000).toLong()  // in ms
                if (decodeTime > expectedFrameTime) {
                    isProcessingBehind.set(true)
                    droppedFrames.incrementAndGet()
                    if (droppedFrames.get() % 10 == 0L) {
                        Log.w(TAG, "ASR falling behind: decode took ${decodeTime}ms for ${expectedFrameTime}ms of audio. Dropped frames: ${droppedFrames.get()}")
                    }
                } else {
                    isProcessingBehind.set(false)
                    Log.d(TAG, "ASR decode time: ${decodeTime}ms for ${expectedFrameTime}ms of audio (on time)")
                }
                
                val isEndpoint = recognizer.isEndpoint(stream)
                var text = recognizer.getResult(stream).text.trim()

                // For streaming performer, we need to manually add some
                // paddings so that it has enough right context to
                // recognize the last word of this segment
                // Skip this on slow hardware to reduce latency
                if (isEndpoint && !isProcessingBehind.get() &&
                    recognizer.config.modelConfig.paraformer.encoder.isNotBlank()) {
                    val tailPaddings = FloatArray((0.8 * sampleRateInHz).toInt())
                    stream.acceptWaveform(tailPaddings, sampleRate = sampleRateInHz)
                    while (recognizer.isReady(stream)) {
                        recognizer.decode(stream)
                    }
                    text = recognizer.getResult(stream).text.trim()
                }
                
                // Update performance metrics
                frameCount++
                totalProcessingTime += decodeTime
                if (frameCount % 50 == 0L) {
                    val avgTime = totalProcessingTime / frameCount
                    Log.d(TAG, "ASR performance: avg decode time ${avgTime}ms, dropped frames: ${droppedFrames.get()}")
                }

                // Check for wake word if in wake word mode
                if (wakeWordEnabled && _listeningState.value == AsrListeningState.WAITING_FOR_WAKE_WORD) {
                    if (text.isNotBlank() && containsWakeWord(text)) {
                        Log.i(TAG, "Wake word detected: $text")
                        _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
                        trySend("wake_word_detected")
                        // Reset the stream to start fresh for actual command
                        recognizer.reset(stream)
                        simpleVad?.reset()
                        vadSpeechStarted = false
                        prevText = ""
                        continue
                    }
                    // In wake word mode, reset on endpoint to clear buffer
                    // Use VAD to make smarter reset decisions
                    if (isEndpoint || (_vadState.value == VadState.SPEECH_END && !vadDetectedSpeech)) {
                        recognizer.reset(stream)
                        prevText = ""
                    }
                    continue
                }
                
                // Follow-up window mode - user can speak without wake word for 5 seconds
                if (_listeningState.value == AsrListeningState.FOLLOW_UP_WINDOW) {
                    // Check if follow-up window has expired
                    val elapsedTime = System.currentTimeMillis() - followUpWindowStartTime
                    if (elapsedTime > followUpWindowDurationMs) {
                        Log.i(TAG, "Follow-up window expired, returning to STOPPED state")
                        _listeningState.value = AsrListeningState.STOPPED
                        recognizer.reset(stream)
                        simpleVad?.reset()
                        vadSpeechStarted = false
                        prevText = ""
                        continue
                    }
                    
                    // Use VAD to detect speech start in follow-up window
                    if (vadEnabled && _vadState.value == VadState.SPEECH_START) {
                        Log.i(TAG, "VAD detected speech in follow-up window")
                        _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
                    }
                    
                    // User started speaking within the window
                    if (text.isNotBlank() && text != prevText) {
                        Log.e(TAG, "text (follow-up): $text")
                        // Switch to active listening once speech detected
                        _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
                        prevText = text
                        trySend(text)
                    }
                    
                    // Reset on endpoint during follow-up window if no speech
                    if (isEndpoint && prevText.isBlank()) {
                        recognizer.reset(stream)
                    }
                    continue
                }

                // Active listening mode - process speech normally
                if (_listeningState.value == AsrListeningState.ACTIVELY_LISTENING) {
                    if (text.isNotBlank() && text != prevText) {
                        Log.e(TAG, "text: $text")
                        // ASR Logging: Record first partial timestamp (only first occurrence)
                        // IMPORTANT: If we get a partial result before VAD detected speech,
                        // we need to create a session and record speechDetectedTs first to ensure
                        // proper timestamp ordering (speechDetectedTs <= firstPartialTs)
                        // All timestamps are stored directly in the UtteranceSession, not in AsrLogBuilder
                        if (loggingEnabled) {
                            synchronized(utteranceSessionLock) {
                                var session = currentUtteranceSession
                                val now = System.currentTimeMillis()
                                
                                // If no session exists or previous session already emitted final log,
                                // create a new session (ASR detected speech before VAD)
                                if (session == null || session.finalLogEmitted || !session.isActive) {
                                    session = createUtteranceSession("ASR_FIRST_PARTIAL")
                                    // Copy pending audio capture start timestamp
                                    session.audioCaptureStartTs = pendingAudioCaptureStartTs
                                    // Record speechDetectedTs as now since ASR detected speech
                                    session.speechDetectedTs = now
                                    currentUtteranceSession = session
                                    Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                        "New utterance session created from ASR partial: ${session.utteranceId}, " +
                                        "sessionId=${session.sessionId}, reason=ASR_FIRST_PARTIAL, " +
                                        "audioCaptureStartTs=${session.audioCaptureStartTs}, speechDetectedTs=$now")
                                }
                                
                                // Now record first partial if not already recorded
                                if (session.firstPartialTs == null) {
                                    session.firstPartialTs = now
                                    Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                        "First partial recorded for session: ${session.utteranceId}, " +
                                        "firstPartialTs=$now, speechDetectedTs=${session.speechDetectedTs}")
                                }
                            }
                        }
                        prevText = text
                        trySend(text)
                    }

                    // Use VAD-enhanced endpoint detection
                    // End speech when either:
                    // 1. ASR endpoint is detected, OR
                    // 2. VAD detects speech end and we have accumulated text
                    val vadBasedEndpoint = vadEnabled && 
                        _vadState.value == VadState.SPEECH_END && 
                        prevText.isNotBlank()
                    
                    if (isEndpoint || vadBasedEndpoint) {
                        val endpointSource = if (isEndpoint && vadBasedEndpoint) "ASR+VAD" 
                            else if (isEndpoint) "ASR_ENDPOINT" 
                            else "VAD_SPEECH_END"
                        
                        if (prevText.isNotBlank()) {
                            Log.e(TAG, "final: $text (source: $endpointSource)")
                            // ASR Logging: Record final result timestamp and emit log entry
                            // CRITICAL: Build the log entry DIRECTLY from the UtteranceSession object,
                            // not from AsrLogBuilder. This ensures the emitted log entry is a direct
                            // serialization of this exact session with no fields from other sessions.
                            if (loggingEnabled) {
                                synchronized(utteranceSessionLock) {
                                    val session = currentUtteranceSession
                                    if (session != null && session.isActive && !session.finalLogEmitted) {
                                        // Mark as emitted FIRST to prevent any race conditions
                                        session.finalLogEmitted = true
                                        session.isActive = false
                                        
                                        // Record final result data directly in the session
                                        session.finalResultTs = System.currentTimeMillis()
                                        session.finalTranscript = text
                                        
                                        // Build log entry DIRECTLY from this session object
                                        val logEntry = session.buildLogEntry()
                                        
                                        Log.i(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Final result for session: ${session.utteranceId}, sessionId=${session.sessionId}, source=$endpointSource")
                                        Log.i(TAG, "ASR_LOG: Session summary: ${session.toDebugString()}")
                                        
                                        // VALIDATION: Verify the log entry matches the session
                                        // This ensures no fields were mixed from other sessions
                                        if (logEntry.sessionId != session.sessionId) {
                                            Log.e(TAG, "ASR_LOG: VALIDATION FAILED - sessionId mismatch! " +
                                                "logEntry.sessionId=${logEntry.sessionId}, session.sessionId=${session.sessionId}. " +
                                                "Skipping log entry emission.")
                                        } else if (logEntry.speechDetectedTs != session.speechDetectedTs ||
                                                   logEntry.firstPartialTs != session.firstPartialTs ||
                                                   logEntry.speechEndTs != session.speechEndTs ||
                                                   logEntry.finalResultTs != session.finalResultTs) {
                                            Log.e(TAG, "ASR_LOG: VALIDATION FAILED - timestamp mismatch! " +
                                                "logEntry timestamps: speechDetected=${logEntry.speechDetectedTs}, " +
                                                "firstPartial=${logEntry.firstPartialTs}, speechEnd=${logEntry.speechEndTs}, " +
                                                "finalResult=${logEntry.finalResultTs}. " +
                                                "session timestamps: speechDetected=${session.speechDetectedTs}, " +
                                                "firstPartial=${session.firstPartialTs}, speechEnd=${session.speechEndTs}, " +
                                                "finalResult=${session.finalResultTs}. Skipping log entry emission.")
                                        } else {
                                            Log.i(TAG, "ASR_LOG_ENTRY: ${logEntry.toJson()}")
                                            
                                            // Emit the log entry via flow
                                            try {
                                                _asrLogEntries.tryEmit(logEntry)
                                            } catch (e: Exception) {
                                                Log.e(TAG, "Failed to emit ASR log entry: ${e.message}")
                                            }
                                        }
                                    } else if (session == null) {
                                        Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Final callback received but no active session, source=$endpointSource")
                                    } else if (session.finalLogEmitted) {
                                        Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "DUPLICATE final callback ignored for session: ${session.utteranceId}, source=$endpointSource")
                                    } else if (!session.isActive) {
                                        Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId][thread=${Thread.currentThread().id}] " +
                                            "Final callback for inactive session: ${session.utteranceId}, source=$endpointSource")
                                    }
                                }
                            }
                            trySend("final: $text")
                            // After sending final, the ViewModel will start follow-up window after TTS
                        }
                        
                        // Reset recognizer and VAD AFTER logging to ensure we don't lose state
                        recognizer.reset(stream)
                        // Note: VAD reset is handled carefully - don't create new session here
                        simpleVad?.reset()
                        vadSpeechStarted = false
                        prevText = ""
                    }
                }
            }
        }


        // runs when flow has no more subscribers
        awaitClose {
            releaseAudioEffects()
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        }
    }.shareIn(
        externalScope,
        replay = 0,
        started = SharingStarted.WhileSubscribed(5000)
    )

    fun textFlow(): Flow<String> {
        return _textUpdates
    }

    fun pauseAsr() {
        // Only pause if not manually muted - this is for TTS playback pause
        if (!isManuallyMuted) {
            isTtsPaused = true
            isPaused = true
            Log.i(TAG, "ASR paused for TTS")
        }
    }

    fun resumeAsr() {
        // Only resume if not manually muted
        if (!isManuallyMuted) {
            Thread.sleep(200)
            isTtsPaused = false
            isPaused = false
            // Reset VAD state when resuming
            simpleVad?.reset()
            // After TTS finishes, go to STOPPED state - user must explicitly activate
            _listeningState.value = AsrListeningState.STOPPED
            Log.i(TAG, "ASR resumed after TTS - in STOPPED state, waiting for user to activate")
        }
    }
    
    fun startFollowUpWindow() {
        followUpWindowStartTime = System.currentTimeMillis()
        _listeningState.value = AsrListeningState.FOLLOW_UP_WINDOW
        Log.i(TAG, "Follow-up window started (5 seconds)")
    }
    
    /**
     * Manually activate listening mode (same as wake word detection)
     * This allows users to tap the microphone to start listening
     * without saying the wake word
     */
    fun activateListening() {
        if (!isManuallyMuted && !isPaused) {
            _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
            simpleVad?.reset()
            Log.i(TAG, "Listening manually activated via tap")
        }
    }
    
    /**
     * Stop listening and return to STOPPED state
     * This completely stops ASR processing until user explicitly activates it again
     */
    fun stopListening() {
        _listeningState.value = AsrListeningState.STOPPED
        simpleVad?.reset()
        audioQueue.clear()
        Log.i(TAG, "ASR stopped - waiting for user to activate")
    }
    
    /**
     * Check if ASR is currently stopped (not listening at all)
     */
    fun isAsrStopped(): Boolean {
        return _listeningState.value == AsrListeningState.STOPPED
    }

    fun isAsrPaused(): Boolean {
        return isPaused
    }
    
    fun manualMuteAsr() {
        isManuallyMuted = true
        isPaused = true
        _listeningState.value = AsrListeningState.PAUSED
        // Stop audio recording to save battery and prevent audio capture
        audioRecord?.stop()
        Log.i(TAG, "ASR manually muted")
    }
    
    fun manualUnmuteAsr() {
        isManuallyMuted = false
        // Restart audio recording
        audioRecord?.startRecording()
        // Add a small delay before unpausing to ensure recording is ready
        Thread.sleep(100)
        isPaused = false
        // Reset VAD state
        simpleVad?.reset()
        // Go to STOPPED state - user must explicitly activate listening
        _listeningState.value = AsrListeningState.STOPPED
        Log.i(TAG, "ASR manually unmuted - in STOPPED state, waiting for user to activate")
    }
    
    fun isAsrManuallyMuted(): Boolean {
        return isManuallyMuted
    }
    
    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        // Don't change listening state - user must explicitly activate
        // This just changes the behavior when listening is activated
        Log.i(TAG, "Wake word mode: $enabled")
    }
    
    fun isWakeWordEnabled(): Boolean {
        return wakeWordEnabled
    }
    
    fun getListeningState(): AsrListeningState {
        return _listeningState.value
    }
    
    /**
     * Enable or disable VAD
     */
    fun setVadEnabled(enabled: Boolean) {
        vadEnabled = enabled
        if (enabled && simpleVad == null) {
            initVad()
        }
        Log.i(TAG, "VAD enabled: $enabled")
    }
    
    /**
     * Check if VAD is enabled
     */
    fun isVadEnabled(): Boolean {
        return vadEnabled && simpleVad != null
    }
    
    /**
     * Get current VAD state
     */
    fun getVadState(): VadState {
        return _vadState.value
    }
    
    /**
     * Set VAD sensitivity preset
     * @param preset One of "default", "sensitive", "ultra_sensitive", or "strict"
     */
    fun setVadPreset(preset: String) {
        simpleVad = when (preset) {
            "sensitive" -> SimpleVad.createSensitive()
            "ultra_sensitive", "temi" -> SimpleVad.createUltraSensitive()
            "strict" -> SimpleVad.createStrict()
            else -> SimpleVad.createDefault()
        }
        Log.i(TAG, "VAD preset changed to: $preset")
    }
    
    /**
     * Get current audio level (RMS) for debugging/monitoring
     */
    fun getAudioLevel(): Float = _audioLevel.value
    
    /**
     * Enable or disable software AGC
     */
    fun setSoftwareAgcEnabled(enabled: Boolean) {
        enableSoftwareAgc = enabled
        Log.i(TAG, "Software AGC enabled: $enabled")
    }
    
    /**
     * Get performance statistics for debugging
     */
    fun getPerformanceStats(): Map<String, Any> {
        return mapOf(
            "processingLatencyMs" to _processingLatency.value,
            "droppedFrames" to droppedFrames.get(),
            "isProcessingBehind" to isProcessingBehind.get(),
            "audioLevel" to _audioLevel.value
        )
    }
    
    /**
     * Reset performance counters
     */
    fun resetPerformanceStats() {
        droppedFrames.set(0)
        isProcessingBehind.set(false)
    }
    
    /**
     * Set target RMS level for AGC
     * Higher values = louder normalized output
     */
    fun setAgcTargetLevel(level: Float) {
        targetRmsLevel = level.coerceIn(0.05f, 0.5f)
        Log.i(TAG, "AGC target level set to: $targetRmsLevel")
    }
    
    private fun containsWakeWord(text: String): Boolean {
        val lowerText = text.lowercase()
        return WAKE_WORDS.any { wakeWord ->
            lowerText.contains(wakeWord)
        }
    }

    private fun initModel() {
        // Use greedy_search for faster decoding on slow hardware like Temi
        // greedy_search is ~2x faster than modified_beam_search with minimal accuracy loss
        var config = OnlineRecognizerConfig(
            featConfig = FeatureConfig.getFeatureConfig(
                sampleRate = sampleRateInHz,
                featureDim = 80
            ),
            modelConfig = OnlineModelConfig.getModelConfig(0)!!,
            // lmConfig = getOnlineLMConfig(type = type),
            endpointConfig = EndpointConfig.getEndpointConfig(),
            enableEndpoint = true,
            // greedy_search is faster than modified_beam_search
            // Use this for slow hardware to reduce CPU load
            decodingMethod = "greedy_search",
            // Reduce max active paths for beam search (if used)
            maxActivePaths = 2,
        )

        recognizer = OnlineRecognizer(
            assetManager = this.context.assets,
            config = config,
        )
    }


    @SuppressLint("MissingPermission")
    private fun initMicrophone(): Boolean {
        if (!hasAudioPermission) {
            Log.e(TAG, "Cannot initialize microphone: RECORD_AUDIO permission not granted")
            return false
        }
        
        val numBytes = AudioRecord.getMinBufferSize(sampleRateInHz, channelConfig, audioFormat)
        if (numBytes == AudioRecord.ERROR || numBytes == AudioRecord.ERROR_BAD_VALUE) {
            Log.e(TAG, "Failed to get minimum buffer size: $numBytes")
            return false
        }

        // Use a larger buffer (4x minimum) to prevent audio dropouts on slower hardware
        // This is especially important for Temi robot with limited processing power
        val bufferSize = numBytes * 4
        
        audioRecord = AudioRecord(
            audioSource,
            sampleRateInHz,
            channelConfig,
            audioFormat,
            bufferSize
        )
        
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize, state: ${audioRecord?.state}")
            audioRecord?.release()
            audioRecord = null
            return false
        }
        
        // Try to enable hardware audio effects for better quality
        initAudioEffects()
        
        Log.i(TAG, "Microphone initialized with buffer size: $bufferSize bytes")
        return true
    }
    
    /**
     * Initialize hardware audio effects (noise suppression and AGC)
     * These are optional and may not be available on all devices
     */
    private fun initAudioEffects() {
        val audioSessionId = audioRecord?.audioSessionId ?: return
        
        // Try to enable hardware noise suppression
        if (NoiseSuppressor.isAvailable()) {
            try {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)
                noiseSuppressor?.enabled = true
                Log.i(TAG, "Hardware NoiseSuppressor enabled")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to enable NoiseSuppressor: ${e.message}")
                noiseSuppressor = null
            }
        } else {
            Log.i(TAG, "Hardware NoiseSuppressor not available")
        }
        
        // Try to enable hardware automatic gain control
        if (AutomaticGainControl.isAvailable()) {
            try {
                automaticGainControl = AutomaticGainControl.create(audioSessionId)
                automaticGainControl?.enabled = true
                // If hardware AGC is available, we can reduce software AGC intensity
                enableSoftwareAgc = true  // Keep software AGC as backup/supplement
                Log.i(TAG, "Hardware AutomaticGainControl enabled")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to enable AutomaticGainControl: ${e.message}")
                automaticGainControl = null
            }
        } else {
            Log.i(TAG, "Hardware AutomaticGainControl not available, using software AGC")
        }
    }
    
    /**
     * Release audio effects when done
     */
    private fun releaseAudioEffects() {
        noiseSuppressor?.release()
        noiseSuppressor = null
        automaticGainControl?.release()
        automaticGainControl = null
    }
    
    // ==================== ASR Logging Methods ====================
    
    /**
     * Enable ASR logging for latency analysis
     * @param sessionId Unique session identifier
     * @param testCaseId Optional test case identifier
     */
    fun enableLogging(sessionId: String, testCaseId: String? = null) {
        currentSessionId = sessionId
        currentTestCaseId = testCaseId
        asrLogBuilder = AsrLogBuilder(sessionId, testCaseId)
        asrLogBuilder!!.setModelInfo(
            modelName = "streaming-zipformer",
            rate = sampleRateInHz,
            vad = vadEnabled
        )
        loggingEnabled = true
        resetLoggingState()
        Log.i(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] Logging enabled for session: $sessionId, testCase: $testCaseId")
    }
    
    /**
     * Disable ASR logging
     */
    fun disableLogging() {
        loggingEnabled = false
        asrLogBuilder = null
        resetLoggingState()
        Log.i(TAG, "ASR logging disabled")
    }
    
    /**
     * Check if logging is enabled
     */
    fun isLoggingEnabled(): Boolean = loggingEnabled
    
    /**
     * Start a new logging session (resets the log builder)
     * Call this before each test case to get fresh timestamps.
     * This clears any existing utterance session and prepares for a new test case.
     * Note: A new utterance session will be created on-demand when speech is detected.
     */
    fun startNewLoggingSession(testCaseId: String? = null) {
        if (loggingEnabled) {
            // First, clear any existing utterance session
            resetLoggingState()
            
            currentTestCaseId = testCaseId
            asrLogBuilder = AsrLogBuilder(currentSessionId, testCaseId)
            asrLogBuilder!!.setModelInfo(
                modelName = "streaming-zipformer",
                rate = sampleRateInHz,
                vad = vadEnabled
            )
            Log.i(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] New logging session started for testCase: $testCaseId")
        }
    }
    
    /**
     * Reset logging state flags for a new utterance.
     * This clears the current utterance session to prepare for a new one.
     * Note: This does NOT create a new session - sessions are created on-demand
     * when speech is detected (either by VAD or ASR).
     */
    private fun resetLoggingState() {
        synchronized(utteranceSessionLock) {
            val oldSession = currentUtteranceSession
            if (oldSession != null) {
                Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] Clearing utterance session: ${oldSession.utteranceId}")
            }
            currentUtteranceSession = null
        }
    }
    
    /**
     * Manually record audio capture start (for external control)
     * Use this when you want to control exactly when the timestamp is recorded.
     * Note: This records the timestamp in the current utterance session if one exists,
     * or creates a new session if needed.
     */
    fun recordAudioCaptureStartManually() {
        if (loggingEnabled) {
            synchronized(utteranceSessionLock) {
                val session = currentUtteranceSession
                if (session != null && session.audioCaptureStartTs == null) {
                    session.audioCaptureStartTs = System.currentTimeMillis()
                    Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] audio_capture_start_ts recorded manually " +
                        "for session: ${session.utteranceId}, ts=${session.audioCaptureStartTs}")
                } else if (session == null) {
                    Log.d(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] audio_capture_start_ts requested but no session yet")
                }
            }
        }
    }
    
    /**
     * Manually finalize the log entry with an error status
     * Use this when ASR fails or times out.
     * IMPORTANT: Builds the log entry directly from the UtteranceSession, not from AsrLogBuilder.
     */
    fun finalizeLogWithError(status: AsrStatus, errorMessage: String? = null) {
        if (loggingEnabled) {
            synchronized(utteranceSessionLock) {
                val session = currentUtteranceSession
                // Only emit if we have an active session that hasn't already emitted
                if (session != null && !session.finalLogEmitted) {
                    session.finalLogEmitted = true
                    session.isActive = false
                    
                    // Record error status directly in the session
                    session.asrStatus = status
                    session.errorMessage = errorMessage
                    session.finalResultTs = System.currentTimeMillis()
                    
                    // Build log entry DIRECTLY from this session object
                    val logEntry = session.buildLogEntry()
                    
                    Log.i(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] Finalizing session ${session.utteranceId} " +
                        "with error status: $status, sessionId=${session.sessionId}")
                    Log.i(TAG, "ASR_LOG: Session summary: ${session.toDebugString()}")
                    Log.i(TAG, "ASR_LOG_ENTRY: ${logEntry.toJson()}")
                    try {
                        _asrLogEntries.tryEmit(logEntry)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to emit ASR log entry: ${e.message}")
                    }
                } else if (session == null) {
                    Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] finalizeLogWithError called but no active session")
                } else {
                    Log.w(TAG, "ASR_LOG: [recognizer=$recognizerInstanceId] finalizeLogWithError called but session ${session.utteranceId} already emitted")
                }
            }
            resetLoggingState()
        }
    }
    
    /**
     * Get the current utterance session ID for diagnostic purposes
     */
    fun getCurrentUtteranceId(): String? {
        synchronized(utteranceSessionLock) {
            return currentUtteranceSession?.utteranceId
        }
    }
    
    /**
     * Get diagnostic info about the current ASR state
     */
    fun getDiagnosticInfo(): Map<String, Any?> {
        synchronized(utteranceSessionLock) {
            val session = currentUtteranceSession
            return mapOf(
                "recognizerInstanceId" to recognizerInstanceId,
                "loggingEnabled" to loggingEnabled,
                "currentSessionId" to currentSessionId,
                "currentTestCaseId" to currentTestCaseId,
                "utteranceSession" to session?.toDebugString(),
                "utteranceId" to session?.utteranceId,
                "finalLogEmitted" to session?.finalLogEmitted,
                "sessionActive" to session?.isActive
            )
        }
    }
    
    /**
     * Get the current session ID
     */
    fun getCurrentSessionId(): String = currentSessionId
    
    /**
     * Get the current test case ID
     */
    fun getCurrentTestCaseId(): String? = currentTestCaseId
}
