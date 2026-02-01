package ee.taltech.sherpa_asr_tts.service

import android.util.Log
import com.google.gson.Gson
import ee.taltech.sherpa_asr_tts.data.models.FetchWebContentArgs
import ee.taltech.sherpa_asr_tts.data.models.SearchWebArgs
import ee.taltech.sherpa_asr_tts.data.models.ToolCall
import ee.taltech.sherpa_asr_tts.data.models.ToolExecutionResult
import ee.taltech.sherpa_asr_tts.service.WebFetchService

/**
 * Service responsible for executing tool calls from the LLM
 */
class ToolExecutor {
    
    private val webFetchService = WebFetchService()
    private val gson = Gson()
    
    companion object {
        private const val TAG = "ToolExecutor"
        const val TOOL_FETCH_WEB_CONTENT = "fetch_web_content"
        const val TOOL_SEARCH_WEB = "search_web"
    }
    
    /**
     * Execute a tool call and return the result
     *
     * @param toolCall The tool call to execute
     * @return The result of executing the tool
     */
    suspend fun execute(toolCall: ToolCall): ToolExecutionResult {
        Log.d(TAG, "execute() called with toolCall: id=${toolCall.id}, function=${toolCall.function.name}, arguments=${toolCall.function.arguments}")
        return when (toolCall.function.name) {
            TOOL_SEARCH_WEB -> executeSearchWeb(toolCall)
            TOOL_FETCH_WEB_CONTENT -> executeFetchWebContent(toolCall)
            else -> ToolExecutionResult(
                toolCallId = toolCall.id,
                success = false,
                content = "Unknown tool: ${toolCall.function.name}. Available tools: $TOOL_SEARCH_WEB, $TOOL_FETCH_WEB_CONTENT",
                functionName = toolCall.function.name
            )
        }
    }
    
    /**
     * Execute multiple tool calls
     * 
     * @param toolCalls List of tool calls to execute
     * @return List of results for each tool call
     */
    suspend fun executeAll(toolCalls: List<ToolCall>): List<ToolExecutionResult> {
        return toolCalls.map { execute(it) }
    }
    
    /**
     * Execute the fetch_web_content tool
     */
    private suspend fun executeFetchWebContent(toolCall: ToolCall): ToolExecutionResult {
        Log.d(TAG, "executeFetchWebContent() called with toolCallId=${toolCall.id}, arguments=${toolCall.function.arguments}")
        return try {
            // Parse the arguments
            val args = gson.fromJson(toolCall.function.arguments, FetchWebContentArgs::class.java)
            Log.d(TAG, "executeFetchWebContent() parsed args: url=${args?.url}")
            
            if (args?.url.isNullOrBlank()) {
                return ToolExecutionResult(
                    toolCallId = toolCall.id,
                    success = false,
                    content = "Error: URL is required but was not provided",
                    functionName = toolCall.function.name
                )
            }
            
            // Fetch the web content
            val result = webFetchService.fetchContent(args.url)
            
            result.fold(
                onSuccess = { content ->
                    ToolExecutionResult(
                        toolCallId = toolCall.id,
                        success = true,
                        content = content,
                        functionName = toolCall.function.name
                    )
                },
                onFailure = { error ->
                    ToolExecutionResult(
                        toolCallId = toolCall.id,
                        success = false,
                        content = "Failed to fetch web content: ${error.message}",
                        functionName = toolCall.function.name
                    )
                }
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolCallId = toolCall.id,
                success = false,
                content = "Error parsing tool arguments: ${e.message}",
                functionName = toolCall.function.name
            )
        }
    }
    
    /**
     * Execute the search_web tool
     */
    private suspend fun executeSearchWeb(toolCall: ToolCall): ToolExecutionResult {
        Log.d(TAG, "executeSearchWeb() called with toolCallId=${toolCall.id}, arguments=${toolCall.function.arguments}")
        return try {
            // Parse the arguments
            val args = gson.fromJson(toolCall.function.arguments, SearchWebArgs::class.java)
            Log.d(TAG, "executeSearchWeb() parsed args: query=${args?.query}")
            
            if (args?.query.isNullOrBlank()) {
                return ToolExecutionResult(
                    toolCallId = toolCall.id,
                    success = false,
                    content = "Error: Search query is required but was not provided",
                    functionName = toolCall.function.name
                )
            }
            
            // Search the web
            val result = webFetchService.searchWeb(args.query)
            
            result.fold(
                onSuccess = { searchResults ->
                    // Format the results
                    val formattedResults = webFetchService.formatSearchResults(searchResults)
                    
                    // Fetch detailed content from top result for more accurate information
                    val topContent = webFetchService.fetchTopResultContent(searchResults)
                    val combinedContent = buildString {
                        appendLine(formattedResults)
                        appendLine()
                        appendLine("Detailed information from top result:")
                        appendLine(topContent.take(4000)) // Limit to avoid overwhelming
                    }
                    
                    ToolExecutionResult(
                        toolCallId = toolCall.id,
                        success = true,
                        content = combinedContent,
                        functionName = toolCall.function.name
                    )
                },
                onFailure = { error ->
                    ToolExecutionResult(
                        toolCallId = toolCall.id,
                        success = false,
                        content = "Failed to search the web: ${error.message}",
                        functionName = toolCall.function.name
                    )
                }
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolCallId = toolCall.id,
                success = false,
                content = "Error parsing tool arguments: ${e.message}",
                functionName = toolCall.function.name
            )
        }
    }
}