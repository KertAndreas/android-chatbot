package ee.taltech.sherpa_asr_tts.data.models

/**
 * Domain model representing a user
 */
data class User(
    val id: String,
    val username: String,
    val displayName: String
)