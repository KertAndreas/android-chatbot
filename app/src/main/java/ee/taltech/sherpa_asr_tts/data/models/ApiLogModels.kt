package ee.taltech.sherpa_asr_tts.data.models

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Represents a single API request/response log entry
 */
data class ApiLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val request: ChatCompletionRequest,
    val requestJson: String,
    val response: ChatCompletionResponse? = null,
    val responseJson: String? = null,
    val error: String? = null,
    val durationMs: Long = 0
) {
    /**
     * Formatted timestamp for display (HH:mm:ss.SSS)
     */
    val formattedTimestamp: String
        get() = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
            .format(Date(timestamp))
    
    /**
     * Formatted date and time for display
     */
    val formattedDateTime: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(timestamp))
    
    /**
     * Whether the request was successful
     */
    val isSuccess: Boolean
        get() = response != null && error == null
    
    /**
     * Number of messages in the request
     */
    val messageCount: Int
        get() = request.messages.size
    
    /**
     * Whether the response contains tool calls
     */
    val hasToolCalls: Boolean
        get() = response?.hasToolCalls() == true
    
    /**
     * Get tool calls from response if any
     */
    val toolCalls: List<ToolCall>?
        get() = response?.getToolCalls()
    
    /**
     * Number of tools defined in the request
     */
    val toolCount: Int
        get() = request.tools?.size ?: 0
    
    /**
     * Formatted token usage string
     */
    val tokenUsage: String?
        get() = response?.usage?.let { usage ->
            val prompt = usage.promptTokens ?: 0
            val completion = usage.completionTokens ?: 0
            val total = usage.totalTokens ?: 0
            "$prompt + $completion = $total tokens"
        }
    
    /**
     * Get the assistant's response content
     */
    val responseContent: String?
        get() = response?.getContent()
    
    /**
     * Get a short preview of the first user message
     */
    val userMessagePreview: String
        get() {
            val userMessage = request.messages.find { it.role == "user" }
            return userMessage?.content?.take(100)?.let {
                if (userMessage.content?.length ?: 0 > 100) "$it..." else it
            } ?: "(no user message)"
        }
}