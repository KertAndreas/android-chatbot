package ee.taltech.sherpa_asr_tts.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ee.taltech.sherpa_asr_tts.data.models.AuthResult
import ee.taltech.sherpa_asr_tts.data.models.User
import ee.taltech.sherpa_asr_tts.data.repository.UserRepository
import ee.taltech.sherpa_asr_tts.data.session.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for authentication screens
 */
class AuthViewModel(
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    
    private val _authState = MutableStateFlow<AuthResult>(AuthResult.Idle)
    val authState: StateFlow<AuthResult> = _authState.asStateFlow()
    
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()
    
    // Flow that observes login state
    val isLoggedIn: StateFlow<Boolean> = sessionManager.isLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    
    init {
        // Check for existing session on init
        viewModelScope.launch {
            val user = userRepository.getCurrentUser()
            _currentUser.value = user
            if (user != null) {
                _authState.value = AuthResult.Success(user)
            }
        }
    }
    
    /**
     * Register a new user
     */
    fun register(
        username: String,
        password: String,
        confirmPassword: String,
        displayName: String
    ) {
        if (password != confirmPassword) {
            _authState.value = AuthResult.Error("Passwords do not match")
            return
        }
        
        viewModelScope.launch {
            _authState.value = AuthResult.Loading
            val result = userRepository.register(username, password, displayName)
            _authState.value = result
            
            if (result is AuthResult.Success) {
                _currentUser.value = result.user
            }
        }
    }
    
    /**
     * Login with username and password
     */
    fun login(username: String, password: String) {
        viewModelScope.launch {
            _authState.value = AuthResult.Loading
            val result = userRepository.login(username, password)
            _authState.value = result
            
            if (result is AuthResult.Success) {
                _currentUser.value = result.user
            }
        }
    }
    
    /**
     * Logout current user
     */
    fun logout() {
        viewModelScope.launch {
            userRepository.logout()
            _currentUser.value = null
            _authState.value = AuthResult.Idle
        }
    }
    
    /**
     * Clear any error state
     */
    fun clearError() {
        if (_authState.value is AuthResult.Error) {
            _authState.value = AuthResult.Idle
        }
    }
}