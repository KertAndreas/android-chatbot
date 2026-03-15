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
    SPEAKING,          // TTS is speaking - user can say "stop" to interrupt
    PAUSED
}

@SuppressLint("MissingPermission")
class SharedAsr(
    val context: Context,
    externalScope: CoroutineScope,
    private val hasAudioPermission: Boolean = false
) {
    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
        // Wake word variations (lowercase for comparison)
        val WAKE_WORDS = listOf("hei robot", "hey robot", "ei robot", "hei roboti")
        // Stop words to interrupt TTS (lowercase for comparison)
        val STOP_WORDS = listOf("stop", "stopp", "peata", "lõpeta", "vait")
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
    private var isTtsSpeaking: Boolean = false  // Flag for when TTS is playing
    
    // Wake word detection
    private var wakeWordEnabled: Boolean = true
    private val _listeningState = MutableStateFlow(AsrListeningState.WAITING_FOR_WAKE_WORD)
    val listeningState: StateFlow<AsrListeningState> = _listeningState.asStateFlow()
    
    // Stop word callback
    private var stopWordCallback: (() -> Unit)? = null
    
    // Flag to request stream reset (used when stopping TTS)
    @Volatile
    private var needsStreamReset: Boolean = false
    
    // Timestamp when TTS stopped - used for cooldown period
    private var ttsStoppedTimestamp: Long = 0
    private val ttsStopCooldownMs: Long = 500 // 500ms cooldown after TTS stops
    
    // Follow-up window timing
    private var followUpWindowStartTime: Long = 0
    private val followUpWindowDurationMs: Long = 5000 // 5 seconds

    init {
        initModel()
    }

    private val _textUpdates = callbackFlow<String>
    {
        if (!hasAudioPermission) {
            Log.e(TAG, "Cannot start ASR: RECORD_AUDIO perimission not granted")
            awaitClose {  }
            return@callbackFlow
        }
        val micOk = initMicrophone()
        if (!micOk) {
            Log.e(TAG, "Failed to initialize microphone")
            awaitClose {  }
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
            // Check if stream reset was requested (e.g., after stopping TTS)
            if (needsStreamReset) {
                Log.i(TAG, "Resetting ASR stream as requested")
                recognizer.reset(stream)
                prevText = ""
                needsStreamReset = false
                // Skip this iteration to give time for the reset
                try {
                    Thread.sleep(50)
                } catch (e: InterruptedException) {
                    // Continue loop
                }
                continue
            }
            
            // Skip processing when paused (during TTS or manually muted)
            if (isPaused) {
                if (isManuallyMuted) {
                    _listeningState.value = AsrListeningState.PAUSED
                }
                try {
                    Thread.sleep(50) // Sleep briefly to avoid busy waiting
                } catch (e: InterruptedException) {
                    // Continue loop
                }
                continue
            }
            
            // Cooldown period after TTS stops - ignore audio to prevent feedback
            if (ttsStoppedTimestamp > 0) {
                val elapsed = System.currentTimeMillis() - ttsStoppedTimestamp
                if (elapsed < ttsStopCooldownMs) {
                    // During cooldown, read and discard audio to keep buffer clear
                    audioRecord?.read(buffer, 0, buffer.size)
                    try {
                        Thread.sleep(50)
                    } catch (e: InterruptedException) {
                        // Continue loop
                    }
                    continue
                } else {
                    // Cooldown finished, reset stream and clear timestamp
                    Log.i(TAG, "Cooldown finished, resetting stream")
                    recognizer.reset(stream)
                    prevText = ""
                    ttsStoppedTimestamp = 0
                }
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

                // During TTS speaking - just keep buffer clear, don't process
                // Voice stop word is disabled to prevent feedback loops
                if (isTtsSpeaking && _listeningState.value == AsrListeningState.SPEAKING) {
                    // Reset on endpoint to keep buffer clear
                    if (isEndpoint) {
                        recognizer.reset(stream)
                        prevText = ""
                    }
                    continue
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

    /**
     * Set callback for stop word detection
     */
    fun setStopWordCallback(callback: (() -> Unit)?) {
        stopWordCallback = callback
    }
    
    /**
     * Start TTS speaking mode - ASR paused during TTS to prevent feedback
     */
    fun startSpeakingMode() {
        if (!isManuallyMuted) {
            isTtsSpeaking = true
            isPaused = true  // Pause ASR completely during TTS to prevent feedback
            _listeningState.value = AsrListeningState.SPEAKING
            Log.i(TAG, "ASR in speaking mode - paused to prevent feedback")
        }
    }
    
    /**
     * Stop TTS speaking mode and resume normal operation
     * @param wasInterrupted true if TTS was stopped via button, false if it finished naturally
     */
    fun stopSpeakingMode(wasInterrupted: Boolean = false) {
        if (!isManuallyMuted) {
            isTtsSpeaking = false
            
            if (wasInterrupted) {
                // Request stream reset and set cooldown
                needsStreamReset = true
                ttsStoppedTimestamp = System.currentTimeMillis()
                Log.i(TAG, "TTS interrupted, requesting stream reset with cooldown")
            }
            
            isPaused = false
            // After TTS finishes, start follow-up window
            if (wakeWordEnabled) {
                startFollowUpWindow()
            } else {
                _listeningState.value = AsrListeningState.ACTIVELY_LISTENING
            }
            Log.i(TAG, "ASR stopped speaking mode, starting follow-up window")
        }
    }
    
    /**
     * Called when TTS is interrupted via stop button
     * Requests ASR stream reset to clear any buffered TTS audio
     */
    fun onTtsInterrupted() {
        needsStreamReset = true
        ttsStoppedTimestamp = System.currentTimeMillis()
        Log.i(TAG, "TTS interrupted notification received")
    }
    
    fun pauseAsr() {
        // Only pause if not manually muted - this is for TTS playback
        if (!isManuallyMuted) {
            startSpeakingMode()
        }
    }

    fun resumeAsr() {
        // Only resume if not manually muted
        if (!isManuallyMuted) {
            stopSpeakingMode(wasInterrupted = false)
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
    
    private fun containsStopWord(text: String): Boolean {
        val lowerText = text.lowercase()
        return STOP_WORDS.any { stopWord ->
            lowerText.contains(stopWord)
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
        if (!hasAudioPermission) {
            Log.e(TAG, "Cannot initialize microphone: RECORD_AUDIO permission not granted")
            return false
        }
        val numBytes = AudioRecord.getMinBufferSize(sampleRateInHz, channelConfig, audioFormat)

        if (numBytes == AudioRecord.ERROR || numBytes == AudioRecord.ERROR_BAD_VALUE) {
            Log.e(TAG, "Failed to get minimum buffer size: $numBytes")
            return false
        }

        audioRecord = AudioRecord(
            audioSource,
            sampleRateInHz,
            channelConfig,
            audioFormat,
            numBytes * 2 // a sample has two bytes as we are using 16-bit PCM
        )

        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize, state: ${audioRecord?.state}")
            audioRecord?.release()
            audioRecord = null
            return false
        }
        return true
    }
}