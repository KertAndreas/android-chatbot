package ee.taltech.sherpa_asr_tts

import android.app.Application
import ee.taltech.sherpa_asr_tts.data.local.AppDatabase
import ee.taltech.sherpa_asr_tts.data.repository.ChatRepository
import ee.taltech.sherpa_asr_tts.data.repository.UserRepository
import ee.taltech.sherpa_asr_tts.data.session.SessionManager

/**
 * Application class for initializing singletons
 */
class SherpaApplication : Application() {
    
    // Lazy initialization of database
    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }
    
    // Lazy initialization of session manager
    val sessionManager: SessionManager by lazy {
        SessionManager.getInstance(this)
    }
    
    // Lazy initialization of user repository
    val userRepository: UserRepository by lazy {
        UserRepository(database.userDao(), sessionManager)
    }
    
    // Lazy initialization of chat repository
    val chatRepository: ChatRepository by lazy {
        ChatRepository(database.chatSessionDao(), database.chatMessageDao())
    }
    
    companion object {
        private lateinit var instance: SherpaApplication
        
        fun getInstance(): SherpaApplication = instance
    }
    
    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}