package ee.taltech.sherpa_asr_tts.data.mapper

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatMessageEntity
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatSessionEntity
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.ChatSession
import ee.taltech.sherpa_asr_tts.data.models.ToolCall
import java.util.UUID

/**
 * Mappers for converting between domain models and database entities
 */
object ChatMappers {
    
    private val gson = Gson()
    
    // ==================== ChatMessage Mappers ====================
    
    /**
     * Convert ChatMessage domain model to ChatMessageEntity for database storage
     */
    fun ChatMessage.toEntity(
        sessionId: String,
        orderIndex: Int,
        timestamp: Long = System.currentTimeMillis(),
        id: String = UUID.randomUUID().toString()
    ): ChatMessageEntity {
        return ChatMessageEntity(
            id = id,
            sessionId = sessionId,
            role = this.role,
            content = this.content,
            toolCalls = this.toolCalls?.let { gson.toJson(it) },
            toolCallId = this.toolCallId,
            name = this.name,
            timestamp = timestamp,
            orderIndex = orderIndex
        )
    }
    
    /**
     * Convert ChatMessageEntity from database to ChatMessage domain model
     */
    fun ChatMessageEntity.toDomain(): ChatMessage {
        val toolCallsList: List<ToolCall>? = this.toolCalls?.let { json ->
            try {
                val type = object : TypeToken<List<ToolCall>>() {}.type
                gson.fromJson(json, type)
            } catch (e: Exception) {
                null
            }
        }
        
        return ChatMessage(
            role = this.role,
            content = this.content,
            toolCalls = toolCallsList,
            toolCallId = this.toolCallId,
            name = this.name
        )
    }
    
    /**
     * Convert list of ChatMessageEntity to list of ChatMessage domain models
     */
    fun List<ChatMessageEntity>.toDomainList(): List<ChatMessage> {
        return this.map { it.toDomain() }
    }
    
    /**
     * Convert list of ChatMessage to list of ChatMessageEntity
     */
    fun List<ChatMessage>.toEntityList(
        sessionId: String,
        startOrderIndex: Int = 0,
        timestamp: Long = System.currentTimeMillis()
    ): List<ChatMessageEntity> {
        return this.mapIndexed { index, message ->
            message.toEntity(
                sessionId = sessionId,
                orderIndex = startOrderIndex + index,
                timestamp = timestamp
            )
        }
    }
    
    // ==================== ChatSession Mappers ====================
    
    /**
     * Convert ChatSessionEntity to ChatSession domain model
     */
    fun ChatSessionEntity.toDomain(
        lastMessagePreview: String? = null,
        messageCount: Int = 0
    ): ChatSession {
        return ChatSession(
            id = this.id,
            userId = this.userId,
            title = this.title,
            createdAt = this.createdAt,
            lastUpdatedAt = this.lastUpdatedAt,
            lastMessagePreview = lastMessagePreview,
            messageCount = messageCount
        )
    }
    
    /**
     * Convert ChatSession domain model to ChatSessionEntity
     */
    fun ChatSession.toEntity(): ChatSessionEntity {
        return ChatSessionEntity(
            id = this.id,
            userId = this.userId,
            title = this.title,
            createdAt = this.createdAt,
            lastUpdatedAt = this.lastUpdatedAt
        )
    }
    
    /**
     * Create a new ChatSessionEntity with generated ID and timestamps
     */
    fun createSessionEntity(
        userId: String,
        title: String,
        id: String = UUID.randomUUID().toString()
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        return ChatSessionEntity(
            id = id,
            userId = userId,
            title = title,
            createdAt = now,
            lastUpdatedAt = now
        )
    }
    
    // ==================== Utility Functions ====================
    
    /**
     * Generate a title from the first user message
     * Takes the first 50 characters or up to the first newline
     */
    fun generateTitleFromMessage(content: String): String {
        val trimmed = content.trim()
        val firstLine = trimmed.split("\n").first()
        return if (firstLine.length > 50) {
            firstLine.take(47) + "..."
        } else {
            firstLine
        }
    }
}