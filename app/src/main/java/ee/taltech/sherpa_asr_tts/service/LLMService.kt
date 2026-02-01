package ee.taltech.sherpa_asr_tts.service

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import ee.taltech.sherpa_asr_tts.BuildConfig
import ee.taltech.sherpa_asr_tts.data.SystemPrompts
import ee.taltech.sherpa_asr_tts.data.models.ApiLogEntry
import ee.taltech.sherpa_asr_tts.data.models.ChatCompletionRequest
import ee.taltech.sherpa_asr_tts.data.models.ChatCompletionResponse
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.ToolCall
import ee.taltech.sherpa_asr_tts.data.models.ToolDefinition
import ee.taltech.sherpa_asr_tts.data.repository.ApiLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Service class for interacting with the LLM API (LiteLLM/OpenAI-compatible)
 * Supports tool calling for extended capabilities
 */
class LLMService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()
    private val toolExecutor = ToolExecutor()

    private val baseUrl = BuildConfig.LLM_BASE_URL.trimEnd('/')
    private val apiKey = BuildConfig.LLM_API_KEY
    private val model = BuildConfig.LLM_MODEL

    /**
     * Send a message to the LLM and get a response (simple, without tools)
     *
     * @param userMessage The user's input message
     * @return Result containing either the LLM response or an error
     */
    suspend fun sendMessage(userMessage: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val request = ChatCompletionRequest(
                model = model,
                messages = listOf(
                    ChatMessage(role = "user", content = userMessage)
                )
            )

            val response = makeApiCall(request)
            response.fold(
                onSuccess = { chatResponse ->
                    val assistantMessage = chatResponse.getContent()
                    if (assistantMessage != null) {
                        Result.success(assistantMessage)
                    } else {
                        Result.failure(Exception("No response content from LLM"))
                    }
                },
                onFailure = { Result.failure(it) }
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Send a message with tool support
     * This method handles the complete tool calling flow automatically
     *
     * @param messages The conversation history
     * @param tools List of available tools (default: all system tools)
     * @param onToolExecution Callback when a tool is being executed (for UI updates)
     * @return Result containing the final response and updated conversation history
     */
    suspend fun sendMessageWithTools(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition> = SystemPrompts.ALL_TOOLS,
        onToolExecution: ((String) -> Unit)? = null
    ): Result<ToolCallResult> = withContext(Dispatchers.IO) {
        try {
            // Add system prompt if not present
            val messagesWithSystem = if (messages.firstOrNull()?.role != "system") {
                listOf(ChatMessage.system(SystemPrompts.TOOL_CALLING_SYSTEM_PROMPT)) + messages
            } else {
                messages
            }

            val conversationHistory = messagesWithSystem.toMutableList()
            var maxIterations = 10 // Prevent infinite loops (reduced from 100)
            var hasExecutedTools = false // Track if tools have been executed

            while (maxIterations > 0) {
                maxIterations--

                // After tools have been executed, force text response to prevent loops
                val currentToolChoice = if (hasExecutedTools) "none" else "auto"

                val request = ChatCompletionRequest(
                    model = model,
                    messages = conversationHistory,
                    tools = if (hasExecutedTools) null else tools, // Don't offer tools after execution
                    toolChoice = if (hasExecutedTools) null else currentToolChoice
                )

                val response = makeApiCall(request)

                val chatResponse = response.getOrElse {
                    return@withContext Result.failure(it)
                }

                // Check if the LLM wants to call tools
                if (chatResponse.hasToolCalls()) {
                    val toolCalls = chatResponse.getToolCalls()!!

                    // Add assistant message with tool calls to history
                    val assistantMessage = chatResponse.choices?.firstOrNull()?.message
                    if (assistantMessage != null) {
                        conversationHistory.add(assistantMessage)
                    }

                    // Execute each tool call
                    for (toolCall in toolCalls) {
                        onToolExecution?.invoke("Executing: ${toolCall.function.name}")

                        val result = toolExecutor.execute(toolCall)

                        // Add tool result to conversation
                        conversationHistory.add(
                            ChatMessage.tool(
                                toolCallId = result.toolCallId,
                                content = result.content,
                                name = result.functionName
                            )
                        )
                    }

                    // Mark that tools have been executed - next iteration will force text response
                    hasExecutedTools = true

                    // Continue the loop to get the LLM's response to tool results
                } else {
                    // No tool calls, return the final response
                    val content = chatResponse.getContent() ?: ""

                    // Add assistant response to history
                    if (content.isNotEmpty()) {
                        conversationHistory.add(ChatMessage.assistant(content))
                    }

                    return@withContext Result.success(
                        ToolCallResult(
                            response = content,
                            conversationHistory = conversationHistory
                        )
                    )
                }
            }

            // Max iterations reached
            Result.failure(Exception("Max tool call iterations reached"))

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Make the actual API call to the LLM
     * Logs both request and response to ApiLogRepository
     */
    private suspend fun makeApiCall(request: ChatCompletionRequest): Result<ChatCompletionResponse> =
        withContext(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            val logId = UUID.randomUUID().toString()
            val jsonBody = gson.toJson(request)
            val prettyJsonBody = prettyGson.toJson(request)

            // Log the request immediately
            ApiLogRepository.addLog(
                ApiLogEntry(
                    id = logId,
                    timestamp = startTime,
                    request = request,
                    requestJson = prettyJsonBody
                )
            )

            try {
                val mediaType = "application/json".toMediaType()
                val requestBody = jsonBody.toRequestBody(mediaType)

                val httpRequest = Request.Builder()
                    .url("$baseUrl/chat/completions")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(requestBody)
                    .build()

                val response = client.newCall(httpRequest).execute()
                val responseBody = response.body?.string()
                val durationMs = System.currentTimeMillis() - startTime

                if (responseBody == null) {
                    // Update log with error
                    ApiLogRepository.updateLog(logId) { entry ->
                        entry.copy(
                            error = "Empty response from server",
                            durationMs = durationMs
                        )
                    }
                    return@withContext Result.failure(Exception("Empty response from server"))
                }

                val chatResponse = gson.fromJson(responseBody, ChatCompletionResponse::class.java)
                val prettyResponseJson = prettyGson.toJson(chatResponse)

                // Check for error in response
                if (chatResponse.error != null) {
                    // Update log with API error
                    ApiLogRepository.updateLog(logId) { entry ->
                        entry.copy(
                            response = chatResponse,
                            responseJson = prettyResponseJson,
                            error = chatResponse.error.message ?: "Unknown API error",
                            durationMs = durationMs
                        )
                    }
                    return@withContext Result.failure(
                        Exception(chatResponse.error.message ?: "Unknown API error")
                    )
                }

                // Update log with successful response
                ApiLogRepository.updateLog(logId) { entry ->
                    entry.copy(
                        response = chatResponse,
                        responseJson = prettyResponseJson,
                        durationMs = durationMs
                    )
                }

                Result.success(chatResponse)

            } catch (e: Exception) {
                val durationMs = System.currentTimeMillis() - startTime

                // Update log with exception
                ApiLogRepository.updateLog(logId) { entry ->
                    entry.copy(
                        error = e.message ?: "Unknown error",
                        durationMs = durationMs
                    )
                }

                Result.failure(e)
            }
        }
}

/**
 * Result of a tool-enabled conversation
 */
data class ToolCallResult(
    val response: String,
    val conversationHistory: List<ChatMessage>
)
