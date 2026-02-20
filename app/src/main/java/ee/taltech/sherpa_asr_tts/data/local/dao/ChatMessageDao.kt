package ee.taltech.sherpa_asr_tts.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for ChatMessage operations
 */
@Dao
interface ChatMessageDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<ChatMessageEntity>)
    
    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY order_index ASC")
    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>
    
    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY order_index ASC")
    suspend fun getMessagesForSessionOnce(sessionId: String): List<ChatMessageEntity>
    
    @Query("DELETE FROM chat_messages WHERE session_id = :sessionId")
    suspend fun deleteBySessionId(sessionId: String)
    
    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteById(id: String)
    
    @Query("SELECT MAX(order_index) FROM chat_messages WHERE session_id = :sessionId")
    suspend fun getMaxOrderIndex(sessionId: String): Int?
    
    @Query("SELECT COUNT(*) FROM chat_messages WHERE session_id = :sessionId")
    suspend fun countBySessionId(sessionId: String): Int
    
    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY order_index DESC LIMIT 1")
    suspend fun getLastMessage(sessionId: String): ChatMessageEntity?
}