package ee.taltech.sherpa_asr_tts

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import ee.taltech.sherpa_asr_tts.navigation.AppNavigation
import ee.taltech.sherpa_asr_tts.ui.auth.AuthViewModel
import ee.taltech.sherpa_asr_tts.ui.chat.ChatScreen
import ee.taltech.sherpa_asr_tts.ui.chat.ChatViewModel
import ee.taltech.sherpa_asr_tts.ui.history.ChatHistoryScreen
import ee.taltech.sherpa_asr_tts.ui.memory.MemoryScreen
import ee.taltech.sherpa_asr_tts.ui.testing.AsrTtsTestScreen
import ee.taltech.sherpa_asr_tts.ui.testing.AsrTtsTestViewModel
import ee.taltech.sherpa_asr_tts.ui.theme.SherpaasrttsTheme
import kotlinx.coroutines.GlobalScope

class MainActivity : ComponentActivity() {

    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
    }
    
    private val hasAudioPermission = mutableStateOf(false)
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        hasAudioPermission.value = isGranted
        if (isGranted) {
            Log.i(TAG, "RECORD_AUDIO permission granted")
        } else {
            Log.e(TAG, "RECORD_AUDIO permission denied")
        }
    }
    
    private val authViewModel by viewModels<AuthViewModel>(
        factoryProducer = {
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val app = application as SherpaApplication
                    return AuthViewModel(
                        app.userRepository,
                        app.sessionManager
                    ) as T
                }
            }
        }
    )
    
    // ChatViewModel will be created once we have a logged-in user
    private var chatViewModel: ChatViewModel? = null
    
    private fun getOrCreateChatViewModel(userId: String): ChatViewModel {
        val existingVm = chatViewModel
        if (existingVm != null) {
            return existingVm
        }
        
        val app = application as SherpaApplication
        val newVm = ChatViewModel(
            asr = SharedAsr(applicationContext, GlobalScope, hasAudioPermission.value),
            context = applicationContext,
            externalScope = GlobalScope,
            chatRepository = app.chatRepository,
            userId = userId
        )
        chatViewModel = newVm
        if (hasAudioPermission.value) {
            newVm.startListeningForFinalSentences()
        }
        return newVm
    }
    
    // Clear ChatViewModel on logout
    private fun clearChatViewModel() {
        chatViewModel = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Check and request audio permission
        checkAndRequestAudioPermission()
        
        setContent {
            SherpaasrttsTheme {
                val currentUser by authViewModel.currentUser.collectAsState()
                
                AppNavigation(
                    authViewModel = authViewModel,
                    chatContent = { onNavigateToHistory, onNavigateToMemory, onNavigateToAsrTtsTest, onLogout ->
                        val user = currentUser
                        if (user != null) {
                            val chatVm = getOrCreateChatViewModel(user.id)
                            ChatScreen(
                                chatViewModel = chatVm,
                                currentUser = user,
                                onNavigateToHistory = onNavigateToHistory,
                                onNavigateToMemory = onNavigateToMemory,
                                onNavigateToAsrTtsTest = onNavigateToAsrTtsTest,
                                onLogout = {
                                    clearChatViewModel()
                                    onLogout()
                                }
                            )
                        }
                    },
                    historyContent = { onNavigateToChat, onSelectSession ->
                        val user = currentUser
                        if (user != null) {
                            val chatVm = getOrCreateChatViewModel(user.id)
                            ChatHistoryScreen(
                                chatViewModel = chatVm,
                                onNavigateBack = onNavigateToChat,
                                onSelectSession = { sessionId ->
                                    chatVm.loadSession(sessionId)
                                    onSelectSession(sessionId)
                                }
                            )
                        }
                    },
                    memoryContent = { onNavigateBack ->
                        MemoryScreen(
                            onNavigateBack = onNavigateBack
                        )
                    },
                    asrTtsTestContent = { onNavigateBack ->
                        AsrTtsTestScreen(
                            viewModel = AsrTtsTestViewModel(
                                context = applicationContext,
                                externalScope = GlobalScope,
                                hasAudioPermission = hasAudioPermission.value
                            ),
                            onNavigateBack = onNavigateBack
                        )
                    }
                )
            }
        }
    }
    
    private fun checkAndRequestAudioPermission() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED -> {
                hasAudioPermission.value = true
                Log.i(TAG, "RECORD_AUDIO permission already granted")
            }
            shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) -> {
                // Show rationale if needed, then request
                Log.i(TAG, "Showing permission rationale")
                requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            else -> {
                // Request the permission
                Log.i(TAG, "Requesting RECORD_AUDIO permission")
                requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}