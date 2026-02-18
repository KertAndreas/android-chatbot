# MVP Architecture Plan: User-Based Chat Application

This document outlines the simplified MVP architecture for implementing user accounts and chat persistence (without behavior learning).

## Overview

Transform the current single-user application into a multi-user system where:
- Users can create accounts and log in/out
- Chat conversations are saved to a local Room database
- Users can view, resume, or delete past chats

## Simplified Database Schema

```mermaid
erDiagram
    USER ||--o{ CHAT_SESSION : has
    CHAT_SESSION ||--o{ CHAT_MESSAGE : contains

    USER {
        string id PK
        string username UK
        string passwordHash
        string displayName
        long createdAt
        long lastLoginAt
    }

    CHAT_SESSION {
        string id PK
        string userId FK
        string title
        long createdAt
        long lastUpdatedAt
    }

    CHAT_MESSAGE {
        string id PK
        string sessionId FK
        string role
        string content
        string toolCalls
        string toolCallId
        long timestamp
        int orderIndex
    }
```

## MVP Architecture

```mermaid
flowchart TB
    subgraph UI Layer
        LoginScreen[Login/Register Screen]
        ChatScreen[Chat Screen]
        HistoryScreen[Chat History Screen]
    end

    subgraph ViewModel Layer
        AuthVM[AuthViewModel]
        ChatVM[ChatViewModel]
    end

    subgraph Repository Layer
        UserRepo[UserRepository]
        ChatRepo[ChatRepository]
    end

    subgraph Data Layer
        SessionMgr[SessionManager]
        RoomDB[(Room Database)]
    end

    LoginScreen --> AuthVM
    ChatScreen --> ChatVM
    HistoryScreen --> ChatVM

    AuthVM --> UserRepo
    AuthVM --> SessionMgr
    ChatVM --> ChatRepo

    UserRepo --> RoomDB
    ChatRepo --> RoomDB
```

---

## Phase 1: Database Foundation (~2 hours)

### Objective
Set up Room database with User, ChatSession, and ChatMessage tables.

### 1.1 Add Dependencies to build.gradle.kts
```kotlin
// Room
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")
ksp("androidx.room:room-compiler:2.6.1")

// Security for password hashing
implementation("at.favre.lib:bcrypt:0.10.2")

// DataStore for session
implementation("androidx.datastore:datastore-preferences:1.1.1")
```

Also add KSP plugin:
```kotlin
plugins {
    // ... existing plugins
    alias(libs.plugins.ksp)
}
```

### 1.2 Create UserEntity
**File:** `data/local/entity/UserEntity.kt`

```kotlin
@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "username") val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_login_at") val lastLoginAt: Long
)
```

### 1.3 Create ChatSessionEntity
**File:** `data/local/entity/ChatSessionEntity.kt`

```kotlin
@Entity(
    tableName = "chat_sessions",
    foreignKeys = [ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["user_id"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_updated_at") val lastUpdatedAt: Long
)
```

### 1.4 Create ChatMessageEntity
**File:** `data/local/entity/ChatMessageEntity.kt`

```kotlin
@Entity(
    tableName = "chat_messages",
    foreignKeys = [ForeignKey(
        entity = ChatSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["session_id"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "role") val role: String,
    @ColumnInfo(name = "content") val content: String?,
    @ColumnInfo(name = "tool_calls") val toolCalls: String?, // JSON
    @ColumnInfo(name = "tool_call_id") val toolCallId: String?,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "order_index") val orderIndex: Int
)
```

### 1.5 Create UserDao
**File:** `data/local/dao/UserDao.kt`

```kotlin
@Dao
interface UserDao {
    @Insert
    suspend fun insert(user: UserEntity)
    
    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getByUsername(username: String): UserEntity?
    
    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserEntity?
    
    @Query("UPDATE users SET last_login_at = :timestamp WHERE id = :id")
    suspend fun updateLastLogin(id: String, timestamp: Long)
}
```

### 1.6 Create ChatSessionDao
**File:** `data/local/dao/ChatSessionDao.kt`

```kotlin
@Dao
interface ChatSessionDao {
    @Insert
    suspend fun insert(session: ChatSessionEntity)
    
    @Update
    suspend fun update(session: ChatSessionEntity)
    
    @Query("SELECT * FROM chat_sessions WHERE user_id = :userId ORDER BY last_updated_at DESC")
    fun getSessionsForUser(userId: String): Flow<List<ChatSessionEntity>>
    
    @Query("SELECT * FROM chat_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ChatSessionEntity?
    
    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteById(id: String)
    
    @Query("UPDATE chat_sessions SET last_updated_at = :timestamp WHERE id = :id")
    suspend fun updateTimestamp(id: String, timestamp: Long)
    
    @Query("UPDATE chat_sessions SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: String, title: String)
}
```

### 1.7 Create ChatMessageDao
**File:** `data/local/dao/ChatMessageDao.kt`

```kotlin
@Dao
interface ChatMessageDao {
    @Insert
    suspend fun insert(message: ChatMessageEntity)
    
    @Insert
    suspend fun insertAll(messages: List<ChatMessageEntity>)
    
    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY order_index ASC")
    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>
    
    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY order_index ASC")
    suspend fun getMessagesForSessionOnce(sessionId: String): List<ChatMessageEntity>
    
    @Query("DELETE FROM chat_messages WHERE session_id = :sessionId")
    suspend fun deleteBySessionId(sessionId: String)
    
    @Query("SELECT MAX(order_index) FROM chat_messages WHERE session_id = :sessionId")
    suspend fun getMaxOrderIndex(sessionId: String): Int?
}
```

### 1.8 Create AppDatabase
**File:** `data/local/AppDatabase.kt`

```kotlin
@Database(
    entities = [UserEntity::class, ChatSessionEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun chatSessionDao(): ChatSessionDao
    abstract fun chatMessageDao(): ChatMessageDao
    
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sherpa_chat_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
```

---

## Phase 2: User Authentication (~2-3 hours)

### Objective
Implement user registration, login, logout with secure password storage.

### 2.1 Create SessionManager
**File:** `data/session/SessionManager.kt`

Uses DataStore to persist login state:
- Store current user ID
- Provide isLoggedIn flow
- Login and logout methods
- Auto-restore session on app launch

### 2.2 Create AuthResult Sealed Class
**File:** `data/models/AuthResult.kt`

```kotlin
sealed class AuthResult {
    data class Success(val user: User) : AuthResult()
    data class Error(val message: String) : AuthResult()
    object Loading : AuthResult()
}
```

### 2.3 Create User Domain Model
**File:** `data/models/User.kt`

```kotlin
data class User(
    val id: String,
    val username: String,
    val displayName: String
)
```

### 2.4 Create UserRepository
**File:** `data/repository/UserRepository.kt`

Key methods:
- `register(username, password, displayName)` - Hash password, save user
- `login(username, password)` - Verify password, update last login
- `logout()` - Clear session
- `getCurrentUser()` - Get logged-in user

Uses BCrypt for password hashing.

### 2.5 Create AuthViewModel
**File:** `ui/auth/AuthViewModel.kt`

State:
- `authState: StateFlow<AuthResult>` 
- `isLoggedIn: StateFlow<Boolean>`
- `currentUser: StateFlow<User?>`

Methods:
- `register(username, password, confirmPassword, displayName)`
- `login(username, password)` 
- `logout()`

Input validation for username and password length.

### 2.6 Create Login Screen
**File:** `ui/auth/LoginScreen.kt`

Components:
- Username TextField
- Password TextField (obscured)
- Login Button
- Register link
- Error display
- Loading indicator

### 2.7 Create Register Screen
**File:** `ui/auth/RegisterScreen.kt`

Components:
- Username TextField
- Display Name TextField
- Password TextField
- Confirm Password TextField
- Register Button
- Back to Login link
- Validation error messages

### 2.8 Set Up Navigation
**File:** `navigation/AppNavigation.kt`

Routes:
- `login` - Login screen
- `register` - Register screen  
- `chat` - Main chat screen
- `history` - Chat history screen

Conditional start based on login state.

### 2.9 Create SherpaApplication
**File:** `SherpaApplication.kt`

Initialize:
- AppDatabase singleton
- SessionManager singleton
- Provide dependencies

---

## Phase 3: Chat Persistence (~2 hours)

### Objective
Save chat messages to database, associate with logged-in user.

### 3.1 Create ChatRepository
**File:** `data/repository/ChatRepository.kt`

Methods:
- `createSession(userId, title)` - Create new chat session
- `getSessionsForUser(userId)` - Get all user sessions
- `saveMessage(sessionId, chatMessage)` - Save single message
- `getMessagesForSession(sessionId)` - Load session messages
- `deleteSession(sessionId)` - Delete session and messages
- `updateSessionTitle(sessionId, title)` - Update title

### 3.2 Create ChatMappers
**File:** `data/mapper/ChatMappers.kt`

Convert between:
- `ChatMessage` <-> `ChatMessageEntity`
- Handle tool_calls JSON serialization with Gson

### 3.3 Create ChatSession Domain Model
**File:** `data/models/ChatSession.kt`

```kotlin
data class ChatSession(
    val id: String,
    val userId: String,
    val title: String,
    val createdAt: Long,
    val lastUpdatedAt: Long,
    val lastMessagePreview: String? = null
)
```

### 3.4 Update MainViewModel to ChatViewModel
**File:** `ui/chat/ChatViewModel.kt`

Changes from current MainViewModel:
- Accept userId and repositories as dependencies
- Create or load active session on init
- Save messages after send and receive
- Auto-generate title from first message
- Track current session ID

### 3.5 Auto-Generate Session Title
Simple approach:
- Use first 50 chars of first user message as title
- Or extract first noun phrase

---

## Phase 4: Chat History UI (~2-3 hours)

### Objective
Create UI to browse, resume, and delete past chats.

### 4.1 Create Chat History Screen
**File:** `ui/history/ChatHistoryScreen.kt`

Components:
- LazyColumn of past sessions
- Each item shows title, date, last message preview
- Tap to resume
- Swipe-to-delete or delete icon button
- New Chat FAB
- Empty state message

### 4.2 Create ChatSessionCard
**File:** `ui/history/ChatSessionCard.kt`

Display:
- Session title
- Relative timestamp (e.g., 2 hours ago, Yesterday)
- First line of last message
- Delete icon button

### 4.3 Add Delete Confirmation
Simple AlertDialog before deletion.

### 4.4 Update Navigation
- Add history route
- Bottom navigation or top bar with nav icons
- Pass session ID when resuming

### 4.5 Update Chat Screen
- Add navigation to history
- Add New Chat button
- Display current session title
- Handle resumed sessions

### 4.6 Update MainActivity
- Use NavHost for navigation
- Check auth state on launch
- Route to appropriate start screen

---

## File Structure (MVP)

```
app/src/main/java/ee/taltech/sherpa_asr_tts/
├── data/
│   ├── local/
│   │   ├── AppDatabase.kt
│   │   ├── dao/
│   │   │   ├── UserDao.kt
│   │   │   ├── ChatSessionDao.kt
│   │   │   └── ChatMessageDao.kt
│   │   └── entity/
│   │       ├── UserEntity.kt
│   │       ├── ChatSessionEntity.kt
│   │       └── ChatMessageEntity.kt
│   ├── mapper/
│   │   └── ChatMappers.kt
│   ├── models/
│   │   ├── AuthResult.kt
│   │   ├── ChatSession.kt
│   │   ├── User.kt
│   │   └── ... (existing LLMModels.kt etc)
│   ├── repository/
│   │   ├── UserRepository.kt
│   │   ├── ChatRepository.kt
│   │   └── ... (existing)
│   └── session/
│       └── SessionManager.kt
├── navigation/
│   └── AppNavigation.kt
├── service/
│   └── ... (existing LLMService, etc)
├── ui/
│   ├── auth/
│   │   ├── AuthViewModel.kt
│   │   ├── LoginScreen.kt
│   │   └── RegisterScreen.kt
│   ├── chat/
│   │   ├── ChatViewModel.kt
│   │   └── ChatScreen.kt (refactored from MainActivity)
│   ├── history/
│   │   ├── ChatHistoryScreen.kt
│   │   └── ChatSessionCard.kt
│   └── theme/
│       └── ... (existing)
├── SherpaApplication.kt
└── MainActivity.kt (simplified - just hosts NavHost)
```

---

## Implementation Order

Each phase must complete before the next:

1. **Phase 1: Database** - Foundation for all data storage
2. **Phase 2: Auth** - Users must exist before saving chats
3. **Phase 3: Persistence** - Save chats once we know who the user is
4. **Phase 4: History UI** - Display and manage the saved chats

---

## Estimated Total: 8-10 hours

| Phase | Tasks | Time |
|-------|-------|------|
| Phase 1 | Dependencies, 3 entities, 3 DAOs, AppDatabase | ~2 hrs |
| Phase 2 | SessionManager, UserRepository, AuthViewModel, Login/Register UI, Navigation | ~2-3 hrs |
| Phase 3 | ChatRepository, mappers, update ViewModel for persistence | ~2 hrs |
| Phase 4 | History screen, session cards, navigation updates | ~2-3 hrs |

---

## Future Enhancement: Behavior Learning

After MVP is complete, Phase 5 can be added:
- Add UserBehaviorEntity and DAO
- Create BehaviorAnalyzerService
- Build personalized system prompts
- Store and display user preferences

This can be a separate task/PR after the MVP is stable.