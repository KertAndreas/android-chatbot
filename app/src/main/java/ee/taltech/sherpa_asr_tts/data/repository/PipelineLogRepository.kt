package ee.taltech.sherpa_asr_tts.data.repository

import android.content.Context
import android.os.Build
import android.util.Log
import ee.taltech.sherpa_asr_tts.data.models.AsrLogEntry
import ee.taltech.sherpa_asr_tts.data.models.TtsLogEntry
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Repository for managing ASR and TTS pipeline logs.
 * Provides structured logging for latency analysis, reliability tracking,
 * and device-specific performance analysis.
 */
class PipelineLogRepository(private val context: Context) {
    
    companion object {
        private const val TAG = "PipelineLogRepository"
        private const val ASR_LOG_PREFIX = "asr_log_"
        private const val TTS_LOG_PREFIX = "tts_log_"
        private const val LOG_EXTENSION = ".jsonl"
        private const val LOG_DIR = "pipeline_logs"
    }
    
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val compactGson: Gson = Gson()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timestampFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    
    // In-memory log storage for current session
    private val asrLogs = mutableListOf<AsrLogEntry>()
    private val ttsLogs = mutableListOf<TtsLogEntry>()
    
    // Current session ID
    private var currentSessionId: String = generateSessionId()
    
    /**
     * Generate a unique session ID
     */
    fun generateSessionId(): String {
        return UUID.randomUUID().toString().take(8)
    }
    
    /**
     * Start a new logging session
     */
    fun startNewSession(): String {
        currentSessionId = generateSessionId()
        Log.i(TAG, "Started new logging session: $currentSessionId")
        return currentSessionId
    }
    
    /**
     * Get current session ID
     */
    fun getCurrentSessionId(): String = currentSessionId
    
    /**
     * Log an ASR entry
     */
    fun logAsr(entry: AsrLogEntry) {
        asrLogs.add(entry)
        
        // Log to Android logcat with structured format
        Log.i(TAG, "ASR_LOG: ${compactGson.toJson(entry.toSummaryMap())}")
        
        // Also log key metrics separately for easy filtering
        Log.i(TAG, buildString {
            append("ASR_METRICS|")
            append("session=${entry.sessionId}|")
            append("status=${entry.asrStatus}|")
            append("transcript=${entry.finalTranscript?.take(50)}|")
            append("firstPartialLatency=${entry.getFirstPartialLatencyMs()}ms|")
            append("finalLatency=${entry.getFinalLatencyAfterSpeechMs()}ms|")
            append("totalLatency=${entry.getTotalAsrLatencyMs()}ms|")
            append("speechDuration=${entry.getSpeechDurationMs()}ms")
        })
    }
    
    /**
     * Log a TTS entry
     */
    fun logTts(entry: TtsLogEntry) {
        ttsLogs.add(entry)
        
        // Log to Android logcat with structured format
        Log.i(TAG, "TTS_LOG: ${compactGson.toJson(entry.toSummaryMap())}")
        
        // Also log key metrics separately for easy filtering
        Log.i(TAG, buildString {
            append("TTS_METRICS|")
            append("session=${entry.sessionId}|")
            append("status=${entry.ttsStatus}|")
            append("textLength=${entry.inputTextLength}|")
            append("startLatency=${entry.getTtsStartLatencyMs()}ms|")
            append("playbackDuration=${entry.getPlaybackDurationMs()}ms|")
            append("totalTime=${entry.getTotalTtsTimeMs()}ms|")
            append("charsPerSec=${entry.getCharsPerSecond()}")
        })
    }
    
    /**
     * Get all ASR logs for current session
     */
    fun getAsrLogs(): List<AsrLogEntry> = asrLogs.toList()
    
    /**
     * Get all TTS logs for current session
     */
    fun getTtsLogs(): List<TtsLogEntry> = ttsLogs.toList()
    
    /**
     * Get ASR logs for a specific session
     */
    fun getAsrLogsForSession(sessionId: String): List<AsrLogEntry> {
        return asrLogs.filter { it.sessionId == sessionId }
    }
    
    /**
     * Get TTS logs for a specific session
     */
    fun getTtsLogsForSession(sessionId: String): List<TtsLogEntry> {
        return ttsLogs.filter { it.sessionId == sessionId }
    }
    
    /**
     * Clear in-memory logs
     */
    fun clearLogs() {
        asrLogs.clear()
        ttsLogs.clear()
        Log.i(TAG, "Cleared in-memory logs")
    }
    
    /**
     * Export all logs to a JSON file
     */
    suspend fun exportLogsToFile(): File? = withContext(Dispatchers.IO) {
        try {
            val logDir = File(context.filesDir, LOG_DIR)
            if (!logDir.exists()) {
                logDir.mkdirs()
            }
            
            val timestamp = timestampFormat.format(Date())
            val fileName = "pipeline_logs_${currentSessionId}_$timestamp.json"
            val file = File(logDir, fileName)
            
            val exportData = mapOf(
                "sessionId" to currentSessionId,
                "exportTimestamp" to timestamp,
                "deviceInfo" to mapOf(
                    "model" to Build.MODEL,
                    "manufacturer" to Build.MANUFACTURER,
                    "androidVersion" to Build.VERSION.RELEASE,
                    "sdkVersion" to Build.VERSION.SDK_INT
                ),
                "asrLogs" to asrLogs.map { it.toSummaryMap() },
                "ttsLogs" to ttsLogs.map { it.toSummaryMap() }
            )
            
            file.writeText(gson.toJson(exportData))
            Log.i(TAG, "Exported logs to: ${file.absolutePath}")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export logs: ${e.message}", e)
            null
        }
    }
    
    /**
     * Export logs in JSONL format (one JSON object per line) for easier processing
     */
    suspend fun exportLogsToJsonl(): Pair<File?, File?> = withContext(Dispatchers.IO) {
        try {
            val logDir = File(context.filesDir, LOG_DIR)
            if (!logDir.exists()) {
                logDir.mkdirs()
            }
            
            val date = dateFormat.format(Date())
            
            // Export ASR logs
            val asrFile = File(logDir, "${ASR_LOG_PREFIX}${currentSessionId}_$date$LOG_EXTENSION")
            asrFile.bufferedWriter().use { writer ->
                asrLogs.forEach { entry ->
                    writer.write(compactGson.toJson(entry.toSummaryMap()))
                    writer.newLine()
                }
            }
            
            // Export TTS logs
            val ttsFile = File(logDir, "${TTS_LOG_PREFIX}${currentSessionId}_$date$LOG_EXTENSION")
            ttsFile.bufferedWriter().use { writer ->
                ttsLogs.forEach { entry ->
                    writer.write(compactGson.toJson(entry.toSummaryMap()))
                    writer.newLine()
                }
            }
            
            Log.i(TAG, "Exported JSONL logs: ASR=${asrFile.absolutePath}, TTS=${ttsFile.absolutePath}")
            Pair(asrFile, ttsFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export JSONL logs: ${e.message}", e)
            Pair(null, null)
        }
    }
    
    /**
     * Get summary statistics for ASR logs
     */
    fun getAsrStatistics(): Map<String, Any> {
        if (asrLogs.isEmpty()) {
            return mapOf("count" to 0)
        }
        
        val successLogs = asrLogs.filter { it.asrStatus == ee.taltech.sherpa_asr_tts.data.models.AsrStatus.SUCCESS }
        val firstPartialLatencies = successLogs.mapNotNull { it.getFirstPartialLatencyMs() }
        val finalLatencies = successLogs.mapNotNull { it.getFinalLatencyAfterSpeechMs() }
        val totalLatencies = successLogs.mapNotNull { it.getTotalAsrLatencyMs() }
        
        return mapOf(
            "count" to asrLogs.size,
            "successCount" to successLogs.size,
            "errorCount" to asrLogs.count { it.asrStatus == ee.taltech.sherpa_asr_tts.data.models.AsrStatus.ERROR },
            "timeoutCount" to asrLogs.count { it.asrStatus == ee.taltech.sherpa_asr_tts.data.models.AsrStatus.TIMEOUT },
            "emptyCount" to asrLogs.count { it.asrStatus == ee.taltech.sherpa_asr_tts.data.models.AsrStatus.EMPTY },
            "firstPartialLatency" to mapOf(
                "min" to firstPartialLatencies.minOrNull(),
                "max" to firstPartialLatencies.maxOrNull(),
                "avg" to firstPartialLatencies.average().takeIf { !it.isNaN() },
                "median" to firstPartialLatencies.sorted().getOrNull(firstPartialLatencies.size / 2)
            ),
            "finalLatency" to mapOf(
                "min" to finalLatencies.minOrNull(),
                "max" to finalLatencies.maxOrNull(),
                "avg" to finalLatencies.average().takeIf { !it.isNaN() },
                "median" to finalLatencies.sorted().getOrNull(finalLatencies.size / 2)
            ),
            "totalLatency" to mapOf(
                "min" to totalLatencies.minOrNull(),
                "max" to totalLatencies.maxOrNull(),
                "avg" to totalLatencies.average().takeIf { !it.isNaN() },
                "median" to totalLatencies.sorted().getOrNull(totalLatencies.size / 2)
            )
        )
    }
    
    /**
     * Get summary statistics for TTS logs
     */
    fun getTtsStatistics(): Map<String, Any> {
        if (ttsLogs.isEmpty()) {
            return mapOf("count" to 0)
        }
        
        val successLogs = ttsLogs.filter { it.ttsStatus == ee.taltech.sherpa_asr_tts.data.models.TtsStatus.SUCCESS }
        val startLatencies = successLogs.mapNotNull { it.getTtsStartLatencyMs() }
        val playbackDurations = successLogs.mapNotNull { it.getPlaybackDurationMs() }
        val totalTimes = successLogs.mapNotNull { it.getTotalTtsTimeMs() }
        val charsPerSec = successLogs.mapNotNull { it.getCharsPerSecond() }
        
        return mapOf(
            "count" to ttsLogs.size,
            "successCount" to successLogs.size,
            "errorCount" to ttsLogs.count { it.ttsStatus == ee.taltech.sherpa_asr_tts.data.models.TtsStatus.ERROR },
            "interruptedCount" to ttsLogs.count { it.ttsStatus == ee.taltech.sherpa_asr_tts.data.models.TtsStatus.INTERRUPTED },
            "startLatency" to mapOf(
                "min" to startLatencies.minOrNull(),
                "max" to startLatencies.maxOrNull(),
                "avg" to startLatencies.average().takeIf { !it.isNaN() },
                "median" to startLatencies.sorted().getOrNull(startLatencies.size / 2)
            ),
            "playbackDuration" to mapOf(
                "min" to playbackDurations.minOrNull(),
                "max" to playbackDurations.maxOrNull(),
                "avg" to playbackDurations.average().takeIf { !it.isNaN() },
                "median" to playbackDurations.sorted().getOrNull(playbackDurations.size / 2)
            ),
            "totalTime" to mapOf(
                "min" to totalTimes.minOrNull(),
                "max" to totalTimes.maxOrNull(),
                "avg" to totalTimes.average().takeIf { !it.isNaN() },
                "median" to totalTimes.sorted().getOrNull(totalTimes.size / 2)
            ),
            "charsPerSecond" to mapOf(
                "min" to charsPerSec.minOrNull(),
                "max" to charsPerSec.maxOrNull(),
                "avg" to charsPerSec.average().takeIf { !it.isNaN() }
            )
        )
    }
    
    /**
     * Print summary to logcat
     */
    fun printSummary() {
        Log.i(TAG, "=== Pipeline Log Summary ===")
        Log.i(TAG, "Session: $currentSessionId")
        Log.i(TAG, "ASR Statistics: ${compactGson.toJson(getAsrStatistics())}")
        Log.i(TAG, "TTS Statistics: ${compactGson.toJson(getTtsStatistics())}")
        Log.i(TAG, "============================")
    }
}
