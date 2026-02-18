# User-Based Chat Application Architecture Plan

This document outlines the complete architecture and task breakdown for implementing user accounts, chat persistence, and behavior learning in the Sherpa ASR/TTS application.

## Overview

The goal is to transform the current single-user application into a multi-user system where:
- Users can create accounts and log in/out
- Chat conversations are saved to a local database
- Users can view, resume, or delete past chats
- The LLM learns and remembers user behavior patterns over time

## Architecture Diagram

```mermaid
flowchart TB
    subgraph UI Layer
        LoginScreen[Login/Register Screen]
        ChatScreen[Chat Screen]
        HistoryScreen[Chat History Screen]
        ProfileScreen[User Profile Screen]
    end

    subgraph ViewModel Layer
        AuthVM[AuthViewModel]
        ChatVM[ChatViewModel]
        HistoryVM[ChatHistoryViewModel]
    end

    subgraph Repository Layer
        UserRepo[UserRepository]
        ChatRepo[ChatRepository]
        BehaviorRepo[UserBehaviorRepository]
    end

    subgraph Database Layer
        RoomDB[(Room Database)]
        UserDAO[UserDao]
        ChatDAO[ChatSessionDao]
        MessageDAO[ChatMessageDao]
        BehaviorDAO[UserBehaviorDao]
    end

    subgraph Services
        LLMService[LLMService]
        BehaviorAnalyzer[BehaviorAnalyzerService]
        SessionManager[SessionManager]
    end

    LoginScreen --> AuthVM
    ChatScreen --> ChatVM
    HistoryScreen --> HistoryVM
    ProfileScreen --> AuthVM

    AuthVM --> UserRepo
    AuthVM --> SessionManager
    ChatVM --> ChatRepo
    ChatVM --> BehaviorRepo
    ChatVM --> LLMService
    HistoryVM --> ChatRepo

    UserRepo --> UserDAO
    ChatRepo --> ChatDAO
    ChatRepo --> MessageDAO
    BehaviorRepo --> BehaviorDAO

    UserDAO --> RoomDB
    ChatDAO --> RoomDB
    MessageDAO --> RoomDB
    BehaviorDAO --> RoomDB

    LLMService --> BehaviorAnalyzer
    BehaviorAnalyzer --> BehaviorRepo
```

## Database Schema

```mermaid
erDiagram
    USER ||--o{ CHAT_SESSION : has
    USER ||--|| USER_BEHAVIOR : has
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
        boolean isActive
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

    USER_BEHAVIOR {
        string id PK
        string userId FK
        string preferredLanguage
        string communicationStyle
        string topicsOfInterest
        string personalInfo
        string interactionPatterns
        string customMemories
        long lastAnalyzedAt
        long lastUpdatedAt
    }
```

---

## Phase 1: Database Foundation

### Objective
Set up Room database infrastructure with all required entities, DAOs, and the database class.

### Tasks

#### 1.1 Add Room Dependencies
- Add Room runtime, compiler, and KTX extensions to `build.gradle.kts`
- Add KSP plugin for Room annotation processing
- Sync project

#### 1.2 Create User Entity
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/entity/UserEntity.kt`
- Fields: id, username, passwordHash, displayName, createdAt, lastLoginAt

#### 1.3 Create ChatSession Entity
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/entity/ChatSessionEntity.kt`
- Fields: id, userId, title, createdAt, lastUpdatedAt, isActive

#### 1.4 Create ChatMessage Entity
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/entity/ChatMessageEntity.kt`
- Fields: id, sessionId, role, content, toolCalls, toolCallId, timestamp, orderIndex

#### 1.5 Create UserBehavior Entity
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/entity/UserBehaviorEntity.kt`
- Fields: id, userId, preferredLanguage, communicationStyle, topicsOfInterest, personalInfo, interactionPatterns, customMemories, lastAnalyzedAt, lastUpdatedAt

#### 1.6 Create UserDao
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/dao/UserDao.kt`
- Methods: insert, getByUsername, getById, updateLastLogin, delete

#### 1.7 Create ChatSessionDao
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/dao/ChatSessionDao.kt`
- Methods: insert, getByUserId, getById, update, delete, getActiveSession

#### 1.8 Create ChatMessageDao
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/dao/ChatMessageDao.kt`
- Methods: insert, insertAll, getBySessionId, deleteBySessionId

#### 1.9 Create UserBehaviorDao
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/dao/UserBehaviorDao.kt`
- Methods: insert, getByUserId, update, upsert

#### 1.10 Create AppDatabase
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/local/AppDatabase.kt`
- Include all entities and DAOs
- Set up singleton pattern with Room.databaseBuilder

### Deliverables
- Complete Room database setup
- All entities created with proper annotations
- All DAOs with required CRUD operations
- Database migrations strategy defined

---

## Phase 2: User Authentication System

### Objective
Implement local user authentication with registration, login, and session management.

### Tasks

#### 2.1 Create Password Utility
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/util/PasswordUtils.kt`
- Methods: hashPassword using BCrypt or similar, verifyPassword
- Use secure hashing algorithm

#### 2.2 Create SessionManager
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/session/SessionManager.kt`
- Store current user in SharedPreferences or DataStore
- Methods: login, logout, getCurrentUser, isLoggedIn
- Auto-restore session on app launch

#### 2.3 Create UserRepository
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/repository/UserRepository.kt`
- Methods: register, login, logout, getCurrentUser
- Handle password hashing and verification
- Return sealed class Results for error handling

#### 2.4 Create AuthViewModel
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/auth/AuthViewModel.kt`
- State: isLoading, error, currentUser, isLoggedIn
- Methods: register, login, logout
- Input validation for username and password

#### 2.5 Create Login Screen
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/auth/LoginScreen.kt`
- Username and password text fields
- Login button
- Link to register screen
- Error display

#### 2.6 Create Register Screen
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/auth/RegisterScreen.kt`
- Username, password, confirm password, display name fields
- Register button
- Input validation feedback
- Link back to login

#### 2.7 Set Up Navigation
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/navigation/AppNavigation.kt`
- Define navigation graph with auth and main flows
- Conditional start destination based on login state
- Navigation routes: Login, Register, Chat, History, Profile

#### 2.8 Update MainActivity
- Integrate navigation component
- Check session state on startup
- Route to appropriate screen

### Deliverables
- Working registration and login flow
- Secure password storage
- Session persistence across app restarts
- Basic navigation structure

---

## Phase 3: Chat Persistence

### Objective
Save chat conversations to the database and associate them with the logged-in user.

### Tasks

#### 3.1 Create ChatRepository
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/repository/ChatRepository.kt`
- Methods: createSession, getSessionsForUser, getSession, saveMessage, getMessagesForSession, deleteSession, updateSessionTitle
- Handle conversation serialization and deserialization

#### 3.2 Create Data Mappers
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/mapper/ChatMappers.kt`
- Map between ChatMessage domain model and ChatMessageEntity
- Map between ChatSession domain model and ChatSessionEntity
- Handle tool calls JSON serialization

#### 3.3 Update ChatMessage Model
- Modify existing `ChatMessage` to include id and timestamp if not present
- Or create separate domain model and keep API model separate

#### 3.4 Create ChatSession Model
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/models/ChatSession.kt`
- Domain model for chat sessions
- Include preview of last message for list display

#### 3.5 Update MainViewModel to ChatViewModel
- Refactor to use ChatRepository
- Load existing session or create new one on start
- Save messages as they are sent and received
- Auto-generate session title from first message

#### 3.6 Implement Auto-Save
- Save user messages immediately after sending
- Save assistant responses after receiving
- Handle tool call messages appropriately
- Update session lastUpdatedAt timestamp

#### 3.7 Add Session Title Generation
- Use LLM to generate short summary title
- Or extract key topic from first user message
- Update session title after first exchange

### Deliverables
- Automatic chat saving
- Messages persist across app restarts
- Sessions linked to correct user
- Session metadata properly maintained

---

## Phase 4: Chat History UI

### Objective
Create UI screens for viewing, resuming, and deleting past chat conversations.

### Tasks

#### 4.1 Create ChatHistoryViewModel
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/history/ChatHistoryViewModel.kt`
- State: sessions list, selected session, isLoading
- Methods: loadSessions, deleteSession, selectSession

#### 4.2 Create Chat History Screen
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/history/ChatHistoryScreen.kt`
- List of past conversations with title and date
- Preview of last message
- Tap to resume conversation
- Swipe or long-press to delete
- Pull to refresh

#### 4.3 Create Chat Session Item Composable
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/ui/history/ChatSessionItem.kt`
- Display session title
- Show last message preview
- Display timestamp, relative or absolute
- Visual indicator for active session

#### 4.4 Create Delete Confirmation Dialog
- Confirm before deleting conversation
- Show session title in confirmation

#### 4.5 Update Chat Screen
- Add button to view history
- Add button to start new chat
- Visual indicator showing which session is active

#### 4.6 Implement Resume Chat Flow
- Load messages from selected session
- Restore conversation history in ViewModel
- Continue conversation seamlessly

#### 4.7 Add New Chat Button
- Create new session when starting fresh
- Mark previous session as inactive
- Navigate to empty chat screen

#### 4.8 Add Navigation Bar or Drawer
- Easy navigation between Chat, History, Profile
- Show current user name
- Logout option

### Deliverables
- Complete chat history browsing
- Ability to resume any past conversation
- Delete functionality with confirmation
- Smooth navigation between screens

---

## Phase 5: User Behavior Learning

### Objective
Implement a system where the LLM analyzes user interactions and builds a persistent memory profile.

### Tasks

#### 5.1 Create UserBehaviorRepository
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/repository/UserBehaviorRepository.kt`
- Methods: getBehavior, updateBehavior, initializeBehavior
- Handle JSON serialization for complex fields

#### 5.2 Create UserBehavior Domain Model
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/models/UserBehavior.kt`
- Fields matching entity but with structured sub-objects
- Include PersonalInfo, CommunicationPrefs, Topics classes

#### 5.3 Create BehaviorAnalyzerService
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/service/BehaviorAnalyzerService.kt`
- Methods: analyzeConversation, extractInsights, updateBehaviorProfile
- Periodic analysis trigger logic

#### 5.4 Create Behavior Analysis Prompt
- Add to SystemPrompts.kt
- Structured prompt for extracting user insights
- Categories: preferences, interests, personal info, patterns
- JSON output format specification

#### 5.5 Implement Analysis Trigger Logic
- Analyze after N messages or end of session
- Analyze on session close or app background
- Debounce to prevent excessive API calls

#### 5.6 Create Behavior-Aware System Prompt Builder
- File: `app/src/main/java/ee/taltech/sherpa_asr_tts/data/SystemPromptBuilder.kt`
- Methods: buildPrompt taking behavior
- Inject user preferences into base prompt
- Handle empty or minimal behavior gracefully

#### 5.7 Update LLMService
- Accept UserBehavior as parameter
- Build personalized system prompt
- Include relevant memories in context

#### 5.8 Create Behavior Display in Profile
- Show learned preferences to user
- Allow user to view what the app remembers
- Option to clear or reset memories

### Deliverables
- Automatic behavior analysis
- Persistent user profile across sessions
- Personalized system prompts
- User visibility into stored data

---

## Phase 6: System Integration

### Objective
Connect all components together and ensure seamless operation of the complete system.

### Tasks

#### 6.1 Update Dependency Injection
- Create Application class if not exists
- Initialize database singleton
- Create repository instances
- Provide dependencies to ViewModels

#### 6.2 Update ViewModelFactory
- Support all new ViewModels
- Inject required dependencies
- Handle user context

#### 6.3 Implement User Context Flow
- Pass userId through repositories
- Filter data by current user
- Handle user switching

#### 6.4 Add Logout Cleanup
- Clear session data
- Navigate to login screen
- Optionally keep database data for re-login

#### 6.5 Handle Edge Cases
- No internet connection for LLM
- Database corruption recovery
- Concurrent access handling
- Large conversation handling

#### 6.6 Add Loading States
- Show loading during database operations
- Indicate when behavior analysis is running
- Progress indicators for long operations

#### 6.7 Implement Error Handling
- Display user-friendly error messages
- Retry mechanisms for failed operations
- Logging for debugging

#### 6.8 Final Testing and Polish
- Test complete user journey
- Test data persistence across restarts
- Test behavior learning accuracy
- Performance optimization

### Deliverables
- Fully integrated application
- Robust error handling
- Smooth user experience
- Production-ready code

---

## Implementation Order

The phases should be implemented in order, as each depends on the previous:

1. **Phase 1** is foundational - nothing works without the database
2. **Phase 2** requires Phase 1 for user storage
3. **Phase 3** requires Phase 2 to know which user to save chats for
4. **Phase 4** requires Phase 3 to have chats to display
5. **Phase 5** requires Phases 3 and 4 to have conversation data to analyze
6. **Phase 6** brings everything together

Each phase can be a separate development task/PR to keep changes manageable.

## Estimated Effort

| Phase | Estimated Time | Complexity |
|-------|---------------|------------|
| Phase 1 | 2-3 hours | Medium |
| Phase 2 | 3-4 hours | Medium-High |
| Phase 3 | 2-3 hours | Medium |
| Phase 4 | 3-4 hours | Medium |
| Phase 5 | 4-5 hours | High |
| Phase 6 | 2-3 hours | Medium |

**Total: ~16-22 hours of development time**

## File Structure After Implementation

```
app/src/main/java/ee/taltech/sherpa_asr_tts/
├── data/
│   ├── local/
│   │   ├── AppDatabase.kt
│   │   ├── dao/
│   │   │   ├── UserDao.kt
│   │   │   ├── ChatSessionDao.kt
│   │   │   ├── ChatMessageDao.kt
│   │   │   └── UserBehaviorDao.kt
│   │   └── entity/
│   │       ├── UserEntity.kt
│   │       ├── ChatSessionEntity.kt
│   │       ├── ChatMessageEntity.kt
│   │       └── UserBehaviorEntity.kt
│   ├── mapper/
│   │   └── ChatMappers.kt
│   ├── models/
│   │   ├── ChatSession.kt
│   │   ├── UserBehavior.kt
│   │   └── ... (existing models)
│   ├── repository/
│   │   ├── UserRepository.kt
│   │   ├── ChatRepository.kt
│   │   ├── UserBehaviorRepository.kt
│   │   └── ... (existing repos)
│   ├── session/
│   │   └── SessionManager.kt
│   └── SystemPromptBuilder.kt
├── navigation/
│   └── AppNavigation.kt
├── service/
│   ├── BehaviorAnalyzerService.kt
│   └── ... (existing services)
├── ui/
│   ├── auth/
│   │   ├── AuthViewModel.kt
│   │   ├── LoginScreen.kt
│   │   └── RegisterScreen.kt
│   ├── chat/
│   │   ├── ChatViewModel.kt
│   │   └── ChatScreen.kt
│   ├── history/
│   │   ├── ChatHistoryViewModel.kt
│   │   ├── ChatHistoryScreen.kt
│   │   └── ChatSessionItem.kt
│   └── theme/
│       └── ... (existing theme)
├── util/
│   └── PasswordUtils.kt
├── SherpaApplication.kt
└── MainActivity.kt