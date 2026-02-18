package ee.taltech.sherpa_asr_tts.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// Extension property for DataStore
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "session_prefs")

/**
 * Manages user session state using DataStore
 */
class SessionManager(private val context: Context) {
    
    companion object {
        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("display_name")
        
        @Volatile
        private var INSTANCE: SessionManager? = null
        
        fun getInstance(context: Context): SessionManager {
            return INSTANCE ?: synchronized(this) {
                val instance = SessionManager(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
    
    /**
     * Flow that emits true if a user is logged in
     */
    val isLoggedIn: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[KEY_USER_ID] != null
        }
    
    /**
     * Flow that emits the current user ID if logged in
     */
    val currentUserId: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[KEY_USER_ID]
        }
    
    /**
     * Flow that emits the current username if logged in
     */
    val currentUsername: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[KEY_USERNAME]
        }
    
    /**
     * Flow that emits the current display name if logged in
     */
    val currentDisplayName: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[KEY_DISPLAY_NAME]
        }
    
    /**
     * Save user session data after successful login
     */
    suspend fun login(userId: String, username: String, displayName: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_USER_ID] = userId
            preferences[KEY_USERNAME] = username
            preferences[KEY_DISPLAY_NAME] = displayName
        }
    }
    
    /**
     * Clear session data on logout
     */
    suspend fun logout() {
        context.dataStore.edit { preferences ->
            preferences.remove(KEY_USER_ID)
            preferences.remove(KEY_USERNAME)
            preferences.remove(KEY_DISPLAY_NAME)
        }
    }
    
    /**
     * Get current user ID synchronously (blocking)
     * Use with caution - prefer the Flow version
     */
    suspend fun getCurrentUserIdOnce(): String? {
        return context.dataStore.data.first()[KEY_USER_ID]
    }
    
    /**
     * Check if user is logged in synchronously (blocking)
     * Use with caution - prefer the Flow version
     */
    suspend fun isLoggedInOnce(): Boolean {
        return context.dataStore.data.first()[KEY_USER_ID] != null
    }
}