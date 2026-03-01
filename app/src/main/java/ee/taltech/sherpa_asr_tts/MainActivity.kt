package ee.taltech.sherpa_asr_tts

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import ee.taltech.sherpa_asr_tts.navigation.AppNavigation
import ee.taltech.sherpa_asr_tts.ui.auth.AuthViewModel
import ee.taltech.sherpa_asr_tts.ui.chat.ChatScreen
import ee.taltech.sherpa_asr_tts.ui.chat.ChatViewModel
import ee.taltech.sherpa_asr_tts.ui.history.ChatHistoryScreen
import ee.taltech.sherpa_asr_tts.ui.memory.MemoryScreen
import ee.taltech.sherpa_asr_tts.ui.theme.SherpaasrttsTheme
import kotlinx.coroutines.GlobalScope

class MainActivity : ComponentActivity() {

    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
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
            asr = SharedAsr(applicationContext, GlobalScope),
            context = applicationContext,
            externalScope = GlobalScope,
            chatRepository = app.chatRepository,
            userId = userId
        )
        chatViewModel = newVm
        newVm.startListeningForFinalSentences()
        return newVm
    }
    
    // Clear ChatViewModel on logout
    private fun clearChatViewModel() {
        chatViewModel = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SherpaasrttsTheme {
                val currentUser by authViewModel.currentUser.collectAsState()
                
                AppNavigation(
                    authViewModel = authViewModel,
                    chatContent = { onNavigateToHistory, onNavigateToMemory, onLogout ->
                        val user = currentUser
                        if (user != null) {
                            val chatVm = getOrCreateChatViewModel(user.id)
                            ChatScreen(
                                chatViewModel = chatVm,
                                currentUser = user,
                                onNavigateToHistory = onNavigateToHistory,
                                onNavigateToMemory = onNavigateToMemory,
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
                    }
                )
            }
        }
    }
}