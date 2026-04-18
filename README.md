# Sherpa ASR/TTS Chatbot

An Android voice assistant application using on-device speech recognition (ASR) and text-to-speech (TTS) powered by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx).

## Features

- **On-device ASR**: Real-time streaming speech recognition using Zipformer2 transducer model (int8 quantized)
- **On-device TTS**: Estonian text-to-speech using VITS model
- **Voice Activity Detection (VAD)**: Energy-based VAD with adaptive thresholding
- **Wake Word Detection**: "Hei Robot" wake word activation
- **Audio Preprocessing**: Software AGC and noise gate for improved recognition
- **LLM Integration**: Chat with AI using cloud-based LLM with tool calling support
- **Tool Calling**: Web search and content fetching capabilities
- **Chat History**: Persistent conversation storage with Room database
- **User Authentication**: Multi-user support with session management
- **Memory Monitoring**: Real-time memory usage dashboard
- **ASR Logging**: Detailed latency analysis for performance monitoring

## Technology Stack

This section provides an overview of the key technologies used in this application and the rationale for their selection.

### Core Technologies

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **Kotlin** | 2.0.0 | Primary language | Modern, concise, null-safe language with excellent Android support and coroutines for async programming |
| **Android SDK** | 27-35 | Platform | Minimum SDK 27 provides access to modern audio APIs while targeting SDK 35 for latest features |
| **Gradle KTS** | 8.5.2 | Build system | Type-safe build scripts with IDE support and better compile-time checking |

### UI Framework

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **Jetpack Compose** | BOM 2024.08.00 | UI toolkit | Modern declarative UI approach, reactive state management, less boilerplate than XML layouts |
| **Material 3** | (via Compose BOM) | Design system | Google's latest design language with dynamic color, improved accessibility, and modern components |
| **Navigation Compose** | 2.7.7 | Screen navigation | Type-safe navigation, deep linking support, integrates naturally with Compose |
| **Accompanist Permissions** | 0.34.0 | Runtime permissions | Simplifies the complex Android runtime permissions flow in Compose |

### Data & Persistence

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **Room** | 2.6.1 | Local database | Compile-time SQL verification, Flow support, clean abstraction over SQLite |
| **DataStore Preferences** | 1.1.1 | Session storage | Modern replacement for SharedPreferences, coroutines-based, type-safe |
| **Gson** | 2.11.0 | JSON serialization | Mature, fast, handles complex nested structures for LLM API communication |

### Networking

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **OkHttp** | 4.12.0 | HTTP client | Industry standard, connection pooling, timeouts, interceptors for API calls |
| **Jsoup** | 1.17.2 | HTML parsing | Robust HTML parser for web content extraction in tool calling |

### Security

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **BCrypt** | 0.10.2 | Password hashing | Adaptive hash function with salt, industry standard for secure password storage |

### Speech & AI (Native)

| Technology | Source | Purpose | Why Chosen |
|------------|--------|---------|------------|
| **sherpa-onnx** | [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | ASR/TTS engine | On-device inference, no internet required, supports streaming ASR and various TTS models |
| **ONNX Runtime** | (bundled with sherpa-onnx) | Neural network inference | Cross-platform, optimized for mobile, supports CPU/GPU execution |
| **Zipformer2** | Custom Estonian model | ASR model | State-of-the-art transducer architecture, int8 quantized for mobile |
| **VITS** | Coqui TTS Estonian | TTS model | End-to-end synthesis, natural-sounding Estonian speech |

### Architecture Components

| Technology | Version | Purpose | Why Chosen |
|------------|---------|---------|------------|
| **ViewModel** | 2.8.4 | State management | Survives configuration changes, lifecycle-aware, clean separation of concerns |
| **Lifecycle Runtime KTX** | 2.8.4 | Lifecycle handling | Coroutine-aware lifecycle management, StateFlow collection |
| **KSP** | 2.0.0-1.0.24 | Annotation processing | Faster than KAPT, better Kotlin support for Room code generation |

### Architecture Diagram: Technology Layers

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                              Technology Stack                                    │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                        Presentation Layer                                │    │
│  │  • Jetpack Compose (UI components, Material 3)                          │    │
│  │  • Navigation Compose (screen routing)                                  │    │
│  │  • Accompanist (permissions handling)                                   │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                        State Management Layer                            │    │
│  │  • ViewModel (lifecycle-aware state)                                    │    │
│  │  • StateFlow/Flow (reactive data streams)                               │    │
│  │  • Kotlin Coroutines (async operations)                                 │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                         Business Logic Layer                             │    │
│  │  • SharedAsr (speech recognition orchestration)                         │    │
│  │  • SharedTts (speech synthesis orchestration)                           │    │
│  │  • LLMService (AI conversation handling)                                │    │
│  │  • ToolExecutor (function calling execution)                            │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                          Data Layer                                      │    │
│  │  • Room Database (chat history, user data)                              │    │
│  │  • DataStore (session preferences)                                      │    │
│  │  • OkHttp (LLM API calls)                                               │    │
│  │  • Jsoup (web content extraction)                                       │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                          Native/Platform Layer                           │    │
│  │  • sherpa-onnx JNI (libsherpa-onnx-jni.so)                             │    │
│  │  • ONNX Runtime (libonnxruntime.so)                                     │    │
│  │  • Android AudioRecord/AudioTrack (audio I/O)                           │    │
│  │  • Android NoiseSuppressor/AGC (hardware effects)                       │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Why On-Device Speech Processing?

The application uses **sherpa-onnx** for on-device ASR and TTS instead of cloud services for several important reasons:

| Benefit | Description |
|---------|-------------|
| **Privacy** | Speech data never leaves the device, important for Estonian-speaking users |
| **Latency** | No network round-trip, faster response times for real-time interaction |
| **Reliability** | Works without internet connection after initial model download |
| **Cost** | No per-request API costs for speech processing |
| **Estonian Support** | Custom-trained models for Estonian language with high accuracy |

### Why Jetpack Compose over XML?

| Advantage | Impact |
|-----------|--------|
| **Declarative UI** | UI automatically updates when state changes, reducing bugs |
| **Less Boilerplate** | ~50% less code compared to XML layouts + data binding |
| **Better Testing** | Composables are pure functions, easier to test |
| **Type Safety** | Compile-time checks prevent runtime layout errors |
| **Modern Tooling** | Live previews, hot reload, better IDE integration |

### Why Room over Raw SQLite?

| Feature | Benefit |
|---------|---------|
| **Compile-time SQL** | Catches errors during build, not runtime |
| **Flow Support** | Automatic UI updates when database changes |
| **Type Converters** | Easy handling of complex types (JSON tool calls) |
| **Migrations** | Built-in schema migration support |
| **Boilerplate Reduction** | Auto-generates DAO implementations |

## System Architecture

This section provides a comprehensive overview of the system architecture, showing how all components work together to create an end-to-end voice assistant.

### High-Level Architecture

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                              Sherpa Voice Assistant                              │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                           UI Layer (Jetpack Compose)                     │    │
│  │  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐  │    │
│  │  │  Login   │  │ Register │  │   Chat   │  │ History  │  │  Memory  │  │    │
│  │  │  Screen  │  │  Screen  │  │  Screen  │  │  Screen  │  │  Screen  │  │    │
│  │  └──────────┘  └──────────┘  └──────────┘  └──────────┘  └──────────┘  │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                          ViewModel Layer                                 │    │
│  │         ┌─────────────────┐              ┌─────────────────┐            │    │
│  │         │  AuthViewModel  │              │  ChatViewModel  │            │    │
│  │         │  ├─ login()     │              │  ├─ ASR control │            │    │
│  │         │  ├─ register()  │              │  ├─ TTS control │            │    │
│  │         │  └─ logout()    │              │  ├─ LLM process │            │    │
│  │         └─────────────────┘              │  └─ Sessions    │            │    │
│  │                                          └─────────────────┘            │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                         Service/Core Layer                               │    │
│  │  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐  ┌──────────────┐   │    │
│  │  │  SharedAsr  │  │  SharedTts  │  │ LLMService  │  │ ToolExecutor │   │    │
│  │  │  + VAD      │  │  + Audio    │  │ + Tools     │  │ + WebFetch   │   │    │
│  │  └─────────────┘  └─────────────┘  └─────────────┘  └──────────────┘   │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                         Repository Layer                                 │    │
│  │         ┌─────────────────┐              ┌─────────────────┐            │    │
│  │         │ UserRepository  │              │ ChatRepository  │            │    │
│  │         │  ├─ auth        │              │  ├─ sessions    │            │    │
│  │         │  └─ sessions    │              │  └─ messages    │            │    │
│  │         └─────────────────┘              └─────────────────┘            │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                       │                                          │
│                                       ▼                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │                           Data Layer                                     │    │
│  │  ┌─────────────────┐  ┌─────────────────┐  ┌─────────────────────────┐ │    │
│  │  │  Room Database  │  │  SessionManager │  │   sherpa-onnx JNI      │ │    │
│  │  │  (SQLite)       │  │  (DataStore)    │  │   (Native Libraries)   │ │    │
│  │  └─────────────────┘  └─────────────────┘  └─────────────────────────┘ │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Voice Assistant Pipeline (End-to-End Flow)

The complete flow from user speech to assistant response:

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                        Complete Voice Assistant Pipeline                         │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  USER SPEAKS                                                                     │
│       │                                                                          │
│       ▼                                                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ 1. AUDIO CAPTURE & PREPROCESSING (SharedAsr)                            │    │
│  │    AudioRecord → Noise Gate → Software AGC → VAD → Recognizer           │    │
│  └──────────────────────────────────┬──────────────────────────────────────┘    │
│                                     │                                            │
│                         Partial/Final transcription                              │
│                                     │                                            │
│                                     ▼                                            │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ 2. WAKE WORD CHECK                                                      │    │
│  │    "Hei Robot" detected? → Activate listening mode                      │    │
│  │    Final sentence? → Continue to LLM processing                         │    │
│  └──────────────────────────────────┬──────────────────────────────────────┘    │
│                                     │                                            │
│                         User query text                                          │
│                                     │                                            │
│                                     ▼                                            │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ 3. LLM PROCESSING (LLMService)                                          │    │
│  │    ┌─────────────────────────────────────────────────────────────────┐  │    │
│  │    │ a) Add user message to conversation history                     │  │    │
│  │    │ b) Send to LLM API with system prompt + history + tools         │  │    │
│  │    │ c) If tool_calls returned:                                      │  │    │
│  │    │    - Execute tools (search_web, fetch_web_content)              │  │    │
│  │    │    - Add tool results to history                                │  │    │
│  │    │    - Re-send to LLM for final response                          │  │    │
│  │    │ d) Return assistant response                                    │  │    │
│  │    └─────────────────────────────────────────────────────────────────┘  │    │
│  └──────────────────────────────────┬──────────────────────────────────────┘    │
│                                     │                                            │
│                         Assistant response text                                  │
│                                     │                                            │
│                                     ▼                                            │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ 4. PERSISTENCE (ChatRepository)                                         │    │
│  │    Save user message + assistant response to Room database              │    │
│  │    Update session title (from first message)                            │    │
│  └──────────────────────────────────┬──────────────────────────────────────┘    │
│                                     │                                            │
│                                     ▼                                            │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ 5. TTS PLAYBACK (SharedTts)                                             │    │
│  │    ┌─────────────────────────────────────────────────────────────────┐  │    │
│  │    │ a) Pause ASR (prevent feedback loop)                            │  │    │
│  │    │ b) Generate speech with VITS model (streaming callback)          │  │    │
│  │    │ c) Play audio chunks via AudioTrack                              │  │    │
│  │    │ d) On completion → Resume ASR (follow-up window)                 │  │    │
│  │    └─────────────────────────────────────────────────────────────────┘  │    │
│  └──────────────────────────────────┬──────────────────────────────────────┘    │
│                                     │                                            │
│                                     ▼                                            │
│  ASSISTANT SPEAKS → User hears response → Can speak follow-up                    │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Component Dependencies & Initialization

The application uses manual dependency injection via [`SherpaApplication`](app/src/main/java/ee/taltech/sherpa_asr_tts/SherpaApplication.kt:12):

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                           SherpaApplication (Singleton)                          │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  Lazy-Initialized Dependencies:                                                  │
│                                                                                  │
│  ┌────────────────────────────────────────────────────────────────────────────┐ │
│  │                                                                            │ │
│  │  AppDatabase ──────────────► UserDao ─────────┐                           │ │
│  │       │                                       │                           │ │
│  │       ├──────────────────► ChatSessionDao ────┼──► ChatRepository         │ │
│  │       │                                       │                           │ │
│  │       └──────────────────► ChatMessageDao ────┘                           │ │
│  │                                                                            │ │
│  │  SessionManager ────────────────────────────────► UserRepository          │ │
│  │  (DataStore)                                                              │ │
│  │                                                                            │ │
│  └────────────────────────────────────────────────────────────────────────────┘ │
│                                                                                  │
│  ViewModel Creation (in MainActivity/Screens):                                   │
│                                                                                  │
│  ┌────────────────────────────────────────────────────────────────────────────┐ │
│  │                                                                            │ │
│  │  AuthViewModel(userRepository, sessionManager)                             │ │
│  │                                                                            │ │
│  │  ChatViewModel(SharedAsr, context, scope, chatRepository, userId)          │ │
│  │       │                                                                    │ │
│  │       ├── Creates SharedTts internally                                     │ │
│  │       └── Creates LLMService internally                                    │ │
│  │                                                                            │ │
│  └────────────────────────────────────────────────────────────────────────────┘ │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### State Management Architecture

The app uses Kotlin StateFlow for reactive state management:

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                            State Flow Architecture                               │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  SharedAsr                          ChatViewModel                                │
│  ┌─────────────────────────┐        ┌─────────────────────────────────────────┐ │
│  │ listeningState: Flow    │───────▶│ getListeningState()                     │ │
│  │ vadState: Flow          │───────▶│ getVadState()                           │ │
│  │ textFlow: Flow          │───────▶│ getAsrText() ──► Auto-process LLM       │ │
│  └─────────────────────────┘        │                                         │ │
│                                     │ currentSession: StateFlow               │─┼─▶ UI
│  SessionManager                     │ conversationHistoryFlow: StateFlow      │ │
│  ┌─────────────────────────┐        │ llmResponse: StateFlow                  │ │
│  │ isLoggedInFlow: Flow    │───────▶│ isLlmProcessing: StateFlow              │ │
│  │ currentUserFlow: Flow   │───────▶│ toolExecutionStatus: StateFlow          │ │
│  └─────────────────────────┘        └─────────────────────────────────────────┘ │
│                                                                                  │
│  AuthViewModel                      UI Screens                                   │
│  ┌─────────────────────────┐        ┌─────────────────────────────────────────┐ │
│  │ isLoggedIn: StateFlow   │───────▶│ Conditional navigation (login/chat)     │ │
│  │ currentUser: StateFlow  │───────▶│ Display user info in top bar            │ │
│  │ authState: StateFlow    │───────▶│ Show loading/error states               │ │
│  └─────────────────────────┘        └─────────────────────────────────────────┘ │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Thread/Coroutine Architecture

Different operations execute on specific dispatchers for optimal performance:

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                          Threading Architecture                                  │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  Main Thread (Dispatchers.Main)                                                  │
│  ├── UI rendering (Compose)                                                      │
│  ├── StateFlow emissions and collections                                         │
│  └── ViewModel state updates                                                     │
│                                                                                  │
│  IO Thread (Dispatchers.IO)                                                      │
│  ├── LLMService API calls (OkHttp)                                              │
│  ├── WebFetchService HTTP requests                                              │
│  ├── Room database operations                                                    │
│  └── DataStore read/write                                                        │
│                                                                                  │
│  Background Threads (via executors)                                              │
│  ├── AudioRecord capture loop (SharedAsr)                                        │
│  ├── Audio preprocessing (noise gate, AGC)                                       │
│  ├── sherpa-onnx recognizer decode loop                                          │
│  └── TTS audio generation (via generateWithCallback)                             │
│                                                                                  │
│  Native Threads (JNI/ONNX Runtime)                                               │
│  ├── OnlineRecognizer inference (encoder, decoder, joiner)                       │
│  ├── OfflineTts inference (VITS model)                                           │
│  └── ONNX Runtime thread pool (configurable threads)                             │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Tool Calling Architecture

The LLM can use tools to extend its capabilities:

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                          Tool Calling Flow                                       │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│  User: "What's the weather in Tallinn?"                                          │
│       │                                                                          │
│       ▼                                                                          │
│  ┌─────────────────────────────────────────────────────────────────────────┐    │
│  │ LLMService.sendMessageWithTools()                                        │    │
│  │                                                                          │    │
│  │   1. Send request with tools=[search_web, fetch_web_content]            │    │
│  │                                                                          │    │
│  │   2. LLM Response: tool_calls=[{name: "search_web", args: {...}}]       │    │
│  │            │                                                             │    │
│  │            ▼                                                             │    │
│  │   3. ToolExecutor.execute(toolCall)                                      │    │
│  │        ┌────────────────────────────────────────────────────────────┐   │    │
│  │        │ search_web:                                                 │   │    │
│  │        │   WebFetchService.searchDuckDuckGo(query)                   │   │    │
│  │        │   → Returns top 5 results + fetches #1 content              │   │    │
│  │        │                                                             │   │    │
│  │        │ fetch_web_content:                                          │   │    │
│  │        │   WebFetchService.fetchUrl(url)                             │   │    │
│  │        │   → Extracts text content (max 8000 chars)                  │   │    │
│  │        └────────────────────────────────────────────────────────────┘   │    │
│  │            │                                                             │    │
│  │            ▼                                                             │    │
│  │   4. Add tool results to conversation history                           │    │
│  │                                                                          │    │
│  │   5. Send again with tool_choice="none" (force text response)           │    │
│  │                                                                          │    │
│  │   6. Return final response to user                                       │    │
│  └─────────────────────────────────────────────────────────────────────────┘    │
│       │                                                                          │
│       ▼                                                                          │
│  Assistant: "The weather in Tallinn is currently..."                             │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Navigation Architecture

The app uses Jetpack Compose Navigation with conditional start destinations:

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                          Navigation Graph                                        │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                  │
│                    ┌─────────────────────────────────────┐                       │
│                    │         App Launch                  │                       │
│                    │   Check: isLoggedIn?                │                       │
│                    └─────────────┬───────────────────────┘                       │
│                                  │                                               │
│              ┌───────────────────┼───────────────────┐                           │
│              │ NO                │                   │ YES                       │
│              ▼                   │                   ▼                           │
│    ┌─────────────────┐           │         ┌─────────────────┐                   │
│    │   LoginScreen   │◀──────────┼─────────│   ChatScreen    │                   │
│    └────────┬────────┘           │         └────────┬────────┘                   │
│             │                    │                  │                            │
│    Register │         ┌─────────┴────────┐         │ Logout                      │
│             ▼         │                  │         │                             │
│    ┌─────────────────┐│    Success       │         │                             │
│    │ RegisterScreen  │├──────────────────┤         │                             │
│    └────────┬────────┘│                  │         │                             │
│             │         │                  │         │                             │
│             └─────────┴──────────────────┴─────────┘                             │
│                                                                                  │
│    From ChatScreen:                                                              │
│    ┌─────────────────────────────────────────────────────────────────────────┐  │
│    │                                                                          │  │
│    │  ChatScreen ─────────▶ HistoryScreen ─────────▶ (select session)         │  │
│    │      │                      │                         │                  │  │
│    │      │                      └─────────────────────────┘                  │  │
│    │      │                                                                   │  │
│    │      ├─────────────────▶ MemoryScreen ─────────▶ (back)                 │  │
│    │      │                                                                   │  │
│    │      └─────────────────▶ AsrTtsTestScreen ─────▶ (back)                 │  │
│    │                                                                          │  │
│    └─────────────────────────────────────────────────────────────────────────┘  │
│                                                                                  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

### Simple Pipeline Diagram

For a quick reference, here's the core voice assistant pipeline:

```
┌─────────────────────────────────────────────────────────────────────────┐
│                           Android App                                    │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                          │
│  ┌──────────────────────────────────────────────────────────────────┐   │
│  │                     ASR Pipeline (SharedAsr)                      │   │
│  │                                                                    │   │
│  │  ┌─────────┐   ┌─────────┐   ┌─────────┐   ┌──────────────────┐  │   │
│  │  │  Audio  │──▶│ Prepro- │──▶│   VAD   │──▶│  OnlineRecognizer│  │   │
│  │  │ Capture │   │ cessing │   │(Energy) │   │   (Zipformer2)   │  │   │
│  │  └─────────┘   └─────────┘   └─────────┘   └──────────────────┘  │   │
│  │       │             │             │                  │            │   │
│  │   AudioRecord   NoiseGate      Speech          Transducer        │   │
│  │   16kHz/16bit   + AGC        Detection      Encoder/Decoder      │   │
│  └──────────────────────────────────────────────────────────────────┘   │
│                              │                                           │
│                              ▼                                           │
│  ┌──────────┐         ┌──────────┐         ┌──────────┐                 │
│  │   LLM    │────────▶│   TTS    │────────▶│  Audio   │                 │
│  │ Service  │         │  (VITS)  │         │  Output  │                 │
│  └──────────┘         └──────────┘         └──────────┘                 │
│                                                                          │
├─────────────────────────────────────────────────────────────────────────┤
│                      sherpa-onnx JNI Library                             │
│              (libsherpa-onnx-jni.so + libonnxruntime.so)                │
└─────────────────────────────────────────────────────────────────────────┘
```

## ASR (Automatic Speech Recognition)

The ASR system uses sherpa-onnx with a streaming Zipformer2 transducer model for real-time Estonian-English speech recognition.

### ASR Pipeline Overview

```
┌───────────────────────────────────────────────────────────────────────────┐
│                         Complete ASR Pipeline                              │
├───────────────────────────────────────────────────────────────────────────┤
│                                                                            │
│  1. AUDIO CAPTURE                                                          │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ AudioRecord (VOICE_RECOGNITION source)                              │   │
│  │ • Sample Rate: 16000 Hz                                             │   │
│  │ • Format: PCM 16-bit mono                                           │   │
│  │ • Buffer: 4x minimum size (prevents dropouts on slow hardware)      │   │
│  │ • Hardware effects: NoiseSuppressor + AutomaticGainControl (if avail)│  │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  2. AUDIO PREPROCESSING                                                    │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ a) Convert to float: samples[i] / 32768.0f → [-1.0, 1.0]           │   │
│  │ b) Noise Gate: Attenuate samples below threshold (0.005)            │   │
│  │ c) Software AGC: Normalize to target RMS level (0.15)               │   │
│  │    - Calculates current RMS energy                                   │   │
│  │    - Applies gain with soft clipping to prevent distortion          │   │
│  │    - Attack time: 10ms, Release time: 100ms                         │   │
│  │    - Gain range: 0.5x to 10x                                         │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  3. VOICE ACTIVITY DETECTION (SimpleVad)                                   │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ Energy-based VAD with Zero Crossing Rate analysis                   │   │
│  │ • RMS energy threshold (adaptive to noise floor)                    │   │
│  │ • ZCR threshold to distinguish speech from noise                    │   │
│  │ • State machine: SILENCE → SPEECH_START → SPEECH → SPEECH_END       │   │
│  │ • Configurable frame thresholds for start/end detection             │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                    Speech detected? │                                      │
│                    ┌────────────────┼────────────────┐                     │
│                    │ YES            │                │ NO                  │
│                    ▼                │                ▼                     │
│  4. ASR PROCESSING                  │    Skip frame (save CPU)             │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ OnlineStream.acceptWaveform(samples, sampleRate=16000)              │   │
│  │                                                                      │   │
│  │ ┌──────────────────────────────────────────────────────────────┐   │   │
│  │ │                  OnlineRecognizer                             │   │   │
│  │ │  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐           │   │   │
│  │ │  │   Feature   │  │  Encoder    │  │  Decoder    │           │   │   │
│  │ │  │  Extraction │─▶│(Zipformer2) │─▶│  + Joiner   │           │   │   │
│  │ │  │  (80-dim)   │  │  (int8)     │  │  (int8)     │           │   │   │
│  │ │  └─────────────┘  └─────────────┘  └─────────────┘           │   │   │
│  │ │        │                │                 │                   │   │   │
│  │ │  Mel filterbanks   Acoustic model   Transducer output        │   │   │
│  │ │  + small dither    embeddings      token predictions         │   │   │
│  │ └──────────────────────────────────────────────────────────────┘   │   │
│  │                                                                      │   │
│  │ Decoding: greedy_search (fast) or modified_beam_search (accurate)   │   │
│  │ Max decode iterations per frame: 5 (prevents blocking on slow HW)   │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  5. ENDPOINT DETECTION                                                     │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ Rules for detecting end of utterance:                               │   │
│  │ • Rule 1: 2.4s silence without any speech → endpoint                │   │
│  │ • Rule 2: 1.8s silence after speech detected → endpoint             │   │
│  │ • Rule 3: 25s max utterance length → forced endpoint                │   │
│  │                                                                      │   │
│  │ VAD-enhanced: Also ends when VAD detects SPEECH_END + has text      │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  6. OUTPUT                                                                 │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ Partial results: Emitted as text changes during speech              │   │
│  │ Final result: Emitted with "final: " prefix when endpoint detected  │   │
│  │ Wake word: Emitted as "wake_word_detected" when detected            │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                                                            │
└───────────────────────────────────────────────────────────────────────────┘
```

### ASR Model Configuration

The app uses a streaming Zipformer2 transducer model optimized for on-device inference:

| Component | File | Description |
|-----------|------|-------------|
| Encoder | `encoder.int8.onnx` | Zipformer2 encoder (int8 quantized) |
| Decoder | `decoder.int8.onnx` | Transducer decoder (int8 quantized) |
| Joiner | `joiner.int8.onnx` | Transducer joiner (int8 quantized) |
| Tokens | `tokens.txt` | BPE vocabulary for Estonian-English |

**Model Settings:**
- Model type: `zipformer2` (transducer architecture)
- Decoding method: `greedy_search` (faster than beam search, suitable for real-time)
- Feature dimension: 80 (mel filterbanks)
- Dither: 0.0001 (small noise for numerical stability)
- Threads: Auto-detected (max 2 to leave resources for other tasks)

### Listening States

The ASR operates in different states based on user interaction:

```
                    ┌──────────────────────┐
                    │       STOPPED        │◀────────────────────┐
                    │  (Not listening)     │                     │
                    └──────────┬───────────┘                     │
                               │                                 │
                    User taps mic button                         │
                               │                                 │
                               ▼                                 │
                    ┌──────────────────────┐                     │
         ┌─────────│  ACTIVELY_LISTENING  │─────────┐           │
         │         │  (Processing speech) │         │           │
         │         └──────────┬───────────┘         │           │
         │                    │                     │           │
    Wake word              Final                 No speech      │
    disabled              result                for 5s          │
         │                    │                     │           │
         │                    ▼                     │           │
         │         ┌──────────────────────┐         │           │
         │         │  FOLLOW_UP_WINDOW    │─────────┼───────────┘
         │         │  (5s to continue)    │         │
         │         └──────────┬───────────┘         │
         │                    │                     │
         │              User speaks                 │
         │                    │                     │
         │                    ▼                     │
         │         ┌──────────────────────┐         │
         └────────▶│ WAITING_FOR_WAKE_WORD│◀────────┘
                   │ (Only wake word mode)│
                   └──────────────────────┘
                               │
                         Says "Hei Robot"
                               │
                               ▼
                   ┌──────────────────────┐
                   │  ACTIVELY_LISTENING  │
                   └──────────────────────┘
```

**State Descriptions:**
- `STOPPED`: ASR is completely stopped, no audio processing
- `WAITING_FOR_WAKE_WORD`: Listening only for wake word ("Hei Robot")
- `ACTIVELY_LISTENING`: Full speech recognition active
- `FOLLOW_UP_WINDOW`: 5-second window where user can speak without wake word
- `PAUSED`: Temporarily paused (during TTS playback or manual mute)

### Wake Word Detection

Supported wake word variations (case-insensitive):
- "Hei Robot" (Estonian)
- "Hey Robot" (English)
- "Ei Robot" (common misrecognition)
- "Hei Roboti" (Estonian variant)

## TTS (Text-to-Speech)

The TTS system uses sherpa-onnx with a VITS (Variational Inference with adversarial learning for end-to-end Text-to-Speech) model for Estonian speech synthesis.

### TTS Pipeline Overview

```
┌───────────────────────────────────────────────────────────────────────────┐
│                         Complete TTS Pipeline                              │
├───────────────────────────────────────────────────────────────────────────┤
│                                                                            │
│  1. TEXT INPUT                                                             │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ Input Text String (Estonian)                                        │   │
│  │ • Text is trimmed before processing                                 │   │
│  │ • Passed to VITS model with speaker ID and speed parameters         │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  2. VITS MODEL PROCESSING                                                  │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ OfflineTts (VITS Architecture)                                      │   │
│  │                                                                      │   │
│  │ ┌──────────────────────────────────────────────────────────────┐   │   │
│  │ │                  VITS Model Pipeline                          │   │   │
│  │ │  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐           │   │   │
│  │ │  │   Text      │  │  Duration   │  │   Decoder   │           │   │   │
│  │ │  │  Encoder    │─▶│  Predictor  │─▶│  (HiFi-GAN) │           │   │   │
│  │ │  │ (Phonemes)  │  │  + Flow     │  │  Vocoder    │           │   │   │
│  │ │  └─────────────┘  └─────────────┘  └─────────────┘           │   │   │
│  │ │        │                │                 │                   │   │   │
│  │ │  Text to phoneme   Prosody/rhythm    Waveform generation     │   │   │
│  │ │  conversion        prediction        from mel-spectrogram    │   │   │
│  │ └──────────────────────────────────────────────────────────────┘   │   │
│  │                                                                      │   │
│  │ Parameters:                                                          │   │
│  │ • Speaker ID (sid): Voice selection for multi-speaker models        │   │
│  │ • Speed: Playback rate multiplier (1.0 = normal)                    │   │
│  │ • Noise Scale: 0.667 (controls expressiveness variation)            │   │
│  │ • Noise Scale W: 0.8 (controls duration variation)                  │   │
│  │ • Length Scale: 1.0 (controls overall speech rate)                  │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  3. STREAMING CALLBACK                                                     │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ generateWithCallback() - Real-time audio streaming                  │   │
│  │ • Model generates audio in chunks                                   │   │
│  │ • Each chunk triggers callback function                             │   │
│  │ • Callback writes directly to AudioTrack                            │   │
│  │ • Enables low-latency playback (audio plays while generating)       │   │
│  │ • Returns 1 to continue, 0 to stop generation                       │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  4. AUDIO OUTPUT                                                           │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ AudioTrack Configuration                                            │   │
│  │ • Sample Rate: Model's native rate (typically 22050 Hz)             │   │
│  │ • Format: PCM Float (32-bit floating point)                         │   │
│  │ • Channel: Mono (CHANNEL_OUT_MONO)                                  │   │
│  │ • Mode: MODE_STREAM (real-time playback)                            │   │
│  │ • Content Type: CONTENT_TYPE_SPEECH                                 │   │
│  │ • Usage: USAGE_MEDIA                                                │   │
│  │ • Buffer: Minimum buffer size for the sample rate                   │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                    │                                       │
│                                    ▼                                       │
│  5. PLAYBACK CONTROL                                                       │
│  ┌────────────────────────────────────────────────────────────────────┐   │
│  │ • Stop flag: Set to interrupt playback mid-generation               │   │
│  │ • Completion callback: Notified when TTS finishes                   │   │
│  │ • Pause/Flush: Track paused and flushed before new playback         │   │
│  │ • Thread: Generation runs on separate thread to avoid blocking UI   │   │
│  └────────────────────────────────────────────────────────────────────┘   │
│                                                                            │
└───────────────────────────────────────────────────────────────────────────┘
```

### TTS Model Configuration

The app uses a VITS model trained on Estonian Common Voice data:

| Component | File | Description |
|-----------|------|-------------|
| Model | `model.onnx` | VITS neural network (encoder + decoder + vocoder) |
| Tokens | `tokens.txt` | Character/phoneme vocabulary |

**Model Settings:**
- Model type: `VITS` (end-to-end TTS architecture)
- Model directory: `vits-coqui-et-cv` (Coqui TTS trained on Estonian CV)
- Threads: 2 (configurable, more for Kokoro/Kitten models)
- Provider: `cpu` (ONNX Runtime CPU execution)
- Debug: Enabled for logging

**VITS Parameters:**
- `noiseScale`: 0.667 - Controls stochastic variation in speech (expressiveness)
- `noiseScaleW`: 0.8 - Controls stochastic variation in duration
- `lengthScale`: 1.0 - Controls overall speaking rate (lower = faster)

### Supported TTS Model Types

The sherpa-onnx library supports multiple TTS architectures:

| Model Type | Description | Use Case |
|------------|-------------|----------|
| **VITS** | End-to-end TTS with adversarial training | General purpose, good quality |
| **Matcha** | Flow-matching based TTS | Higher quality, needs vocoder |
| **Kokoro** | Multi-voice TTS | Multiple speaker voices |
| **Kitten** | Lightweight multi-voice | Fast multi-speaker synthesis |

### TTS Flow Diagram

```
User/LLM Response Text
         │
         ▼
┌─────────────────┐
│   SharedTts     │
│ generateAndPlay │
└────────┬────────┘
         │
         ▼
┌─────────────────┐     ┌─────────────────┐
│  Track.pause()  │────▶│  Track.flush()  │──┐
└─────────────────┘     └─────────────────┘  │
                                              │
         ┌────────────────────────────────────┘
         │
         ▼
┌─────────────────────────────────────────────┐
│          Background Thread                   │
│  ┌───────────────────────────────────────┐  │
│  │ tts.generateWithCallback(             │  │
│  │   text,                               │  │
│  │   speakerId,                          │  │
│  │   speed,                              │  │
│  │   callback                            │  │
│  │ )                                     │  │
│  └───────────────────────────────────────┘  │
└─────────────────┬───────────────────────────┘
                  │
     For each audio chunk:
                  │
                  ▼
         ┌───────────────┐
         │   callback()  │
         │ FloatArray    │
         └───────┬───────┘
                 │
                 ▼
    ┌────────────────────────┐
    │ track.write(samples,   │
    │   WRITE_BLOCKING)      │
    └────────────┬───────────┘
                 │
       stopped?  │
    ┌────────────┼────────────┐
    │ NO         │            │ YES
    │            │            │
    ▼            │            ▼
  return 1       │      track.stop()
  (continue)     │      return 0
                 │
                 ▼
       All chunks processed
                 │
                 ▼
    ┌────────────────────────┐
    │ ttsCompletionCallback  │
    │      ?.invoke()        │
    └────────────────────────┘
```

### TTS Usage

```kotlin
// Initialize TTS
val tts = SharedTts(context, coroutineScope)

// Generate and play speech
tts.generateAndPlay(
    text = "Tere! Kuidas sul läheb?",
    speakerId = 0,      // Voice selection (0 for single-speaker models)
    speed = 1.0f        // Normal speed (0.5 = half speed, 2.0 = double speed)
)

// Set completion callback (called when TTS finishes)
tts.setTtsCompletionCallback {
    // Handle TTS completion (e.g., resume ASR listening)
    Log.d("TTS", "Speech synthesis completed")
}

// Stop playback programmatically
// Set stopped = true to interrupt current playback
```

### TTS Logging

The TTS includes detailed logging for latency analysis, useful for debugging and performance optimization.

#### Logged Timestamps
- `ttsRequestTs`: When text was submitted for synthesis
- `audioStartTs`: When first audio chunk started playing
- `audioEndTs`: When all audio chunks finished playing

#### Latency Metrics
From these timestamps, you can calculate:
- **Synthesis Latency**: `audioStartTs - ttsRequestTs` (time to first audio)
- **Total Duration**: `audioEndTs - ttsRequestTs` (total processing time)
- **Audio Duration**: `audioEndTs - audioStartTs` (actual playback time)

#### Enabling TTS Logging
```kotlin
// Enable logging with session ID
tts.enableLogging(sessionId = "test-session-123", testCaseId = "testCase1")

// Start new logging session for each test
tts.startNewLoggingSession(testCaseId = "testCase2")

// Collect log entries
tts.ttsLogEntries.collect { logEntry ->
    println("TTS Log: ${logEntry.toJson()}")
}

// Disable logging
tts.disableLogging()

// Log interrupted playback
tts.stopAndLogInterrupted()

// Log errors
tts.finalizeLogWithError(TtsStatus.ERROR, "Synthesis failed")
```

#### TTS Log Entry Fields
| Field | Description |
|-------|-------------|
| `sessionId` | Unique session identifier |
| `testCaseId` | Optional test case identifier |
| `inputText` | Text that was synthesized |
| `ttsRequestTs` | Timestamp when synthesis was requested |
| `audioStartTs` | Timestamp when audio playback started |
| `audioEndTs` | Timestamp when audio playback ended |
| `modelName` | TTS model used (e.g., "vits-coqui-et-cv") |
| `speakerId` | Speaker voice ID |
| `speed` | Playback speed multiplier |
| `sampleRate` | Audio sample rate in Hz |
| `status` | Completion status (SUCCESS, INTERRUPTED, ERROR) |

## Voice Activity Detection (VAD)

The app uses a simple energy-based VAD for improved speech detection. This is a pure Kotlin implementation that doesn't require additional native libraries.

### How It Works
- **RMS Energy Detection**: Calculates the root mean square energy of audio frames
- **Zero Crossing Rate (ZCR)**: Measures signal transitions to distinguish speech from noise (speech typically has lower ZCR than noise)
- **Adaptive Threshold**: Automatically adjusts to ambient noise levels over time
- **State Machine**: Tracks speech start/end with configurable frame thresholds

### VAD Algorithm

```
For each audio frame (200ms chunks):

1. Calculate RMS Energy:
   energy = sqrt(sum(sample²) / numSamples)

2. Calculate Zero Crossing Rate:
   zcr = count(sign changes) / numSamples

3. Update adaptive threshold:
   If not speaking:
     noiseFloor = 0.99 * noiseFloor + 0.01 * energy
     adaptedThreshold = max(baseThreshold, noiseFloor * 3)

4. Detect speech:
   isSpeech = (energy > adaptedThreshold) AND (zcr < zcrThreshold)

5. Update state machine:
   - SILENCE → SPEECH_START: speechFrames >= startThreshold
   - SPEECH_START → SPEECH: immediately
   - SPEECH → SPEECH_END: silenceFrames >= endThreshold
   - SPEECH_END → SILENCE: immediately
```

### Benefits
- **Better speech boundary detection**: More accurate start/end of speech
- **Reduced false triggers**: Filters out background noise
- **Lower CPU usage**: Only processes audio when speech is detected
- **Improved wake word detection**: More reliable activation
- **No additional models required**: Pure Kotlin implementation
- **Adaptive to environment**: Adjusts to ambient noise automatically

### VAD States
- `SILENCE`: No speech detected
- `SPEECH_START`: Speech just started (triggers ASR logging)
- `SPEECH`: Speech is ongoing
- `SPEECH_END`: Speech just ended (triggers final result processing)

### Configuration Presets

| Preset | Energy Threshold | ZCR Threshold | Start Frames | End Frames | Use Case |
|--------|-----------------|---------------|--------------|------------|----------|
| **Default** | 0.01 | 0.10 | 3 | 15 | Balanced for most environments |
| **Sensitive** | 0.003 | 0.12 | 2 | 8 | Quieter speech, noisy environments |
| **Strict** | 0.02 | 0.15 | 4 | 20 | Clear speech, minimal false triggers |
| **Ultra-Sensitive** | 0.002 | 0.15 | 1 | 12 | Temi robot with external mic |

### VAD Configuration in Code

```kotlin
// Set VAD preset
asr.setVadPreset("ultra_sensitive")  // For Temi robot
asr.setVadPreset("sensitive")        // More sensitive to speech
asr.setVadPreset("strict")           // Requires clearer speech
asr.setVadPreset("default")          // Balanced

// Enable/disable VAD
asr.setVadEnabled(true)

// Check VAD state
val state = asr.getVadState()  // Returns VadState enum
```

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

## Audio Preprocessing

The ASR includes software audio preprocessing to improve recognition quality, especially for challenging audio environments.

### Noise Gate
Attenuates samples below a threshold to reduce background noise:
```kotlin
// Samples below threshold are attenuated to 10%
if (abs(sample) < 0.005f) {
    sample * 0.1f
} else {
    sample
}
```

### Software AGC (Automatic Gain Control)
Normalizes audio levels to improve recognition of quiet speech:

**Parameters:**
- Target RMS level: 0.15 (configurable)
- Attack time: 10ms (fast response to loud sounds)
- Release time: 100ms (slower recovery)
- Gain range: 0.5x to 10x
- Soft clipping to prevent distortion

```kotlin
// Configure AGC
asr.setSoftwareAgcEnabled(true)
asr.setAgcTargetLevel(0.15f)  // Target RMS level
```

### Hardware Audio Effects
When available, the app also enables hardware audio effects:
- **NoiseSuppressor**: Hardware-based noise reduction
- **AutomaticGainControl**: Hardware-based level normalization

These are enabled automatically when the device supports them.

## ASR Logging

The ASR includes detailed logging for latency analysis, useful for debugging and performance optimization.

### Logged Timestamps
- `audioCaptureStartTs`: When audio recording started
- `speechDetectedTs`: When VAD detected speech start
- `firstPartialTs`: When first partial result was received
- `speechEndTs`: When VAD detected speech end
- `finalResultTs`: When final transcription was ready

### Latency Metrics
From these timestamps, you can calculate:
- **VAD Latency**: `speechDetectedTs - audioCaptureStartTs`
- **First Response Latency**: `firstPartialTs - speechDetectedTs`
- **Total Latency**: `finalResultTs - audioCaptureStartTs`

### Enabling Logging
```kotlin
// Enable logging with session ID
asr.enableLogging(sessionId = "test-session-123", testCaseId = "testCase1")

// Start new logging session for each test
asr.startNewLoggingSession(testCaseId = "testCase2")

// Collect log entries
asr.asrLogEntries.collect { logEntry ->
    println("ASR Log: ${logEntry.toJson()}")
}

// Disable logging
asr.disableLogging()
```

## Setup

### Prerequisites
- Android Studio Arctic Fox or later
- Android SDK 21+
- NDK for native library support

### Model Files

The following model files need to be placed in `app/src/main/assets/`:

1. **ASR Model** (`streaming-zipformer-int8.et-en/`)
   - Estonian-English streaming Zipformer model (int8 quantized)
   - Files: `encoder.int8.onnx`, `decoder.int8.onnx`, `joiner.int8.onnx`, `tokens.txt`

2. **TTS Model** (`vits-coqui-et-cv/`)
   - Estonian VITS TTS model

### Alternative ASR Models
The app also supports non-quantized models (larger but potentially more accurate):
- `streaming-zipformer-large.et-en/` - Large model with `encoder.onnx`, `decoder.onnx`, `joiner.onnx`

To switch models, modify [`OnlineModelConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OnlineModelConfig.kt:27):
```kotlin
val modelDir = "streaming-zipformer-int8.et-en"  // or "streaming-zipformer-large.et-en"
```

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

## Performance Considerations

### Slow Hardware Optimizations
The ASR includes several optimizations for devices with limited processing power (e.g., Temi robot):

1. **Larger Audio Buffer**: 4x minimum buffer size prevents dropouts
2. **Frame Dropping**: Skips preprocessing when falling behind
3. **Limited Decode Iterations**: Max 5 iterations per frame to prevent blocking
4. **Greedy Decoding**: Uses `greedy_search` instead of `beam_search` for speed
5. **200ms Frame Intervals**: Larger chunks reduce CPU overhead

### Performance Monitoring
```kotlin
// Get current performance stats
val stats = asr.getPerformanceStats()
// Returns: processingLatencyMs, droppedFrames, isProcessingBehind, audioLevel

// Reset counters
asr.resetPerformanceStats()

// Monitor processing latency via Flow
asr.processingLatency.collect { latencyMs ->
    if (latencyMs > 200) Log.w("ASR", "Processing falling behind")
}
```

## Key Classes

### ASR Components

| Class | File | Purpose |
|-------|------|---------|
| `SharedAsr` | [`SharedAsr.kt`](app/src/main/java/ee/taltech/sherpa_asr_tts/SharedAsr.kt) | Main ASR orchestrator with VAD integration |
| `SimpleVad` | [`SimpleVad.kt`](app/src/main/java/ee/taltech/sherpa_asr_tts/SimpleVad.kt) | Energy-based voice activity detection |
| `OnlineRecognizer` | [`OnlineRecognizer.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OnlineRecognizer.kt) | JNI wrapper for sherpa-onnx recognizer |
| `OnlineStream` | [`OnlineStream.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OnlineStream.kt) | Audio stream handler for recognizer |
| `OnlineRecognizerConfig` | [`OnlineRecognizerConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OnlineRecognizerConfig.kt) | Recognizer configuration |
| `OnlineModelConfig` | [`OnlineModelConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OnlineModelConfig.kt) | Model paths and settings |
| `FeatureConfig` | [`FeatureConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/FeatureConfig.kt) | Feature extraction settings |
| `EndpointConfig` | [`EndpointConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/EndpointConfig.kt) | Endpoint detection rules |

### TTS Components

| Class | File | Purpose |
|-------|------|---------|
| `SharedTts` | [`SharedTts.kt`](app/src/main/java/ee/taltech/sherpa_asr_tts/SharedTts.kt) | Main TTS orchestrator with audio playback |
| `OfflineTts` | [`OfflineTts.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OfflineTts.kt) | JNI wrapper for sherpa-onnx TTS engine |
| `OfflineTtsConfig` | [`OfflineTtsConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OfflineTtsConfig.kt) | TTS configuration factory |
| `OfflineTtsModelConfig` | [`OfflineTtsModelConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OfflineTtsModelConfig.kt) | Model type selection and settings |
| `OfflineTtsVitsModelConfig` | [`OfflineTtsVitsModelConfig.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/OfflineTtsVitsModelConfig.kt) | VITS model parameters |
| `GeneratedAudio` | [`GeneratedAudio.kt`](app/src/main/java/com/k2fsa/sherpa/onnx/GeneratedAudio.kt) | Audio output container (samples + sample rate) |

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
- Beam search decoding option for improved accuracy
- Hotwords support for better name/command recognition

## License

MIT License
