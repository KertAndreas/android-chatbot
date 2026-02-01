package ee.taltech.sherpa_asr_tts.service

import ee.taltech.sherpa_asr_tts.data.models.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Service for fetching and parsing web content from URLs
 * Also provides web search functionality
 */
class WebFetchService {
    
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    
    companion object {
        private const val MAX_CONTENT_LENGTH = 8000 // Characters to avoid overwhelming LLM context
        private const val MAX_SEARCH_RESULTS = 5 // Number of search results to return
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
    
    /**
     * Fetch and extract readable text content from a URL
     * 
     * @param url The URL to fetch content from
     * @return Result containing the extracted text or an error
     */
    suspend fun fetchContent(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Validate URL
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return@withContext Result.failure(
                    Exception("Invalid URL: must start with http:// or https://")
                )
            }
            
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.5")
                .get()
                .build()
            
            val response = client.newCall(request).execute()
            
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    Exception("HTTP error ${response.code}: ${response.message}")
                )
            }
            
            val html = response.body?.string()
            
            if (html.isNullOrBlank()) {
                return@withContext Result.failure(Exception("Empty response from server"))
            }
            
            // Parse HTML and extract text using Jsoup
            val extractedText = extractTextFromHtml(html, url)
            
            Result.success(extractedText)
            
        } catch (e: Exception) {
            Result.failure(Exception("Failed to fetch content: ${e.message}"))
        }
    }
    
    /**
     * Extract readable text from HTML content
     */
    private fun extractTextFromHtml(html: String, url: String): String {
        val doc = Jsoup.parse(html)
        doc.setBaseUri(url)
        
        // Remove non-content elements
        doc.select("script, style, nav, footer, header, aside, iframe, noscript, form, button, input, select, textarea").remove()
        doc.select("[hidden], [style*=display:none], [style*=visibility:hidden]").remove()
        doc.select(".advertisement, .ad, .ads, .sidebar, .menu, .navigation, .nav, .footer, .header").remove()
        
        // Get the title
        val title = doc.title().takeIf { it.isNotBlank() } ?: "Untitled"
        
        // Try to find the main content
        val mainContent = doc.selectFirst("article, main, [role=main], .content, .post, .article, #content, #main")
        
        val bodyText = if (mainContent != null) {
            mainContent.text()
        } else {
            // Fall back to body text
            doc.body()?.text() ?: ""
        }
        
        // Clean up the text
        val cleanedText = bodyText
            .replace(Regex("\\s+"), " ")
            .trim()
        
        // Build the result with title
        val result = buildString {
            appendLine("Title: $title")
            appendLine()
            appendLine("Content:")
            append(cleanedText)
        }
        
        // Truncate if too long
        return if (result.length > MAX_CONTENT_LENGTH) {
            result.take(MAX_CONTENT_LENGTH) + "\n\n...[Content truncated due to length]"
        } else {
            result
        }
    }
    
    /**
     * Search the web using DuckDuckGo HTML interface
     *
     * @param query The search query
     * @return Result containing list of search results or an error
     */
    suspend fun searchWeb(query: String): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
            try {
                if (query.isBlank()) {
                    return@withContext Result.failure(Exception("Search query cannot be empty"))
                }
                
                // Encode the query for URL
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val searchUrl = "https://html.duckduckgo.com/html/?q=$encodedQuery"
                
                val request = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .get()
                    .build()
                
                val response = client.newCall(request).execute()
                
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("Search failed with HTTP ${response.code}: ${response.message}")
                    )
                }
                
                val html = response.body?.string()
                
                if (html.isNullOrBlank()) {
                    return@withContext Result.failure(Exception("Empty search response"))
                }
                
                // Parse search results
                val results = parseSearchResults(html)
                
                if (results.isEmpty()) {
                    return@withContext Result.failure(Exception("No search results found"))
                }
                
                Result.success(results.take(MAX_SEARCH_RESULTS))
                
            } catch (e: Exception) {
                Result.failure(Exception("Search failed: ${e.message}"))
            }
        }
        
        /**
         * Parse search results from DuckDuckGo HTML response
         */
        private fun parseSearchResults(html: String): List<SearchResult> {
            val doc = Jsoup.parse(html)
            val results = mutableListOf<SearchResult>()
            
            // DuckDuckGo HTML results are in .result elements
            val resultElements = doc.select(".result")
            
            for (element in resultElements) {
                try {
                    // Extract title and URL
                    val titleElement = element.selectFirst(".result__a")
                    val title = titleElement?.text() ?: continue
                    val url = titleElement.attr("href") ?: continue
                    
                    // Extract snippet
                    val snippetElement = element.selectFirst(".result__snippet")
                    val snippet = snippetElement?.text() ?: ""
                    
                    // Clean up the URL (DuckDuckGo uses redirect URLs)
                    val cleanUrl = extractRealUrl(url)
                    
                    if (title.isNotBlank() && cleanUrl.isNotBlank()) {
                        results.add(SearchResult(title, cleanUrl, snippet))
                    }
                } catch (e: Exception) {
                    // Skip malformed results
                    continue
                }
            }
            
        return results
    }
    
    /**
     * Extract real URL from DuckDuckGo redirect URL
     */
    private fun extractRealUrl(duckDuckUrl: String): String {
            // DuckDuckGo URLs are like: //duckduckgo.com/l/?uddg=URL&...
            return try {
                if (duckDuckUrl.startsWith("//duckduckgo.com/l/")) {
                    val uddgStart = duckDuckUrl.indexOf("uddg=")
                    if (uddgStart != -1) {
                        val encodedUrl = duckDuckUrl.substring(uddgStart + 5).substringBefore("&")
                        java.net.URLDecoder.decode(encodedUrl, "UTF-8")
                    } else {
                        duckDuckUrl
                    }
                } else if (duckDuckUrl.startsWith("http")) {
                    duckDuckUrl
                } else {
                    "https:$duckDuckUrl"
                }
            } catch (e: Exception) {
                duckDuckUrl
            }
        }
        
        /**
         * Format search results into a readable string for the LLM
         */
        fun formatSearchResults(results: List<SearchResult>): String {
            if (results.isEmpty()) {
                return "No search results found."
            }
            
            return buildString {
                appendLine("Search Results:")
                appendLine()
                
                results.forEachIndexed { index, result ->
                    appendLine("${index + 1}. ${result.title}")
                    appendLine("   URL: ${result.url}")
                    appendLine("   ${result.snippet}")
                    if (index < results.size - 1) {
                        appendLine()
                    }
                }
            }
        }
        
        /**
         * Fetch content from the first search result for more detailed information
         */
        suspend fun fetchTopResultContent(results: List<SearchResult>): String {
            if (results.isEmpty()) return "No results to fetch content from."
            
            // Try to fetch content from the first result
            val firstResult = results.first()
            val contentResult = fetchContent(firstResult.url)
            
            return contentResult.getOrElse {
                "Could not fetch detailed content from ${firstResult.url}: ${it.message}"
            }
        }
    }