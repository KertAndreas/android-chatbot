package ee.taltech.sherpa_asr_tts

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Voice Activity Detection state
 */
enum class VadState {
    SILENCE,        // No speech detected
    SPEECH_START,   // Speech just started
    SPEECH,         // Speech is ongoing
    SPEECH_END      // Speech just ended
}

/**
 * Simple energy-based Voice Activity Detector
 * 
 * This is a pure Kotlin implementation that doesn't require JNI.
 * It uses energy thresholding and zero-crossing rate for speech detection.
 * 
 * While not as accurate as neural network-based VAD (like Silero),
 * it provides a good baseline for voice activity detection.
 */
class SimpleVad(
    private val sampleRate: Int = 16000,
    private val energyThreshold: Float = 0.01f,      // RMS energy threshold
    private val zeroCrossingThreshold: Float = 0.1f, // Zero crossing rate threshold
    private val speechStartFrames: Int = 3,          // Frames of speech to trigger start
    private val speechEndFrames: Int = 8,           // Frames of silence to trigger end
    private val adaptiveThreshold: Boolean = true    // Adapt threshold to noise floor
) {
    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
        
        // Preset configurations
        fun createDefault(): SimpleVad = SimpleVad(
            energyThreshold = 0.01f,
            zeroCrossingThreshold = 0.1f,
            speechStartFrames = 3,
            speechEndFrames = 15
        )
        
        fun createSensitive(): SimpleVad = SimpleVad(
            energyThreshold = 0.003f,      // Lower threshold for quieter speech
            zeroCrossingThreshold = 0.12f, // Higher ZCR threshold (speech can have higher ZCR)
            speechStartFrames = 2,
            speechEndFrames = 8            // Faster end detection
        )
        
        fun createStrict(): SimpleVad = SimpleVad(
            energyThreshold = 0.02f,
            zeroCrossingThreshold = 0.15f,
            speechStartFrames = 4,
            speechEndFrames = 20
        )
        
        /**
         * Ultra-sensitive preset for challenging environments like Temi robot
         * with external microphones that may have lower gain
         */
        fun createUltraSensitive(): SimpleVad = SimpleVad(
            energyThreshold = 0.002f,      // Very low threshold
            zeroCrossingThreshold = 0.15f, // More permissive ZCR
            speechStartFrames = 1,         // Trigger on first speech frame
            speechEndFrames = 12,          // Moderate end delay
            adaptiveThreshold = true       // Enable adaptive threshold
        )
    }
    
    // VAD state tracking
    private val _vadState = MutableStateFlow(VadState.SILENCE)
    val vadState: StateFlow<VadState> = _vadState.asStateFlow()
    
    // Internal state
    private var consecutiveSpeechFrames = 0
    private var consecutiveSilenceFrames = 0
    private var isSpeaking = false
    
    // Adaptive threshold tracking
    private var noiseFloorEnergy = 0.001f
    private var noiseFloorSamples = 0
    private val noiseFloorMaxSamples = 50  // ~5 seconds at 100ms frames
    private var adaptedThreshold = energyThreshold
    
    // Speech buffer for accumulating speech samples
    private val speechBuffer = mutableListOf<Float>()
    
    /**
     * Process audio samples and detect voice activity
     * 
     * @param samples Audio samples as float array (normalized to [-1, 1])
     * @return VadResult containing the current state and detection info
     */
    fun processAudio(samples: FloatArray): SimpleVadResult {
        // Calculate frame features
        val energy = calculateRmsEnergy(samples)
        val zeroCrossingRate = calculateZeroCrossingRate(samples)
        
        // Update adaptive threshold based on noise floor
        if (adaptiveThreshold && !isSpeaking) {
            updateNoiseFloor(energy)
        }
        
        // Determine if this frame contains speech
        val currentThreshold = if (adaptiveThreshold) adaptedThreshold else energyThreshold
        val isSpeechFrame = energy > currentThreshold && zeroCrossingRate < zeroCrossingThreshold
        
        // Update state machine
        updateState(isSpeechFrame, samples)
        
        return SimpleVadResult(
            state = _vadState.value,
            isSpeechDetected = isSpeechFrame,
            energy = energy,
            zeroCrossingRate = zeroCrossingRate,
            threshold = currentThreshold
        )
    }
    
    /**
     * Calculate Root Mean Square (RMS) energy of the audio frame
     */
    private fun calculateRmsEnergy(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        
        var sumSquares = 0.0
        for (sample in samples) {
            sumSquares += sample * sample
        }
        return sqrt(sumSquares / samples.size).toFloat()
    }
    
    /**
     * Calculate Zero Crossing Rate (ZCR) of the audio frame
     * Speech typically has lower ZCR than noise
     */
    private fun calculateZeroCrossingRate(samples: FloatArray): Float {
        if (samples.size < 2) return 0f
        
        var crossings = 0
        for (i in 1 until samples.size) {
            if ((samples[i] >= 0 && samples[i - 1] < 0) ||
                (samples[i] < 0 && samples[i - 1] >= 0)) {
                crossings++
            }
        }
        return crossings.toFloat() / samples.size
    }
    
    /**
     * Update noise floor estimate for adaptive thresholding
     */
    private fun updateNoiseFloor(energy: Float) {
        if (noiseFloorSamples < noiseFloorMaxSamples) {
            // Initial noise floor estimation
            noiseFloorEnergy = (noiseFloorEnergy * noiseFloorSamples + energy) / (noiseFloorSamples + 1)
            noiseFloorSamples++
        } else {
            // Slow adaptation to changing noise conditions
            noiseFloorEnergy = noiseFloorEnergy * 0.99f + energy * 0.01f
        }
        
        // Set adapted threshold above noise floor
        adaptedThreshold = maxOf(energyThreshold, noiseFloorEnergy * 3f)
    }
    
    /**
     * Update VAD state based on speech detection
     */
    private fun updateState(isSpeechFrame: Boolean, samples: FloatArray) {
        if (isSpeechFrame) {
            consecutiveSpeechFrames++
            consecutiveSilenceFrames = 0
            
            // Add samples to buffer when speech is detected
            speechBuffer.addAll(samples.toList())
            
            when (_vadState.value) {
                VadState.SILENCE -> {
                    if (consecutiveSpeechFrames >= speechStartFrames) {
                        _vadState.value = VadState.SPEECH_START
                        isSpeaking = true
                        Log.d(TAG, "Speech started (energy-based)")
                    }
                }
                VadState.SPEECH_START -> {
                    _vadState.value = VadState.SPEECH
                }
                VadState.SPEECH_END -> {
                    // Speech resumed before fully ending
                    _vadState.value = VadState.SPEECH
                    isSpeaking = true
                }
                VadState.SPEECH -> {
                    // Continue in speech state
                }
            }
        } else {
            consecutiveSilenceFrames++
            consecutiveSpeechFrames = 0
            
            when (_vadState.value) {
                VadState.SPEECH, VadState.SPEECH_START -> {
                    if (consecutiveSilenceFrames >= speechEndFrames) {
                        _vadState.value = VadState.SPEECH_END
                        isSpeaking = false
                        Log.d(TAG, "Speech ended (energy-based)")
                    }
                }
                VadState.SPEECH_END -> {
                    _vadState.value = VadState.SILENCE
                    // Clear the speech buffer after speech ends
                    speechBuffer.clear()
                }
                VadState.SILENCE -> {
                    // Continue in silence state
                }
            }
        }
    }
    
    /**
     * Check if speech is currently being detected
     */
    fun isSpeaking(): Boolean = isSpeaking
    
    /**
     * Get the accumulated speech samples for the current utterance
     */
    fun getSpeechBuffer(): FloatArray = speechBuffer.toFloatArray()
    
    /**
     * Clear the speech buffer
     */
    fun clearSpeechBuffer() {
        speechBuffer.clear()
    }
    
    /**
     * Reset the VAD state
     */
    fun reset() {
        _vadState.value = VadState.SILENCE
        consecutiveSpeechFrames = 0
        consecutiveSilenceFrames = 0
        speechBuffer.clear()
        isSpeaking = false
        Log.d(TAG, "VAD reset")
    }
    
    /**
     * Reset noise floor estimation (call when environment changes)
     */
    fun resetNoiseFloor() {
        noiseFloorEnergy = 0.001f
        noiseFloorSamples = 0
        adaptedThreshold = energyThreshold
    }
    
    /**
     * Get current noise floor estimate
     */
    fun getNoiseFloor(): Float = noiseFloorEnergy
    
    /**
     * Get current adapted threshold
     */
    fun getAdaptedThreshold(): Float = adaptedThreshold
}

/**
 * Result of VAD processing
 */
data class SimpleVadResult(
    val state: VadState,
    val isSpeechDetected: Boolean,
    val energy: Float,
    val zeroCrossingRate: Float,
    val threshold: Float
)
