package ee.taltech.sherpa_asr_tts.data.repository

import at.favre.lib.crypto.bcrypt.BCrypt
import ee.taltech.sherpa_asr_tts.data.local.dao.UserDao
import ee.taltech.sherpa_asr_tts.data.local.entity.UserEntity
import ee.taltech.sherpa_asr_tts.data.models.AuthResult
import ee.taltech.sherpa_asr_tts.data.models.User
import ee.taltech.sherpa_asr_tts.data.session.SessionManager
import java.util.UUID

/**
 * Repository for user-related operations
 */
class UserRepository(
    private val userDao: UserDao,
    private val sessionManager: SessionManager
) {
    
    companion object {
        private const val MIN_USERNAME_LENGTH = 3
        private const val MIN_PASSWORD_LENGTH = 4
        private const val BCRYPT_COST = 12
    }
    
    /**
     * Register a new user
     */
    suspend fun register(
        username: String,
        password: String,
        displayName: String
    ): AuthResult {
        // Validate input
        if (username.length < MIN_USERNAME_LENGTH) {
            return AuthResult.Error("Username must be at least $MIN_USERNAME_LENGTH characters")
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return AuthResult.Error("Password must be at least $MIN_PASSWORD_LENGTH characters")
        }
        if (displayName.isBlank()) {
            return AuthResult.Error("Display name cannot be empty")
        }
        
        // Check if username already exists
        val existingUser = userDao.getByUsername(username.lowercase())
        if (existingUser != null) {
            return AuthResult.Error("Username already exists")
        }
        
        try {
            // Hash password
            val passwordHash = BCrypt.withDefaults().hashToString(BCRYPT_COST, password.toCharArray())
            
            // Create user
            val userId = UUID.randomUUID().toString()
            val currentTime = System.currentTimeMillis()
            
            val userEntity = UserEntity(
                id = userId,
                username = username.lowercase(),
                passwordHash = passwordHash,
                displayName = displayName.trim(),
                createdAt = currentTime,
                lastLoginAt = currentTime
            )
            
            userDao.insert(userEntity)
            
            // Save session
            sessionManager.login(userId, username.lowercase(), displayName.trim())
            
            return AuthResult.Success(
                User(
                    id = userId,
                    username = username.lowercase(),
                    displayName = displayName.trim()
                )
            )
        } catch (e: Exception) {
            return AuthResult.Error("Registration failed: ${e.message}")
        }
    }
    
    /**
     * Login with username and password
     */
    suspend fun login(username: String, password: String): AuthResult {
        if (username.isBlank()) {
            return AuthResult.Error("Username cannot be empty")
        }
        if (password.isBlank()) {
            return AuthResult.Error("Password cannot be empty")
        }
        
        try {
            val userEntity = userDao.getByUsername(username.lowercase())
                ?: return AuthResult.Error("Invalid username or password")
            
            // Verify password
            val result = BCrypt.verifyer().verify(password.toCharArray(), userEntity.passwordHash)
            if (!result.verified) {
                return AuthResult.Error("Invalid username or password")
            }
            
            // Update last login
            val currentTime = System.currentTimeMillis()
            userDao.updateLastLogin(userEntity.id, currentTime)
            
            // Save session
            sessionManager.login(userEntity.id, userEntity.username, userEntity.displayName)
            
            return AuthResult.Success(
                User(
                    id = userEntity.id,
                    username = userEntity.username,
                    displayName = userEntity.displayName
                )
            )
        } catch (e: Exception) {
            return AuthResult.Error("Login failed: ${e.message}")
        }
    }
    
    /**
     * Logout current user
     */
    suspend fun logout() {
        sessionManager.logout()
    }
    
    /**
     * Get current logged in user
     */
    suspend fun getCurrentUser(): User? {
        val userId = sessionManager.getCurrentUserIdOnce() ?: return null
        val userEntity = userDao.getById(userId) ?: return null
        
        return User(
            id = userEntity.id,
            username = userEntity.username,
            displayName = userEntity.displayName
        )
    }
    
    /**
     * Check if user is logged in
     */
    suspend fun isLoggedIn(): Boolean {
        return sessionManager.isLoggedInOnce()
    }
}