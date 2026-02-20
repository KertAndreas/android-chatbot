package ee.taltech.sherpa_asr_tts.data.repository

import ee.taltech.sherpa_asr_tts.data.local.dao.ChatMessageDao
import ee.taltech.sherpa_asr_tts.data.local.dao.ChatSessionDao
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatSessionEntity
import ee.taltech.sherpa_asr_tts.data.mapper.ChatMappers
import ee.taltech.sherpa_asr_tts.data.mapper.ChatMappers.toDomain
import ee.taltech.sherpa_asr_tts.data.mapper.ChatMappers.toDomainList
import ee.taltech.sherpa_asr_tts.data.mapper.ChatMappers.toEntity
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.ChatSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Repository for managing chat sessions and messages
 */
class ChatRepository(
    private val chatSessionDao: ChatSessionDao,
    private val chatMessageDao: ChatMessageDao
) {
    
    // ==================== Session Operations ====================
    
    /**
     * Create a new chat session for a user
     * @param userId The user's ID
     * @param title Optional title for the session (will be auto-generated from first message if null)
     * @return The created session
     */
    suspend fun createSession(userId: String, title: String = "New Chat"): ChatSession {
        val sessionEntity = ChatMappers.createSessionEntity(
            userId = userId,
            title = title
        )
        chatSessionDao.insert(sessionEntity)
        return sessionEntity.toDomain()
    }
    
    /**
     * Get all sessions for a user as a Flow
     * Includes last message preview and message count for each session
     */
    fun getSessionsForUser(userId: String): Flow<List<ChatSession>> {
        return chatSessionDao.getSessionsForUser(userId).map { sessions ->
            sessions.map { sessionEntity ->
                val lastMessage = chatMessageDao.getLastMessage(sessionEntity.id)
                val messageCount = chatMessageDao.countBySessionId(sessionEntity.id)
                sessionEntity.toDomain(
                    lastMessagePreview = lastMessage?.content?.take(100),
                    messageCount = messageCount
                )
            }
        }
    }
    
    /**
     * Get all sessions for a user (one-time fetch)
     */
    suspend fun getSessionsForUserOnce(userId: String): List<ChatSession> {
        val sessions = chatSessionDao.getSessionsForUserOnce(userId)
        return sessions.map { sessionEntity ->
            val lastMessage = chatMessageDao.getLastMessage(sessionEntity.id)
            val messageCount = chatMessageDao.countBySessionId(sessionEntity.id)
            sessionEntity.toDomain(
                lastMessagePreview = lastMessage?.content?.take(100),
                messageCount = messageCount
            )
        }
    }
    
    /**
     * Get a specific session by ID
     */
    suspend fun getSessionById(sessionId: String): ChatSession? {
        val sessionEntity = chatSessionDao.getById(sessionId) ?: return null
        val lastMessage = chatMessageDao.getLastMessage(sessionId)
        val messageCount = chatMessageDao.countBySessionId(sessionId)
        return sessionEntity.toDomain(
            lastMessagePreview = lastMessage?.content?.take(100),
            messageCount = messageCount
        )
    }
    
    /**
     * Delete a session (cascade will delete messages)
     */
    suspend fun deleteSession(sessionId: String) {
        chatSessionDao.deleteById(sessionId)
    }
    
    /**
     * Update session timestamp to current time
     */
    suspend fun updateSessionTimestamp(sessionId: String) {
        chatSessionDao.updateTimestamp(sessionId, System.currentTimeMillis())
    }
    
    /**
     * Update session title
     */
    suspend fun updateSessionTitle(sessionId: String, title: String) {
        chatSessionDao.updateTitle(sessionId, title)
    }
    
    /**
     * Get number of sessions for a user
     */
    suspend fun getSessionCountForUser(userId: String): Int {
        return chatSessionDao.countByUserId(userId)
    }
    
    // ==================== Message Operations ====================
    
    /**
     * Save a single message to a session
     * @return The assigned order index for the message
     */
    suspend fun saveMessage(sessionId: String, message: ChatMessage): Int {
        val currentMaxOrder = chatMessageDao.getMaxOrderIndex(sessionId) ?: -1
        val newOrderIndex = currentMaxOrder + 1
        
        val messageEntity = message.toEntity(
            sessionId = sessionId,
            orderIndex = newOrderIndex
        )
        chatMessageDao.insert(messageEntity)
        
        // Update session timestamp
        updateSessionTimestamp(sessionId)
        
        // Auto-generate title from first user message if title is still default
        if (newOrderIndex == 0 && message.role == "user" && message.content != null) {
            val session = chatSessionDao.getById(sessionId)
            if (session != null && session.title == "New Chat") {
                val generatedTitle = ChatMappers.generateTitleFromMessage(message.content)
                updateSessionTitle(sessionId, generatedTitle)
            }
        }
        
        return newOrderIndex
    }
    
    /**
     * Save multiple messages to a session
     */
    suspend fun saveMessages(sessionId: String, messages: List<ChatMessage>) {
        if (messages.isEmpty()) return
        
        val currentMaxOrder = chatMessageDao.getMaxOrderIndex(sessionId) ?: -1
        
        val messageEntities = messages.mapIndexed { index, message ->
            message.toEntity(
                sessionId = sessionId,
                orderIndex = currentMaxOrder + 1 + index
            )
        }
        chatMessageDao.insertAll(messageEntities)
        
        // Update session timestamp
        updateSessionTimestamp(sessionId)
        
        // Auto-generate title from first user message if this is the first batch
        if (currentMaxOrder == -1) {
            val firstUserMessage = messages.firstOrNull { it.role == "user" && it.content != null }
            if (firstUserMessage?.content != null) {
                val session = chatSessionDao.getById(sessionId)
                if (session != null && session.title == "New Chat") {
                    val generatedTitle = ChatMappers.generateTitleFromMessage(firstUserMessage.content)
                    updateSessionTitle(sessionId, generatedTitle)
                }
            }
        }
    }
    
    /**
     * Get messages for a session as a Flow
     */
    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessage>> {
        return chatMessageDao.getMessagesForSession(sessionId).map { entities ->
            entities.toDomainList()
        }
    }
    
    /**
     * Get messages for a session (one-time fetch)
     */
    suspend fun getMessagesForSessionOnce(sessionId: String): List<ChatMessage> {
        return chatMessageDao.getMessagesForSessionOnce(sessionId).toDomainList()
    }
    
    /**
     * Delete all messages in a session
     */
    suspend fun clearSessionMessages(sessionId: String) {
        chatMessageDao.deleteBySessionId(sessionId)
    }
    
    /**
     * Get number of messages in a session
     */
    suspend fun getMessageCountForSession(sessionId: String): Int {
        return chatMessageDao.countBySessionId(sessionId)
    }
    
    /**
     * Get the last message in a session
     */
    suspend fun getLastMessage(sessionId: String): ChatMessage? {
        return chatMessageDao.getLastMessage(sessionId)?.toDomain()
    }
    
    // ==================== Combined Operations ====================
    
    /**
     * Create or resume a session for a user
     * If the user has no sessions, creates a new one
     * Otherwise returns the most recently updated session
     */
    suspend fun getOrCreateActiveSession(userId: String): ChatSession {
        val existingSessions = chatSessionDao.getSessionsForUserOnce(userId)
        
        return if (existingSessions.isEmpty()) {
            createSession(userId)
        } else {
            val latestSession = existingSessions.first() // Already sorted by last_updated_at DESC
            latestSession.toDomain(
                lastMessagePreview = chatMessageDao.getLastMessage(latestSession.id)?.content?.take(100),
                messageCount = chatMessageDao.countBySessionId(latestSession.id)
            )
        }
    }
    
    /**
     * Start a new session for a user (always creates a new one)
     */
    suspend fun startNewSession(userId: String): ChatSession {
        return createSession(userId)
    }
}