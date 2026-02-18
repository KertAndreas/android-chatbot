package ee.taltech.sherpa_asr_tts.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatSessionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for ChatSession operations
 */
@Dao
interface ChatSessionDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ChatSessionEntity)
    
    @Update
    suspend fun update(session: ChatSessionEntity)
    
    @Query("SELECT * FROM chat_sessions WHERE user_id = :userId ORDER BY last_updated_at DESC")
    fun getSessionsForUser(userId: String): Flow<List<ChatSessionEntity>>
    
    @Query("SELECT * FROM chat_sessions WHERE user_id = :userId ORDER BY last_updated_at DESC")
    suspend fun getSessionsForUserOnce(userId: String): List<ChatSessionEntity>
    
    @Query("SELECT * FROM chat_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ChatSessionEntity?
    
    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteById(id: String)
    
    @Query("UPDATE chat_sessions SET last_updated_at = :timestamp WHERE id = :id")
    suspend fun updateTimestamp(id: String, timestamp: Long)
    
    @Query("UPDATE chat_sessions SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: String, title: String)
    
    @Query("SELECT COUNT(*) FROM chat_sessions WHERE user_id = :userId")
    suspend fun countByUserId(userId: String): Int
}