package ee.taltech.sherpa_asr_tts.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ee.taltech.sherpa_asr_tts.data.local.entity.UserEntity

/**
 * Data Access Object for User operations
 */
@Dao
interface UserDao {
    
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity)
    
    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getByUsername(username: String): UserEntity?
    
    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserEntity?
    
    @Query("UPDATE users SET last_login_at = :timestamp WHERE id = :id")
    suspend fun updateLastLogin(id: String, timestamp: Long)
    
    @Query("DELETE FROM users WHERE id = :id")
    suspend fun deleteById(id: String)
    
    @Query("SELECT COUNT(*) FROM users WHERE username = :username")
    suspend fun countByUsername(username: String): Int
}