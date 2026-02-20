package ee.taltech.sherpa_asr_tts.data.models

/**
 * Sealed class representing the result of authentication operations
 */
sealed class AuthResult {
    data class Success(val user: User) : AuthResult()
    data class Error(val message: String) : AuthResult()
    object Loading : AuthResult()
    object Idle : AuthResult()
}