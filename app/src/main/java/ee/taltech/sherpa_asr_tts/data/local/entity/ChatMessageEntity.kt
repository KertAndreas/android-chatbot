package ee.taltech.sherpa_asr_tts.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entity representing a chat message in the database
 */
@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["session_id"])]
)
data class ChatMessageEntity(
    @PrimaryKey
    val id: String,
    
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    
    @ColumnInfo(name = "role")
    val role: String,
    
    @ColumnInfo(name = "content")
    val content: String?,
    
    @ColumnInfo(name = "tool_calls")
    val toolCalls: String?, // JSON serialized tool calls
    
    @ColumnInfo(name = "tool_call_id")
    val toolCallId: String?,
    
    @ColumnInfo(name = "name")
    val name: String?, // For tool messages
    
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    
    @ColumnInfo(name = "order_index")
    val orderIndex: Int
)