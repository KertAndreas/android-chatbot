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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class AsrListeningState {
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
    private val _listeningState = MutableStateFlow(AsrListeningState.WAITING_FOR_WAKE_WORD)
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
                        }
                        VadState.SPEECH -> {
                            vadSpeechStarted = true
                            vadSilenceFrames = 0
                        }
                        VadState.SPEECH_END -> {
                            Log.d(TAG, "VAD: Speech ended")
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
                        Log.i(TAG, "Follow-up window expired, returning to wake word mode")
                        _listeningState.value = AsrListeningState.WAITING_FOR_WAKE_WORD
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
                        recognizer.reset(stream)
                        simpleVad?.reset()
                        vadSpeechStarted = false
                        if (prevText.isNotBlank()) {
                            Log.e(TAG, "final: $text (vadEndpoint: $vadBasedEndpoint)")
                            trySend("final: $text")
                            // After sending final, the ViewModel will start follow-up window after TTS
                        }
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
            // After TTS finishes, start follow-up window
            if (wakeWordEnabled) {
                startFollowUpWindow()
            } else {
                _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
            }
            Log.i(TAG, "ASR resumed after TTS, starting follow-up window")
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
        // Restore the appropriate state
        if (wakeWordEnabled) {
            _listeningState.value = AsrListeningState.WAITING_FOR_WAKE_WORD
        } else {
            _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
        }
        Log.i(TAG, "ASR manually unmuted")
    }
    
    fun isAsrManuallyMuted(): Boolean {
        return isManuallyMuted
    }
    
    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        if (enabled) {
            _listeningState.value = AsrListeningState.WAITING_FOR_WAKE_WORD
        } else {
            _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
        }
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
}
