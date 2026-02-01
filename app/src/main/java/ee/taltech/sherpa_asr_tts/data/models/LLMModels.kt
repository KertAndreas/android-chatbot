package ee.taltech.sherpa_asr_tts.data.models

import com.google.gson.annotations.SerializedName

/**
 * Request body for LLM chat completions API (OpenAI-compatible)
 */
data class ChatCompletionRequest(
    @SerializedName("model")
    val model: String,
    @SerializedName("messages")
    val messages: List<ChatMessage>,
    @SerializedName("tools")
    val tools: List<ToolDefinition>? = null,
    @SerializedName("tool_choice")
    val toolChoice: String? = null
)

/**
 * A single message in the chat conversation
 * Supports user, assistant, system, and tool roles
 */
data class ChatMessage(
    @SerializedName("role")
    val role: String,
    @SerializedName("content")
    val content: String?,
    @SerializedName("tool_calls")
    val toolCalls: List<ToolCall>? = null,
    @SerializedName("tool_call_id")
    val toolCallId: String? = null,
    @SerializedName("name")
    val name: String? = null
) {
    companion object {
        fun user(content: String) = ChatMessage(role = "user", content = content)
        fun assistant(content: String) = ChatMessage(role = "assistant", content = content)
        fun system(content: String) = ChatMessage(role = "system", content = content)
        fun tool(toolCallId: String, content: String, name: String? = null) = ChatMessage(
            role = "tool",
            content = content,
            toolCallId = toolCallId,
            name = name
        )
        fun assistantWithToolCalls(toolCalls: List<ToolCall>) = ChatMessage(
            role = "assistant",
            content = null,
            toolCalls = toolCalls
        )
    }
}

/**
 * Response from LLM chat completions API
 */
data class ChatCompletionResponse(
    @SerializedName("id")
    val id: String?,
    @SerializedName("object")
    val objectType: String?,
    @SerializedName("created")
    val created: Long?,
    @SerializedName("model")
    val model: String?,
    @SerializedName("choices")
    val choices: List<Choice>?,
    @SerializedName("usage")
    val usage: Usage?,
    @SerializedName("error")
    val error: ErrorResponse?
) {
    /**
     * Check if the response contains tool calls
     */
    fun hasToolCalls(): Boolean {
        return choices?.firstOrNull()?.message?.toolCalls?.isNotEmpty() == true
    }
    
    /**
     * Get the tool calls from the response
     */
    fun getToolCalls(): List<ToolCall>? {
        return choices?.firstOrNull()?.message?.toolCalls
    }
    
    /**
     * Get the assistant message content
     */
    fun getContent(): String? {
        return choices?.firstOrNull()?.message?.content
    }
}

/**
 * A choice in the completion response
 */
data class Choice(
    @SerializedName("index")
    val index: Int?,
    @SerializedName("message")
    val message: ChatMessage?,
    @SerializedName("finish_reason")
    val finishReason: String?
)

/**
 * Token usage information
 */
data class Usage(
    @SerializedName("prompt_tokens")
    val promptTokens: Int?,
    @SerializedName("completion_tokens")
    val completionTokens: Int?,
    @SerializedName("total_tokens")
    val totalTokens: Int?
)

/**
 * Error response from the API
 */
data class ErrorResponse(
    @SerializedName("message")
    val message: String?,
    @SerializedName("type")
    val type: String?,
    @SerializedName("param")
    val param: String?,
    @SerializedName("code")
    val code: String?
)

// ==================== Tool Calling Models ====================

/**
 * Tool definition for the API request
 */
data class ToolDefinition(
    @SerializedName("type")
    val type: String = "function",
    @SerializedName("function")
    val function: FunctionDefinition
)

/**
 * Function definition within a tool
 */
data class FunctionDefinition(
    @SerializedName("name")
    val name: String,
    @SerializedName("description")
    val description: String,
    @SerializedName("parameters")
    val parameters: Map<String, Any>
)

/**
 * A tool call requested by the assistant
 */
data class ToolCall(
    @SerializedName("id")
    val id: String,
    @SerializedName("type")
    val type: String,
    @SerializedName("function")
    val function: FunctionCall
)

/**
 * The function call details within a tool call
 */
data class FunctionCall(
    @SerializedName("name")
    val name: String,
    @SerializedName("arguments")
    val arguments: String // JSON string of arguments
)

/**
 * Result of executing a tool
 */
data class ToolExecutionResult(
    val toolCallId: String,
    val success: Boolean,
    val content: String,
    val functionName: String
)

/**
 * Arguments for fetch_web_content tool
 */
data class FetchWebContentArgs(
    val url: String
)

/**
 * Arguments for search_web tool
 */
data class SearchWebArgs(
    val query: String
)

/**
 * Search result item
 */
data class SearchResult(
    val title: String,
    val url: String,
    val snippet: String
)