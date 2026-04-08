package ee.taltech.sherpa_asr_tts.data.models

import android.os.Build
import android.os.SystemClock
import com.google.gson.Gson
import com.google.gson.GsonBuilder

/**
 * ASR status enum for tracking recognition outcomes
 */
enum class AsrStatus {
    SUCCESS,
    ERROR,
    TIMEOUT,
    EMPTY,
    CANCELLED
}

/**
 * TTS status enum for tracking synthesis outcomes
 */
enum class TtsStatus {
    SUCCESS,
    ERROR,
    INTERRUPTED,
    CANCELLED
}

/**
 * Data class for ASR pipeline logging.
 * All timestamps are in milliseconds using System.currentTimeMillis() for consistency.
 * 
 * Latency metrics that can be calculated:
 * - First partial latency: first_partial_ts - speech_detected_ts
 * - Final latency after speech: final_result_ts - speech_end_ts
 * - Total ASR latency: final_result_ts - speech_detected_ts
 */
data class AsrLogEntry(
    // Session/test identification
    val sessionId: String,
    val testCaseId: String? = null,
    
    // Timestamps (all in milliseconds)
    val audioCaptureStartTs: Long? = null,      // When microphone recording begins
    val speechDetectedTs: Long? = null,          // When speech is first detected (VAD or first meaningful audio)
    val firstPartialTs: Long? = null,            // When first partial transcription is received
    val speechEndTs: Long? = null,               // When speech ends or audio input is stopped
    val finalResultTs: Long? = null,             // When final transcription is received
    
    // Results
    val finalTranscript: String? = null,         // Final transcription text for WER analysis
    val confidenceScore: Float? = null,          // Confidence score if available
    
    // Status
    val asrStatus: AsrStatus = AsrStatus.SUCCESS,
    val errorMessage: String? = null,
    
    // Device info for device-specific analysis
    val deviceModel: String = Build.MODEL,
    val deviceManufacturer: String = Build.MANUFACTURER,
    val androidVersion: String = Build.VERSION.RELEASE,
    
    // Additional metadata
    val asrModelName: String? = null,
    val sampleRate: Int = 16000,
    val vadEnabled: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()  // Log entry creation time
    // val timestamp: Long = SystemClock.elapsedRealtime()  // Log entry creation time
) {
    /**
     * Calculate first partial latency (time from speech detection to first partial result)
     */
    fun getFirstPartialLatencyMs(): Long? {
        return if (firstPartialTs != null && speechDetectedTs != null) {
            firstPartialTs - speechDetectedTs
        } else null
    }
    
    /**
     * Calculate final latency after speech (time from speech end to final result)
     */
    fun getFinalLatencyAfterSpeechMs(): Long? {
        return if (finalResultTs != null && speechEndTs != null) {
            finalResultTs - speechEndTs
        } else null
    }
    
    /**
     * Calculate total ASR latency (time from speech detection to final result)
     */
    fun getTotalAsrLatencyMs(): Long? {
        return if (finalResultTs != null && speechDetectedTs != null) {
            finalResultTs - speechDetectedTs
        } else null
    }
    
    /**
     * Calculate speech duration
     */
    fun getSpeechDurationMs(): Long? {
        return if (speechEndTs != null && speechDetectedTs != null) {
            speechEndTs - speechDetectedTs
        } else null
    }
    
    /**
     * Convert to JSON string for logging
     */
    fun toJson(): String {
        return gson.toJson(this)
    }
    
    /**
     * Convert to a summary map with calculated latencies
     */
    fun toSummaryMap(): Map<String, Any?> {
        return mapOf(
            "sessionId" to sessionId,
            "testCaseId" to testCaseId,
            "audioCaptureStartTs" to audioCaptureStartTs,
            "speechDetectedTs" to speechDetectedTs,
            "firstPartialTs" to firstPartialTs,
            "speechEndTs" to speechEndTs,
            "finalResultTs" to finalResultTs,
            "finalTranscript" to finalTranscript,
            "confidenceScore" to confidenceScore,
            "asrStatus" to asrStatus.name,
            "errorMessage" to errorMessage,
            "firstPartialLatencyMs" to getFirstPartialLatencyMs(),
            "finalLatencyAfterSpeechMs" to getFinalLatencyAfterSpeechMs(),
            "totalAsrLatencyMs" to getTotalAsrLatencyMs(),
            "speechDurationMs" to getSpeechDurationMs(),
            "deviceModel" to deviceModel,
            "deviceManufacturer" to deviceManufacturer,
            "androidVersion" to androidVersion,
            "timestamp" to timestamp
        )
    }
    
    companion object {
        private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
        
        fun fromJson(json: String): AsrLogEntry {
            return gson.fromJson(json, AsrLogEntry::class.java)
        }
    }
}

/**
 * Data class for TTS pipeline logging.
 * All timestamps are in milliseconds using System.currentTimeMillis() for consistency.
 * 
 * Latency metrics that can be calculated:
 * - TTS start latency: tts_audio_start_ts - tts_request_ts
 * - Playback duration: tts_audio_end_ts - tts_audio_start_ts
 * - Total TTS processing time: tts_audio_end_ts - tts_request_ts
 */
data class TtsLogEntry(
    // Session/test identification
    val sessionId: String,
    val testCaseId: String? = null,
    
    // Timestamps (all in milliseconds)
    val ttsRequestTs: Long? = null,              // When TTS request is initiated (speak() called)
    val ttsAudioStartTs: Long? = null,           // When audio output actually begins
    val ttsAudioEndTs: Long? = null,             // When playback finishes
    
    // Input/Output
    val ttsInputText: String? = null,            // Text that was synthesized
    val inputTextLength: Int? = null,            // Character count of input text
    val inputWordCount: Int? = null,             // Word count of input text
    
    // Status
    val ttsStatus: TtsStatus = TtsStatus.SUCCESS,
    val errorMessage: String? = null,
    
    // Device info for device-specific analysis
    val deviceModel: String = Build.MODEL,
    val deviceManufacturer: String = Build.MANUFACTURER,
    val androidVersion: String = Build.VERSION.RELEASE,
    
    // Additional metadata
    val ttsModelName: String? = null,
    val speakerId: Int = 0,
    val speed: Float = 1.0f,
    val sampleRate: Int? = null,
    val timestamp: Long = System.currentTimeMillis()  // Log entry creation time
) {
    /**
     * Calculate TTS start latency (time from request to audio start)
     */
    fun getTtsStartLatencyMs(): Long? {
        return if (ttsAudioStartTs != null && ttsRequestTs != null) {
            ttsAudioStartTs - ttsRequestTs
        } else null
    }
    
    /**
     * Calculate playback duration
     */
    fun getPlaybackDurationMs(): Long? {
        return if (ttsAudioEndTs != null && ttsAudioStartTs != null) {
            ttsAudioEndTs - ttsAudioStartTs
        } else null
    }
    
    /**
     * Calculate total TTS processing time (request to playback complete)
     */
    fun getTotalTtsTimeMs(): Long? {
        return if (ttsAudioEndTs != null && ttsRequestTs != null) {
            ttsAudioEndTs - ttsRequestTs
        } else null
    }
    
    /**
     * Calculate characters per second during playback
     */
    fun getCharsPerSecond(): Float? {
        val duration = getPlaybackDurationMs()
        return if (duration != null && duration > 0 && inputTextLength != null) {
            (inputTextLength * 1000f) / duration
        } else null
    }
    
    /**
     * Convert to JSON string for logging
     */
    fun toJson(): String {
        return gson.toJson(this)
    }
    
    /**
     * Convert to a summary map with calculated latencies
     */
    fun toSummaryMap(): Map<String, Any?> {
        return mapOf(
            "sessionId" to sessionId,
            "testCaseId" to testCaseId,
            "ttsRequestTs" to ttsRequestTs,
            "ttsAudioStartTs" to ttsAudioStartTs,
            "ttsAudioEndTs" to ttsAudioEndTs,
            "ttsInputText" to ttsInputText,
            "inputTextLength" to inputTextLength,
            "inputWordCount" to inputWordCount,
            "ttsStatus" to ttsStatus.name,
            "errorMessage" to errorMessage,
            "ttsStartLatencyMs" to getTtsStartLatencyMs(),
            "playbackDurationMs" to getPlaybackDurationMs(),
            "totalTtsTimeMs" to getTotalTtsTimeMs(),
            "charsPerSecond" to getCharsPerSecond(),
            "deviceModel" to deviceModel,
            "deviceManufacturer" to deviceManufacturer,
            "androidVersion" to androidVersion,
            "speakerId" to speakerId,
            "speed" to speed,
            "timestamp" to timestamp
        )
    }
    
    companion object {
        private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
        
        fun fromJson(json: String): TtsLogEntry {
            return gson.fromJson(json, TtsLogEntry::class.java)
        }
    }
}

/**
 * Builder class for ASR log entries to capture timestamps at exact moments
 */
class AsrLogBuilder(
    private val sessionId: String,
    private val testCaseId: String? = null
) {
    private var audioCaptureStartTs: Long? = null
    private var speechDetectedTs: Long? = null
    private var firstPartialTs: Long? = null
    private var speechEndTs: Long? = null
    private var finalResultTs: Long? = null
    private var finalTranscript: String? = null
    private var confidenceScore: Float? = null
    private var asrStatus: AsrStatus = AsrStatus.SUCCESS
    private var errorMessage: String? = null
    private var asrModelName: String? = null
    private var sampleRate: Int = 16000
    private var vadEnabled: Boolean = true
    
    /**
     * Record audio capture start timestamp at the exact moment
     */
    fun recordAudioCaptureStart(): AsrLogBuilder {
        audioCaptureStartTs = System.currentTimeMillis()
        return this
    }
    
    /**
     * Record speech detected timestamp at the exact moment
     */
    fun recordSpeechDetected(): AsrLogBuilder {
        speechDetectedTs = System.currentTimeMillis()
        return this
    }
    
    /**
     * Record first partial result timestamp at the exact moment (only first occurrence)
     */
    fun recordFirstPartial(): AsrLogBuilder {
        if (firstPartialTs == null) {
            firstPartialTs = System.currentTimeMillis()
        }
        return this
    }
    
    /**
     * Record speech end timestamp at the exact moment
     */
    fun recordSpeechEnd(): AsrLogBuilder {
        speechEndTs = System.currentTimeMillis()
        return this
    }
    
    /**
     * Record final result timestamp at the exact moment
     */
    fun recordFinalResult(transcript: String, confidence: Float? = null): AsrLogBuilder {
        finalResultTs = System.currentTimeMillis()
        finalTranscript = transcript
        confidenceScore = confidence
        return this
    }
    
    fun setStatus(status: AsrStatus, error: String? = null): AsrLogBuilder {
        asrStatus = status
        errorMessage = error
        return this
    }
    
    fun setModelInfo(modelName: String?, rate: Int = 16000, vad: Boolean = true): AsrLogBuilder {
        asrModelName = modelName
        sampleRate = rate
        vadEnabled = vad
        return this
    }
    
    /**
     * Build the final log entry
     */
    fun build(): AsrLogEntry {
        return AsrLogEntry(
            sessionId = sessionId,
            testCaseId = testCaseId,
            audioCaptureStartTs = audioCaptureStartTs,
            speechDetectedTs = speechDetectedTs,
            firstPartialTs = firstPartialTs,
            speechEndTs = speechEndTs,
            finalResultTs = finalResultTs,
            finalTranscript = finalTranscript,
            confidenceScore = confidenceScore,
            asrStatus = asrStatus,
            errorMessage = errorMessage,
            asrModelName = asrModelName,
            sampleRate = sampleRate,
            vadEnabled = vadEnabled
        )
    }
    
    /**
     * Reset the builder for a new test case
     */
    fun reset(newTestCaseId: String? = null): AsrLogBuilder {
        audioCaptureStartTs = null
        speechDetectedTs = null
        firstPartialTs = null
        speechEndTs = null
        finalResultTs = null
        finalTranscript = null
        confidenceScore = null
        asrStatus = AsrStatus.SUCCESS
        errorMessage = null
        return this
    }
}

/**
 * Builder class for TTS log entries to capture timestamps at exact moments
 */
class TtsLogBuilder(
    private val sessionId: String,
    private val testCaseId: String? = null
) {
    private var ttsRequestTs: Long? = null
    private var ttsAudioStartTs: Long? = null
    private var ttsAudioEndTs: Long? = null
    private var ttsInputText: String? = null
    private var inputTextLength: Int? = null
    private var inputWordCount: Int? = null
    private var ttsStatus: TtsStatus = TtsStatus.SUCCESS
    private var errorMessage: String? = null
    private var ttsModelName: String? = null
    private var speakerId: Int = 0
    private var speed: Float = 1.0f
    private var sampleRate: Int? = null
    
    /**
     * Record TTS request timestamp at the exact moment speak() is called
     */
    fun recordTtsRequest(text: String): TtsLogBuilder {
        ttsRequestTs = System.currentTimeMillis()
        ttsInputText = text
        inputTextLength = text.length
        inputWordCount = text.trim().split("\\s+".toRegex()).size
        return this
    }
    
    /**
     * Record audio start timestamp at the exact moment playback begins
     */
    fun recordAudioStart(): TtsLogBuilder {
        ttsAudioStartTs = System.currentTimeMillis()
        return this
    }
    
    /**
     * Record audio end timestamp at the exact moment playback finishes
     */
    fun recordAudioEnd(): TtsLogBuilder {
        ttsAudioEndTs = System.currentTimeMillis()
        return this
    }
    
    fun setStatus(status: TtsStatus, error: String? = null): TtsLogBuilder {
        ttsStatus = status
        errorMessage = error
        return this
    }
    
    fun setModelInfo(modelName: String?, speaker: Int = 0, spd: Float = 1.0f, rate: Int? = null): TtsLogBuilder {
        ttsModelName = modelName
        speakerId = speaker
        speed = spd
        sampleRate = rate
        return this
    }
    
    /**
     * Build the final log entry
     */
    fun build(): TtsLogEntry {
        return TtsLogEntry(
            sessionId = sessionId,
            testCaseId = testCaseId,
            ttsRequestTs = ttsRequestTs,
            ttsAudioStartTs = ttsAudioStartTs,
            ttsAudioEndTs = ttsAudioEndTs,
            ttsInputText = ttsInputText,
            inputTextLength = inputTextLength,
            inputWordCount = inputWordCount,
            ttsStatus = ttsStatus,
            errorMessage = errorMessage,
            ttsModelName = ttsModelName,
            speakerId = speakerId,
            speed = speed,
            sampleRate = sampleRate
        )
    }
    
    /**
     * Reset the builder for a new test case
     */
    fun reset(newTestCaseId: String? = null): TtsLogBuilder {
        ttsRequestTs = null
        ttsAudioStartTs = null
        ttsAudioEndTs = null
        ttsInputText = null
        inputTextLength = null
        inputWordCount = null
        ttsStatus = TtsStatus.SUCCESS
        errorMessage = null
        return this
    }
}
