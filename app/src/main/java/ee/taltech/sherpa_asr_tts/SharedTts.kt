package ee.taltech.sherpa_asr_tts

import android.content.Context
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import android.widget.Toast
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import ee.taltech.sherpa_asr_tts.data.models.TtsLogBuilder
import ee.taltech.sherpa_asr_tts.data.models.TtsLogEntry
import ee.taltech.sherpa_asr_tts.data.models.TtsStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class SharedTts(
    val context: Context,
    externalScope: CoroutineScope
) {
    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
    }

    private var stopped: Boolean = false
    private var ttsCompletionCallback: (() -> Unit)? = null

    private lateinit var tts: OfflineTts
    private lateinit var track: AudioTrack
    
    // TTS Logging - timestamp tracking for latency analysis
    private var loggingEnabled: Boolean = false
    private var currentSessionId: String = ""
    private var currentTestCaseId: String? = null
    private var ttsLogBuilder: TtsLogBuilder? = null
    
    // TTS log entry flow for external consumers
    private val _ttsLogEntries = MutableSharedFlow<TtsLogEntry>(replay = 0)
    val ttsLogEntries = _ttsLogEntries.asSharedFlow()
    
    // Timestamp tracking flags
    private var hasRecordedAudioStart: Boolean = false
    private var currentSpeakerId: Int = 0
    private var currentSpeed: Float = 1.0f
    private var ttsSampleRate: Int = 0

    init {
        initTts()
        initAudioTrack()
    }

    private fun initTts() {
        var assets: AssetManager? = context.assets

        // The purpose of such a design is to make the CI test easier
        // Please see
        // https://github.com/k2-fsa/sherpa-onnx/blob/master/scripts/apk/generate-tts-apk-script.py

        // VITS -- begin
        val modelName = "model.onnx"
        // VITS -- end

        // Matcha -- begin
        var acousticModelName = null
        var vocoder = null
        // Matcha -- end

        // For Kokoro -- begin
        var voices = null
        // For Kokoro -- end


        val modelDir = "vits-coqui-et-cv"

        var ruleFsts = null
        var ruleFars = null
        var lexicon = null
        var dataDir = null


        val config = OfflineTtsConfig.getOfflineTtsConfig(
            modelDir = modelDir,
            modelName = modelName ?: "",
            acousticModelName = acousticModelName ?: "",
            vocoder = vocoder ?: "",
            voices = voices ?: "",
            lexicon = lexicon ?: "",
            dataDir = dataDir ?: "",
            dictDir = "",
            ruleFsts = ruleFsts ?: "",
            ruleFars = ruleFars ?: "",
            isKitten = false,
        )

        tts = OfflineTts(assetManager = assets, config = config)
    }

    private fun initAudioTrack() {
        ttsSampleRate = tts.sampleRate()
        val bufLength = AudioTrack.getMinBufferSize(
            ttsSampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        Log.i(TAG, "sampleRate: $ttsSampleRate, buffLength: $bufLength")

        val attr = AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setSampleRate(ttsSampleRate)
            .build()

        track = AudioTrack(
            attr, format, bufLength, AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE
        )
        track.play()
    }

    // this function is called from C++
    private fun callback(samples: FloatArray): Int {
        if (!stopped) {
            // TTS Logging: Record audio start timestamp on first callback (first audio output)
            if (loggingEnabled && ttsLogBuilder != null && !hasRecordedAudioStart) {
                ttsLogBuilder!!.recordAudioStart()
                hasRecordedAudioStart = true
                Log.d(TAG, "TTS_LOG: tts_audio_start_ts recorded")
            }
            
            track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            return 1
        } else {
            track.stop()
            return 0
        }
    }

    fun generateAndPlay(text: String, speakerId: Int, speed: Float) {
        track.pause()
        track.flush()
        track.play()

        stopped = false
        currentSpeakerId = speakerId
        currentSpeed = speed
        
        // TTS Logging: Record request timestamp at exact moment
        if (loggingEnabled && ttsLogBuilder != null) {
            ttsLogBuilder!!.recordTtsRequest(text)
            ttsLogBuilder!!.setModelInfo(
                modelName = "vits-coqui-et-cv",
                speaker = speakerId,
                spd = speed,
                rate = ttsSampleRate
            )
            hasRecordedAudioStart = false  // Reset for new playback
            Log.d(TAG, "TTS_LOG: tts_request_ts recorded for text: ${text.take(50)}...")
        }
        
        Thread {
            val audio = tts.generateWithCallback(
                text = text.trim(),
                sid = speakerId,
                speed = speed,
                callback = this::callback
            )

            Log.d(
                TAG,
                "audio.samples.size: ${audio.samples.size} audio.sampleRate: ${audio.sampleRate}"
            )

            // TTS Logging: Record audio end timestamp and emit log entry
            if (loggingEnabled && ttsLogBuilder != null) {
                ttsLogBuilder!!.recordAudioEnd()
                val logEntry = ttsLogBuilder!!.build()
                Log.i(TAG, "TTS_LOG: tts_audio_end_ts recorded, emitting log entry")
                Log.i(TAG, "TTS_LOG_ENTRY: ${logEntry.toJson()}")
                // Emit the log entry via flow
                try {
                    _ttsLogEntries.tryEmit(logEntry)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to emit TTS log entry: ${e.message}")
                }
                // Reset logging state for next utterance
                resetLoggingState()
            }

            // TTS generation and playback is complete
            Log.i(TAG, "TTS generation completed, triggering completion callback")
            ttsCompletionCallback?.invoke()

            /*
            val filename = context.applicationContext.filesDir.absolutePath + "/generated.wav"
            val ok = audio.samples.isNotEmpty() && audio.save(filename)

            if (ok) {
                // emit status?
            }
            */

        }.start()
    }

    fun setTtsCompletionCallback(callback: () -> Unit) {
        ttsCompletionCallback = callback
    }

    fun clearTtsCompletionCallback() {
        ttsCompletionCallback = null
    }
    
    // ==================== TTS Logging Methods ====================
    
    /**
     * Enable TTS logging for latency analysis
     * @param sessionId Unique session identifier
     * @param testCaseId Optional test case identifier
     */
    fun enableLogging(sessionId: String, testCaseId: String? = null) {
        currentSessionId = sessionId
        currentTestCaseId = testCaseId
        ttsLogBuilder = TtsLogBuilder(sessionId, testCaseId)
        loggingEnabled = true
        resetLoggingState()
        Log.i(TAG, "TTS logging enabled for session: $sessionId, testCase: $testCaseId")
    }
    
    /**
     * Disable TTS logging
     */
    fun disableLogging() {
        loggingEnabled = false
        ttsLogBuilder = null
        resetLoggingState()
        Log.i(TAG, "TTS logging disabled")
    }
    
    /**
     * Check if logging is enabled
     */
    fun isLoggingEnabled(): Boolean = loggingEnabled
    
    /**
     * Start a new logging session (resets the log builder)
     * Call this before each test case to get fresh timestamps
     */
    fun startNewLoggingSession(testCaseId: String? = null) {
        if (loggingEnabled) {
            currentTestCaseId = testCaseId
            ttsLogBuilder = TtsLogBuilder(currentSessionId, testCaseId)
            resetLoggingState()
            Log.i(TAG, "New TTS logging session started for testCase: $testCaseId")
        }
    }
    
    /**
     * Reset logging state flags for a new utterance
     */
    private fun resetLoggingState() {
        hasRecordedAudioStart = false
    }
    
    /**
     * Manually finalize the log entry with an error status
     * Use this when TTS fails or is interrupted
     */
    fun finalizeLogWithError(status: TtsStatus, errorMessage: String? = null) {
        if (loggingEnabled && ttsLogBuilder != null) {
            ttsLogBuilder!!.setStatus(status, errorMessage)
            val logEntry = ttsLogBuilder!!.build()
            Log.i(TAG, "TTS_LOG: Finalizing with error status: $status")
            Log.i(TAG, "TTS_LOG_ENTRY: ${logEntry.toJson()}")
            try {
                _ttsLogEntries.tryEmit(logEntry)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to emit TTS log entry: ${e.message}")
            }
            resetLoggingState()
        }
    }
    
    /**
     * Stop TTS playback and mark as interrupted
     */
    fun stopAndLogInterrupted() {
        stopped = true
        if (loggingEnabled && ttsLogBuilder != null) {
            finalizeLogWithError(TtsStatus.INTERRUPTED, "Playback stopped by user")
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
    
    /**
     * Get the TTS sample rate
     */
    fun getSampleRate(): Int = ttsSampleRate
}
