package ee.taltech.sherpa_asr_tts

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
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

enum class AsrListeningState {
    WAITING_FOR_WAKE_WORD,
    ACTIVELY_LISTENING,
    FOLLOW_UP_WINDOW,  // 5 second window after response where user can speak without wake word
    PAUSED
}

@SuppressLint("MissingPermission")
class SharedAsr(
    val context: Context,
    externalScope: CoroutineScope
) {
    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
        // Wake word variations (lowercase for comparison)
        val WAKE_WORDS = listOf("hei robot", "hey robot", "ei robot", "hei roboti")
    }

    private val sampleRateInHz = 16000
    private var audioRecord: AudioRecord? = null
    private val audioSource = MediaRecorder.AudioSource.MIC
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO

    // Note: We don't use AudioFormat.ENCODING_PCM_FLOAT
    // since the AudioRecord.read(float[]) needs API level >= 23
    // but we are targeting API level >= 21
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private lateinit var recognizer: OnlineRecognizer
    private var isPaused: Boolean = false
    private var isManuallyMuted: Boolean = false
    private var isTtsPaused: Boolean = false  // Separate flag for TTS pause (doesn't affect UI state)
    
    // Wake word detection
    private var wakeWordEnabled: Boolean = true
    private val _listeningState = MutableStateFlow(AsrListeningState.WAITING_FOR_WAKE_WORD)
    val listeningState: StateFlow<AsrListeningState> = _listeningState.asStateFlow()
    
    // Follow-up window timing
    private var followUpWindowStartTime: Long = 0
    private val followUpWindowDurationMs: Long = 5000 // 5 seconds

    init {
        initModel()
    }

    private val _textUpdates = callbackFlow<String>
    {
        val micOk = initMicrophone()
        if (!micOk) {
            Log.e(TAG, "Failed to initialize microphone")
            return@callbackFlow
        }
        Log.i(TAG, "state: ${audioRecord?.state}")
        audioRecord!!.startRecording()

        val stream = recognizer.createStream()
        val interval = 0.1 // i.e., 100 ms
        val bufferSize = (interval * sampleRateInHz).toInt() // in samples
        val buffer = ShortArray(bufferSize)

        var prevText: String = ""

        // what coroutine scope to use here?
        while (true) {
            if (isPaused) {
                // Skip processing when paused to prevent feedback loops
                // Only show PAUSED state if manually muted, not during TTS playback
                if (isManuallyMuted) {
                    _listeningState.value = AsrListeningState.PAUSED
                }
                // During TTS pause, keep the current state (WAITING_FOR_WAKE_WORD)
                try {
                    Thread.sleep(50) // Sleep briefly to avoid busy waiting
                } catch (e: InterruptedException) {
                    // Continue loop
                }
                continue
            }

            val ret = audioRecord?.read(buffer, 0, buffer.size)
            // Check if recording is active and we have data
            if (ret != null && ret > 0) {
                val samples = FloatArray(ret) { buffer[it] / 32768.0f }
                stream.acceptWaveform(samples, sampleRate = sampleRateInHz)
                while (recognizer.isReady(stream)) {
                    recognizer.decode(stream)
                }
                val isEndpoint = recognizer.isEndpoint(stream)
                var text = recognizer.getResult(stream).text.trim()

                // For streaming performer, we need to manually add some
                // paddings so that it has enough right context to
                // recognize the last word of this segment
                if (isEndpoint && recognizer.config.modelConfig.paraformer.encoder.isNotBlank()) {
                    val tailPaddings = FloatArray((0.8 * sampleRateInHz).toInt())
                    stream.acceptWaveform(tailPaddings, sampleRate = sampleRateInHz)
                    while (recognizer.isReady(stream)) {
                        recognizer.decode(stream)
                    }
                    text = recognizer.getResult(stream).text.trim()
                }

                // Check for wake word if in wake word mode
                if (wakeWordEnabled && _listeningState.value == AsrListeningState.WAITING_FOR_WAKE_WORD) {
                    if (text.isNotBlank() && containsWakeWord(text)) {
                        Log.i(TAG, "Wake word detected: $text")
                        _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
                        trySend("wake_word_detected")
                        // Reset the stream to start fresh for actual command
                        recognizer.reset(stream)
                        prevText = ""
                        continue
                    }
                    // In wake word mode, reset on endpoint to clear buffer
                    if (isEndpoint) {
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
                        prevText = ""
                        continue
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

                    // end of speech detected, send the final sentence
                    if (isEndpoint) {
                        recognizer.reset(stream)
                        if (prevText.isNotBlank()) {
                            Log.e(TAG, "final: $text")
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
            audioRecord!!.stop()
            audioRecord!!.release()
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
    
    private fun containsWakeWord(text: String): Boolean {
        val lowerText = text.lowercase()
        return WAKE_WORDS.any { wakeWord ->
            lowerText.contains(wakeWord)
        }
    }

    private fun initModel() {
        var config = OnlineRecognizerConfig(
            featConfig = FeatureConfig.getFeatureConfig(
                sampleRate = sampleRateInHz,
                featureDim = 80
            ),
            modelConfig = OnlineModelConfig.getModelConfig(0)!!,
            // lmConfig = getOnlineLMConfig(type = type),
            endpointConfig = EndpointConfig.getEndpointConfig(),
            enableEndpoint = true,
            decodingMethod = "modified_beam_search",
        )

        recognizer = OnlineRecognizer(
            assetManager = this.context.assets,
            config = config,
        )
    }


    @SuppressLint("MissingPermission")
    private fun initMicrophone(): Boolean {
        val numBytes = AudioRecord.getMinBufferSize(sampleRateInHz, channelConfig, audioFormat)

        audioRecord = AudioRecord(
            audioSource,
            sampleRateInHz,
            channelConfig,
            audioFormat,
            numBytes * 2 // a sample has two bytes as we are using 16-bit PCM
        )
        return true
    }
}