package ee.taltech.sherpa_asr_tts.data.repository

import androidx.compose.runtime.mutableStateListOf
import ee.taltech.sherpa_asr_tts.data.models.ApiLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory repository for storing API request/response logs
 * Singleton pattern - logs persist for the lifetime of the app process
 */
object ApiLogRepository {
    
    private val _logs = mutableStateListOf<ApiLogEntry>()
    
    /**
     * Observable list of all log entries, most recent first
     */
    val logs: List<ApiLogEntry>
        get() = _logs.toList()
    
    /**
     * StateFlow for observing log count changes
     */
    private val _logCount = MutableStateFlow(0)
    val logCount: StateFlow<Int> = _logCount.asStateFlow()
    
    /**
     * Add a new log entry (added at the beginning for most recent first)
     */
    fun addLog(entry: ApiLogEntry) {
        _logs.add(0, entry)
        _logCount.value = _logs.size
    }
    
    /**
     * Update an existing log entry by ID
     * Useful for updating with response data after the request completes
     */
    fun updateLog(id: String, update: (ApiLogEntry) -> ApiLogEntry) {
        val index = _logs.indexOfFirst { it.id == id }
        if (index != -1) {
            _logs[index] = update(_logs[index])
        }
    }
    
    /**
     * Get a specific log entry by ID
     */
    fun getLog(id: String): ApiLogEntry? {
        return _logs.find { it.id == id }
    }
    
    /**
     * Clear all logs
     */
    fun clearLogs() {
        _logs.clear()
        _logCount.value = 0
    }
    
    /**
     * Get the total number of logs
     */
    fun getLogCount(): Int = _logs.size
    
    /**
     * Get only successful logs
     */
    fun getSuccessfulLogs(): List<ApiLogEntry> {
        return _logs.filter { it.isSuccess }
    }
    
    /**
     * Get only failed logs
     */
    fun getFailedLogs(): List<ApiLogEntry> {
        return _logs.filter { !it.isSuccess }
    }
}