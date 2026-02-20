package ee.taltech.sherpa_asr_tts.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ee.taltech.sherpa_asr_tts.data.local.dao.ChatMessageDao
import ee.taltech.sherpa_asr_tts.data.local.dao.ChatSessionDao
import ee.taltech.sherpa_asr_tts.data.local.dao.UserDao
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatMessageEntity
import ee.taltech.sherpa_asr_tts.data.local.entity.ChatSessionEntity
import ee.taltech.sherpa_asr_tts.data.local.entity.UserEntity

/**
 * Room database for the Sherpa Chat application
 */
@Database(
    entities = [
        UserEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    
    abstract fun userDao(): UserDao
    abstract fun chatSessionDao(): ChatSessionDao
    abstract fun chatMessageDao(): ChatMessageDao
    
    companion object {
        private const val DATABASE_NAME = "sherpa_chat_database"
        
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}