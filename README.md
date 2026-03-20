# Sherpa ASR/TTS Chatbot

An Android voice assistant application using on-device speech recognition (ASR) and text-to-speech (TTS) powered by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx).

## Features

- **On-device ASR**: Real-time speech recognition using Zipformer model
- **On-device TTS**: Estonian text-to-speech using VITS model
- **Voice Activity Detection (VAD)**: Energy-based VAD for improved speech detection
- **Wake Word Detection**: "Hei Robot" wake word activation
- **LLM Integration**: Chat with AI using cloud-based LLM with tool calling support
- **Tool Calling**: Web search and content fetching capabilities
- **Chat History**: Persistent conversation storage with Room database
- **User Authentication**: Multi-user support with session management
- **Memory Monitoring**: Real-time memory usage dashboard

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                      Android App                             │
├─────────────────────────────────────────────────────────────┤
│  ┌─────────┐    ┌─────────┐    ┌─────────┐    ┌─────────┐  │
│  │   VAD   │───▶│   ASR   │───▶│   LLM   │───▶│   TTS   │  │
│  │(Energy) │    │(Zipform)│    │ Service │    │ (VITS)  │  │
│  └─────────┘    └─────────┘    └─────────┘    └─────────┘  │
│       │              │              │              │        │
│       ▼              ▼              ▼              ▼        │
│  ┌─────────────────────────────────────────────────────┐   │
│  │              sherpa-onnx JNI Library                │   │
│  └─────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────┘
```

## Voice Activity Detection (VAD)

The app uses a simple energy-based VAD for improved speech detection. This is a pure Kotlin implementation that doesn't require additional native libraries.

### How It Works
- **RMS Energy Detection**: Calculates the root mean square energy of audio frames
- **Zero Crossing Rate**: Measures signal transitions to distinguish speech from noise
- **Adaptive Threshold**: Automatically adjusts to ambient noise levels
- **State Machine**: Tracks speech start/end with configurable frame thresholds

### Benefits
- **Better speech boundary detection**: More accurate start/end of speech
- **Reduced false triggers**: Filters out background noise
- **Lower CPU usage**: Only processes audio when speech is detected
- **Improved wake word detection**: More reliable activation
- **No additional models required**: Pure Kotlin implementation

### VAD States
- `SILENCE`: No speech detected
- `SPEECH_START`: Speech just started
- `SPEECH`: Speech is ongoing
- `SPEECH_END`: Speech just ended

### Configuration Presets
- **Default**: Balanced sensitivity (energy threshold: 0.01)
- **Sensitive**: Detects speech more easily (energy threshold: 0.005)
- **Strict**: Requires clearer speech (energy threshold: 0.02)

## LLM Service

The app integrates with OpenAI-compatible LLM APIs (e.g., LiteLLM) for conversational AI capabilities.

### How It Works
- **OpenAI-Compatible API**: Uses standard chat completions endpoint
- **Tool Calling Support**: Automatic tool execution loop with max 10 iterations
- **Conversation History**: Maintains context with configurable history size (max 20 messages)
- **API Logging**: All requests/responses logged for debugging

### Tool Calling Flow
```
User Message → LLM Request → Tool Calls? 
                                ↓ Yes
                          Execute Tools → Add Results → LLM Request
                                ↓ No
                          Return Response
```

### Available Tools

#### `search_web`
Searches the web using DuckDuckGo HTML interface.
- **Input**: Search query string
- **Output**: Top 5 search results with titles, URLs, and snippets
- **Auto-fetches**: Detailed content from top result

#### `fetch_web_content`
Fetches and extracts readable text from a URL.
- **Input**: Complete URL (http/https)
- **Output**: Extracted text content (max 8000 characters)
- **HTML Parsing**: Uses Jsoup to extract main content, removes ads/navigation

### System Prompt
The LLM is configured as "Heliks", a friendly Estonian-speaking companion. Key behaviors:
- Speaks naturally in Estonian
- Formats responses for TTS (no markdown, lists, or special characters)
- Uses tools silently without mentioning searches
- Numbers written as words for proper TTS pronunciation

## Data Layer

### Database Schema

The app uses Room database with three main entities:

```
┌─────────────┐     ┌─────────────────┐     ┌─────────────────┐
│   users     │     │  chat_sessions  │     │  chat_messages  │
├─────────────┤     ├─────────────────┤     ├─────────────────┤
│ id (PK)     │←────│ user_id (FK)    │     │ id (PK)         │
│ username    │     │ id (PK)         │←────│ session_id (FK) │
│ password_   │     │ title           │     │ role            │
│   hash      │     │ created_at      │     │ content         │
│ display_    │     │ last_updated_at │     │ tool_calls      │
│   name      │     └─────────────────┘     │ tool_call_id    │
│ created_at  │                             │ name            │
│ last_login_ │                             │ timestamp       │
│   at        │                             │ order_index     │
└─────────────┘                             └─────────────────┘
```

### Repositories

#### UserRepository
Handles user authentication with BCrypt password hashing.
- **register()**: Creates new user with hashed password
- **login()**: Verifies credentials and creates session
- **logout()**: Clears session data
- **getCurrentUser()**: Returns logged-in user

#### ChatRepository
Manages chat sessions and messages.
- **createSession()**: Creates new chat session for user
- **getSessionsForUser()**: Returns all sessions as Flow
- **saveMessage()**: Persists message with auto-generated title
- **getMessagesForSession()**: Returns messages as Flow
- **getOrCreateActiveSession()**: Resumes or creates session

### Session Management
Uses DataStore for persistent session state:
- Stores user ID, username, display name
- Provides Flow-based login state observation
- Survives app restarts

## User Interface

### Navigation Structure
```
Login ←→ Register
   ↓
  Chat ←→ History
   ↓
 Memory
```

### Screens

#### LoginScreen
- Username/password input
- Error display
- Navigation to register

#### RegisterScreen
- Username, password, confirm password, display name
- Validation with error messages
- Auto-login on success

#### ChatScreen
Main conversation interface with:
- **Top Bar**: User info, new chat, history, memory, logout buttons
- **Conversation Display**: Scrollable message list with user/assistant bubbles
- **ASR Status**: Real-time transcription display
- **VAD Indicator**: Visual speech detection feedback
- **Microphone Button**: Manual listening activation with animated states
- **Settings Panel**: Collapsible options for TTS, VAD, wake word

#### ChatHistoryScreen
- List of past sessions with titles and timestamps
- Session selection to resume conversation
- Delete session with confirmation
- New chat FAB

#### MemoryScreen
Real-time memory monitoring dashboard:
- **Status Overview**: Overall memory health indicator
- **App Memory**: Total PSS (actual memory footprint)
- **Java Heap**: Used/max/available with percentage
- **Native Memory**: Native heap allocation
- **Device Memory**: System-wide memory status
- **Actions**: Force GC, toggle auto-refresh

### Memory Status Levels
- **GOOD**: Healthy memory usage
- **MODERATE**: Should monitor (>60% heap or >70% device)
- **WARNING**: May cause issues (>80% heap or >85% device)
- **CRITICAL**: Low memory condition, app may crash

## Setup

### Prerequisites
- Android Studio Arctic Fox or later
- Android SDK 21+
- NDK for native library support

### Model Files

The following model files need to be placed in `app/src/main/assets/`:

1. **ASR Model** (`streaming-zipformer-large.et-en/`)
   - Estonian-English streaming Zipformer model

2. **TTS Model** (`vits-coqui-et-cv/`)
   - Estonian VITS TTS model

### Build Configuration

Create `local.properties` with your LLM API configuration:

```properties
LLM_BASE_URL=https://your-llm-api.com
LLM_API_KEY=your-api-key
LLM_MODEL=your-model-name
```

### Build

```bash
./gradlew assembleDebug
```

## Usage

### Wake Word Activation
Say "Hei Robot" (or "Hey Robot") to activate listening mode.

### Manual Activation
Tap the microphone icon to start listening without the wake word.

### Follow-up Window
After the assistant responds, you have 5 seconds to ask a follow-up question without saying the wake word again.

### VAD Settings
You can adjust VAD sensitivity programmatically:
```kotlin
// In SharedAsr
asr.setVadPreset("sensitive")  // More sensitive to speech
asr.setVadPreset("strict")     // Requires clearer speech
asr.setVadPreset("default")    // Balanced
```

## Project Structure

```
app/src/main/java/
├── com/k2fsa/sherpa/onnx/          # Sherpa-ONNX JNI wrappers
│   ├── OnlineRecognizer.kt         # ASR recognizer
│   ├── OfflineTts.kt               # TTS engine
│   ├── OnlineStream.kt             # Audio stream handling
│   └── ...                         # Config classes
│
├── ee/taltech/sherpa_asr_tts/
│   ├── MainActivity.kt             # App entry point
│   ├── SherpaApplication.kt        # Application class with DI
│   ├── SharedAsr.kt                # ASR with VAD integration
│   ├── SharedTts.kt                # TTS wrapper
│   ├── SimpleVad.kt                # Energy-based VAD
│   │
│   ├── data/
│   │   ├── SystemPrompts.kt        # LLM system prompt & tool definitions
│   │   ├── local/
│   │   │   ├── AppDatabase.kt      # Room database
│   │   │   ├── dao/                # Data access objects
│   │   │   │   ├── UserDao.kt
│   │   │   │   ├── ChatSessionDao.kt
│   │   │   │   └── ChatMessageDao.kt
│   │   │   └── entity/             # Database entities
│   │   │       ├── UserEntity.kt
│   │   │       ├── ChatSessionEntity.kt
│   │   │       └── ChatMessageEntity.kt
│   │   ├── mapper/
│   │   │   └── ChatMappers.kt      # Entity ↔ Domain mappers
│   │   ├── models/
│   │   │   ├── LLMModels.kt        # API request/response models
│   │   │   ├── AuthResult.kt       # Authentication result sealed class
│   │   │   ├── ChatSession.kt      # Domain model
│   │   │   └── User.kt             # Domain model
│   │   ├── repository/
│   │   │   ├── ChatRepository.kt   # Chat data operations
│   │   │   ├── UserRepository.kt   # User authentication
│   │   │   └── ApiLogRepository.kt # API call logging
│   │   └── session/
│   │       └── SessionManager.kt   # DataStore session management
│   │
│   ├── navigation/
│   │   └── AppNavigation.kt        # Compose Navigation setup
│   │
│   ├── service/
│   │   ├── LLMService.kt           # LLM API client with tool support
│   │   ├── ToolExecutor.kt         # Tool call execution
│   │   └── WebFetchService.kt      # Web search & content fetching
│   │
│   ├── ui/
│   │   ├── auth/
│   │   │   ├── AuthViewModel.kt    # Authentication state
│   │   │   ├── LoginScreen.kt      # Login UI
│   │   │   └── RegisterScreen.kt   # Registration UI
│   │   ├── chat/
│   │   │   ├── ChatViewModel.kt    # Chat state & logic
│   │   │   └── ChatScreen.kt       # Main chat UI
│   │   ├── history/
│   │   │   └── ChatHistoryScreen.kt # Session history UI
│   │   ├── memory/
│   │   │   └── MemoryScreen.kt     # Memory dashboard UI
│   │   └── theme/                  # Material 3 theming
│   │
│   └── utils/
│       └── MemoryMetrics.kt        # Memory monitoring utilities
```

## Dependencies

### Core
- **Kotlin Coroutines**: Async operations
- **Jetpack Compose**: Modern UI toolkit
- **Room**: SQLite database abstraction
- **DataStore**: Preferences storage

### Networking
- **OkHttp**: HTTP client for LLM API
- **Gson**: JSON serialization
- **Jsoup**: HTML parsing for web content

### Security
- **BCrypt**: Password hashing

### Native
- **sherpa-onnx**: On-device ASR/TTS via JNI

## Future Improvements

### Neural Network VAD (Silero)
The current energy-based VAD could be upgraded to use Silero VAD for better accuracy. This would require:
1. Building sherpa-onnx JNI library with VAD support
2. Adding the Silero VAD model (~600KB)
3. Updating the VAD wrapper to use JNI calls

### Other Potential Improvements
- Streaming LLM responses for lower latency
- Echo cancellation for barge-in support
- Custom wake word training
- On-device LLM for offline operation
- Additional tools (calendar, reminders, smart home)
- Voice cloning for personalized TTS

## License

MIT License
