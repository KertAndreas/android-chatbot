package ee.taltech.sherpa_asr_tts.data.models

/**
 * Domain model representing a chat session
 */
data class ChatSession(
    val id: String,
    val userId: String,
    val title: String,
    val createdAt: Long,
    val lastUpdatedAt: Long,
    val lastMessagePreview: String? = null,
    val messageCount: Int = 0
)