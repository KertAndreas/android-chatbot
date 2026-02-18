package ee.taltech.sherpa_asr_tts.ui.chat

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import ee.taltech.sherpa_asr_tts.AsrListeningState
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.User
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/**
 * Main chat screen with permissions check wrapper
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ChatScreen(
    chatViewModel: ChatViewModel,
    currentUser: User?,
    onNavigateToHistory: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionStates = rememberMultiplePermissionsState(
        listOf(
            android.Manifest.permission.RECORD_AUDIO,
        )
    )
    
    if (permissionStates.allPermissionsGranted) {
        ChatContent(
            chatViewModel = chatViewModel,
            currentUser = currentUser,
            onNavigateToHistory = onNavigateToHistory,
            onLogout = onLogout,
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = "Please grant all permissions!")
            Button(onClick = {
                permissionStates.launchMultiplePermissionRequest()
            }) {
                Text(text = "Grant permissions")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun ChatContent(
    chatViewModel: ChatViewModel,
    currentUser: User?,
    onNavigateToHistory: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val text = chatViewModel.getAsrText()
        .filter { !it.startsWith("final:") }
        .collectAsState(initial = "-")

    val finalText = chatViewModel.getAsrText()
        .filter { it.startsWith("final: ") }
        .map { it.removePrefix("final: ") }
        .collectAsState(initial = "-")

    val focusManager = LocalFocusManager.current
    val currentSession by chatViewModel.currentSession.collectAsState()
    val isLoadingSession by chatViewModel.isLoadingSession.collectAsState()
    val listeningState by chatViewModel.getListeningState().collectAsState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentSession?.title ?: "New Chat",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        currentUser?.let { user ->
                            Text(
                                text = user.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    // New Chat button
                    IconButton(onClick = { chatViewModel.startNewSession() }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Chat"
                        )
                    }
                    // History button
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Chat History"
                        )
                    }
                    // Logout button
                    IconButton(onClick = onLogout) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Logout"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { innerPadding ->
        if (isLoadingSession) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .padding(Dp(16f))
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { focusManager.clearFocus() }
                    ),
                horizontalAlignment = Alignment.Start
            ) {
                // Listening state indicator
                ListeningStateIndicator(listeningState = listeningState)
                
                // Settings dropdown
                SettingsDropdown(chatViewModel = chatViewModel)
                
                // Chat interface showing conversation history
                ChatInterface(chatViewModel = chatViewModel, modifier = Modifier.weight(1f))
                
                // LLM Response Section
                LlmResponseView(chatViewModel = chatViewModel, finalText = finalText.value)
            }
        }
    }
}

@Composable
fun ListeningStateIndicator(listeningState: AsrListeningState, modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "listening")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    
    val backgroundColor by animateColorAsState(
        targetValue = when (listeningState) {
            AsrListeningState.WAITING_FOR_WAKE_WORD -> MaterialTheme.colorScheme.surfaceVariant
            AsrListeningState.ACTIVELY_LISTENING -> MaterialTheme.colorScheme.primaryContainer
            AsrListeningState.FOLLOW_UP_WINDOW -> MaterialTheme.colorScheme.tertiaryContainer
            AsrListeningState.PAUSED -> MaterialTheme.colorScheme.errorContainer
        },
        label = "bgColor"
    )
    
    val iconColor by animateColorAsState(
        targetValue = when (listeningState) {
            AsrListeningState.WAITING_FOR_WAKE_WORD -> MaterialTheme.colorScheme.onSurfaceVariant
            AsrListeningState.ACTIVELY_LISTENING -> MaterialTheme.colorScheme.primary
            AsrListeningState.FOLLOW_UP_WINDOW -> MaterialTheme.colorScheme.tertiary
            AsrListeningState.PAUSED -> MaterialTheme.colorScheme.error
        },
        label = "iconColor"
    )
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = Dp(8f)),
        colors = CardDefaults.cardColors(containerColor = backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dp(16f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Dp(48f))
                    .scale(if (listeningState == AsrListeningState.ACTIVELY_LISTENING ||
                               listeningState == AsrListeningState.FOLLOW_UP_WINDOW) pulseScale else 1f)
                    .background(iconColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (listeningState == AsrListeningState.PAUSED)
                        Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Microphone status",
                    tint = iconColor,
                    modifier = Modifier.size(Dp(28f))
                )
            }
            
            Spacer(modifier = Modifier.width(Dp(16f)))
            
            Column {
                Text(
                    text = when (listeningState) {
                        AsrListeningState.WAITING_FOR_WAKE_WORD -> "Say \"Hei Robot\" to start"
                        AsrListeningState.ACTIVELY_LISTENING -> "Listening..."
                        AsrListeningState.FOLLOW_UP_WINDOW -> "Ready for follow-up"
                        AsrListeningState.PAUSED -> "Microphone muted"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = iconColor
                )
                Text(
                    text = when (listeningState) {
                        AsrListeningState.WAITING_FOR_WAKE_WORD -> "Waiting for wake word"
                        AsrListeningState.ACTIVELY_LISTENING -> "Speak your message now"
                        AsrListeningState.FOLLOW_UP_WINDOW -> "Speak now or wait 5s for wake word mode"
                        AsrListeningState.PAUSED -> "Manually muted - toggle in settings"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = iconColor.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun SettingsDropdown(chatViewModel: ChatViewModel, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    var autoPlayChecked by remember { mutableStateOf(chatViewModel.getAutoPlayTts()) }
    var muteAsrDuringTtsChecked by remember { mutableStateOf(chatViewModel.getMuteAsrDuringTts()) }
    var autoProcessLlm by remember { mutableStateOf(chatViewModel.getAutoProcessLlm()) }
    var manualMuteAsr by remember { mutableStateOf(chatViewModel.getManualMuteAsr()) }
    var wakeWordEnabled by remember { mutableStateOf(chatViewModel.isWakeWordEnabled()) }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column {
            // Header row with settings icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(Dp(12f)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Settings",
                        modifier = Modifier.padding(start = Dp(8f)),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Expandable content
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(
                        start = Dp(12f),
                        end = Dp(12f),
                        bottom = Dp(12f)
                    )
                ) {
                    // Auto-play toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = Dp(4f))
                    ) {
                        Checkbox(
                            checked = autoPlayChecked,
                            onCheckedChange = {
                                autoPlayChecked = it
                                chatViewModel.setAutoPlayTts(it)
                            }
                        )
                        Text(
                            "Auto-play TTS when sentence is complete",
                            modifier = Modifier.padding(start = Dp(8f)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    // ASR mute during TTS toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = Dp(4f))
                    ) {
                        Checkbox(
                            checked = muteAsrDuringTtsChecked,
                            onCheckedChange = {
                                muteAsrDuringTtsChecked = it
                                chatViewModel.setMuteAsrDuringTts(it)
                            }
                        )
                        Text(
                            "Mute ASR during TTS playback",
                            modifier = Modifier.padding(start = Dp(8f)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    
                    // Manual ASR mute toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = Dp(4f))
                    ) {
                        Checkbox(
                            checked = manualMuteAsr,
                            onCheckedChange = {
                                manualMuteAsr = it
                                chatViewModel.setManualMuteAsr(it)
                            }
                        )
                        Text(
                            "Manually mute ASR (microphone off)",
                            modifier = Modifier.padding(start = Dp(8f)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    
                    // Auto-process LLM toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = Dp(4f))
                    ) {
                        Checkbox(
                            checked = autoProcessLlm,
                            onCheckedChange = {
                                autoProcessLlm = it
                                chatViewModel.setAutoProcessLlm(it)
                            }
                        )
                        Text(
                            "Auto-process with LLM when sentence is complete",
                            modifier = Modifier.padding(start = Dp(8f)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    
                    // Wake word toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = Dp(4f))
                    ) {
                        Checkbox(
                            checked = wakeWordEnabled,
                            onCheckedChange = {
                                wakeWordEnabled = it
                                chatViewModel.setWakeWordEnabled(it)
                            }
                        )
                        Text(
                            "Enable wake word (\"Hei Robot\")",
                            modifier = Modifier.padding(start = Dp(8f)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
    
@Composable
fun LlmResponseView(chatViewModel: ChatViewModel, finalText: String, modifier: Modifier = Modifier) {
    val llmResponse by chatViewModel.llmResponse.collectAsState()
    val isLlmProcessing by chatViewModel.isLlmProcessing.collectAsState()
    val toolExecutionStatus by chatViewModel.toolExecutionStatus.collectAsState()
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dp(16f))
    ) {
        Text("LLM Response", modifier = Modifier.padding(bottom = Dp(8f)))
        
        // Tool execution status
        if (toolExecutionStatus.isNotBlank()) {
            Text(
                text = toolExecutionStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(bottom = Dp(4f))
            )
        }
        
        // LLM response display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dp(100f))
                .padding(bottom = Dp(8f))
        ) {
            if (isLlmProcessing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("Thinking...")
                }
            } else {
                Text(llmResponse)
            }
        }
        
        // Manual LLM process button
        Button(
            onClick = { chatViewModel.processFinalSentenceWithLlm(finalText) },
            enabled = !isLlmProcessing && finalText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Process with LLM")
        }
    }
}

@Composable
fun ChatInterface(chatViewModel: ChatViewModel, modifier: Modifier = Modifier) {
    val isLlmProcessing by chatViewModel.isLlmProcessing.collectAsState()
    val conversationHistory by chatViewModel.conversationHistoryFlow.collectAsState()
    
    // Chat display with scrollable history
    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        // Scrollable chat history
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Dp(8f))
            ) {
                // Display conversation history
                items(conversationHistory.size) { index ->
                    val message = conversationHistory[index]
                    ChatMessageItem(message = message)
                }
                
                // Show processing indicator if LLM is working
                if (isLlmProcessing) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Card(
                                modifier = Modifier.padding(Dp(8f)),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(Dp(12f)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dp(8f))
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(Dp(20f)),
                                        strokeWidth = Dp(2f)
                                    )
                                    Text("Thinking...")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatMessageItem(message: ChatMessage, modifier: Modifier = Modifier) {
    val isUser = message.role == "user"
    
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Dp(4f)),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier
                .padding(Dp(8f))
                .fillMaxWidth(0.8f), // Take up to 80% of the width
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(Dp(12f))
            ) {
                Text(
                    text = if (isUser) "You" else "Assistant",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                )
                Text(
                    text = message.content ?: "",
                    modifier = Modifier.padding(top = Dp(4f)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                )
            }
        }
    }
}