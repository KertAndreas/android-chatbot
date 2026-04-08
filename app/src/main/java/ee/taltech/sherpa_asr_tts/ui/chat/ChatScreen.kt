package ee.taltech.sherpa_asr_tts.ui.chat

import android.annotation.SuppressLint
import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import ee.taltech.sherpa_asr_tts.AsrListeningState
import ee.taltech.sherpa_asr_tts.VadState
import ee.taltech.sherpa_asr_tts.data.models.ChatMessage
import ee.taltech.sherpa_asr_tts.data.models.User
import ee.taltech.sherpa_asr_tts.utils.MemoryInfo
import ee.taltech.sherpa_asr_tts.utils.MemoryMetrics
import ee.taltech.sherpa_asr_tts.utils.MemoryStatus
import kotlinx.coroutines.delay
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
    onNavigateToMemory: () -> Unit,
    onNavigateToAsrTtsTest: () -> Unit,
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
            onNavigateToMemory = onNavigateToMemory,
            onNavigateToAsrTtsTest = onNavigateToAsrTtsTest,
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
    onNavigateToMemory: () -> Unit,
    onNavigateToAsrTtsTest: () -> Unit,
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
    val vadState by chatViewModel.getVadState().collectAsState()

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
                    // ASR/TTS Testing button
                    IconButton(onClick = onNavigateToAsrTtsTest) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "ASR/TTS Testing"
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
                // Listening state indicator with VAD visualization
                ListeningStateIndicator(
                    listeningState = listeningState,
                    vadState = vadState,
                    onMicClick = {
                        // Toggle between listening and stopped states
                        when (listeningState) {
                            AsrListeningState.STOPPED, AsrListeningState.WAITING_FOR_WAKE_WORD -> {
                                // Start listening
                                chatViewModel.activateListening()
                            }
                            AsrListeningState.ACTIVELY_LISTENING, AsrListeningState.FOLLOW_UP_WINDOW -> {
                                // Stop listening
                                chatViewModel.stopListening()
                            }
                            AsrListeningState.PAUSED -> {
                                // Do nothing when paused (user must unmute in settings)
                            }
                        }
                    }
                )
                
                // Settings dropdown
                SettingsDropdown(
                    chatViewModel = chatViewModel,
                    onNavigateToMemory = onNavigateToMemory
                )
                
                // Chat interface showing conversation history
                ChatInterface(chatViewModel = chatViewModel, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ListeningStateIndicator(
    listeningState: AsrListeningState,
    vadState: VadState = VadState.SILENCE,
    modifier: Modifier = Modifier,
    onMicClick: (() -> Unit)? = null
) {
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
    
    // VAD indicator animation - faster pulse when speech detected
    val vadPulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vadPulse"
    )
    
    val backgroundColor by animateColorAsState(
        targetValue = when (listeningState) {
            AsrListeningState.STOPPED -> MaterialTheme.colorScheme.surface
            AsrListeningState.WAITING_FOR_WAKE_WORD -> MaterialTheme.colorScheme.surfaceVariant
            AsrListeningState.ACTIVELY_LISTENING -> MaterialTheme.colorScheme.primaryContainer
            AsrListeningState.FOLLOW_UP_WINDOW -> MaterialTheme.colorScheme.tertiaryContainer
            AsrListeningState.PAUSED -> MaterialTheme.colorScheme.errorContainer
        },
        label = "bgColor"
    )
    
    val iconColor by animateColorAsState(
        targetValue = when (listeningState) {
            AsrListeningState.STOPPED -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            AsrListeningState.WAITING_FOR_WAKE_WORD -> MaterialTheme.colorScheme.onSurfaceVariant
            AsrListeningState.ACTIVELY_LISTENING -> MaterialTheme.colorScheme.primary
            AsrListeningState.FOLLOW_UP_WINDOW -> MaterialTheme.colorScheme.tertiary
            AsrListeningState.PAUSED -> MaterialTheme.colorScheme.error
        },
        label = "iconColor"
    )
    
    // VAD indicator color - green when speech detected
    val vadIndicatorColor by animateColorAsState(
        targetValue = when (vadState) {
            VadState.SILENCE -> Color.Gray.copy(alpha = 0.3f)
            VadState.SPEECH_START -> Color(0xFF4CAF50)  // Green
            VadState.SPEECH -> Color(0xFF4CAF50)  // Green
            VadState.SPEECH_END -> Color(0xFFFFC107)  // Amber
        },
        label = "vadColor"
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
            // Microphone icon - clickable to toggle listening on/off
            // Clickable in STOPPED state (to start) and ACTIVELY_LISTENING/FOLLOW_UP_WINDOW (to stop)
            val isClickable = onMicClick != null && listeningState != AsrListeningState.PAUSED
            Box(
                modifier = Modifier
                    .size(Dp(48f))
                    .scale(if (listeningState == AsrListeningState.ACTIVELY_LISTENING ||
                               listeningState == AsrListeningState.FOLLOW_UP_WINDOW) pulseScale else 1f)
                    .clip(CircleShape)
                    .background(iconColor.copy(alpha = 0.2f), CircleShape)
                    .then(
                        if (isClickable) {
                            Modifier.clickable { onMicClick?.invoke() }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (listeningState) {
                        AsrListeningState.STOPPED -> Icons.Default.MicOff
                        AsrListeningState.PAUSED -> Icons.Default.MicOff
                        else -> Icons.Default.Mic
                    },
                    contentDescription = when (listeningState) {
                        AsrListeningState.STOPPED -> "Tap to start listening"
                        AsrListeningState.ACTIVELY_LISTENING, AsrListeningState.FOLLOW_UP_WINDOW -> "Tap to stop listening"
                        else -> "Microphone status"
                    },
                    tint = iconColor,
                    modifier = Modifier.size(Dp(28f))
                )
            }
            
            // VAD indicator dot - shows voice activity
            Spacer(modifier = Modifier.width(Dp(8f)))
            Box(
                modifier = Modifier
                    .size(Dp(12f))
                    .scale(if (vadState == VadState.SPEECH || vadState == VadState.SPEECH_START) vadPulseScale else 1f)
                    .clip(CircleShape)
                    .background(vadIndicatorColor, CircleShape)
            )
            
            Spacer(modifier = Modifier.width(Dp(12f)))
            
            Column {
                Text(
                    text = when (listeningState) {
                        AsrListeningState.STOPPED -> "Tap mic to start"
                        AsrListeningState.WAITING_FOR_WAKE_WORD -> "Say \"Hei Robot\" or tap mic"
                        AsrListeningState.ACTIVELY_LISTENING -> "Listening..."
                        AsrListeningState.FOLLOW_UP_WINDOW -> "Ready for follow-up"
                        AsrListeningState.PAUSED -> "Microphone muted"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = iconColor
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (listeningState) {
                            AsrListeningState.STOPPED -> "ASR is off - tap microphone to start"
                            AsrListeningState.WAITING_FOR_WAKE_WORD -> "Tap microphone to start listening"
                            AsrListeningState.ACTIVELY_LISTENING -> "Speak your message now (tap to stop)"
                            AsrListeningState.FOLLOW_UP_WINDOW -> "Speak now (tap to stop)"
                            AsrListeningState.PAUSED -> "Manually muted - toggle in settings"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = iconColor.copy(alpha = 0.7f)
                    )
                    // VAD status text
                    if (listeningState != AsrListeningState.PAUSED) {
                        Spacer(modifier = Modifier.width(Dp(8f)))
                        Text(
                            text = when (vadState) {
                                VadState.SILENCE -> "• Silence"
                                VadState.SPEECH_START -> "• Speech ▶"
                                VadState.SPEECH -> "• Speaking"
                                VadState.SPEECH_END -> "• Speech ■"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = vadIndicatorColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDropdown(
    chatViewModel: ChatViewModel,
    modifier: Modifier = Modifier,
    onNavigateToMemory: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    var autoPlayChecked by remember { mutableStateOf(chatViewModel.getAutoPlayTts()) }
    var muteAsrDuringTtsChecked by remember { mutableStateOf(chatViewModel.getMuteAsrDuringTts()) }
    var autoProcessLlm by remember { mutableStateOf(chatViewModel.getAutoProcessLlm()) }
    var manualMuteAsr by remember { mutableStateOf(chatViewModel.getManualMuteAsr()) }
    var wakeWordEnabled by remember { mutableStateOf(chatViewModel.isWakeWordEnabled()) }
    
    // Memory metrics state
    val context = LocalContext.current
    val memoryMetrics = remember { MemoryMetrics(context) }
    var memoryInfo by remember { mutableStateOf<MemoryInfo?>(null) }
    var showMemoryDetails by remember { mutableStateOf(false) }
    
    // Auto-refresh memory metrics when settings expanded
    LaunchedEffect(expanded, showMemoryDetails) {
        if (expanded || showMemoryDetails) {
            while (true) {
                memoryInfo = memoryMetrics.collectMetrics()
                delay(2000) // Refresh every 2 seconds
            }
        }
    }
    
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
                
                // Memory status indicator in header
                memoryInfo?.let { info ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        MemoryStatusIndicator(status = info.getStatus())
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = info.getSummary(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                    // Memory Metrics Section
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    MemoryMetricsSection(
                        memoryInfo = memoryInfo,
                        showDetails = showMemoryDetails,
                        onToggleDetails = { showMemoryDetails = !showMemoryDetails },
                        onRefresh = { memoryInfo = memoryMetrics.collectMetrics() },
                        onForceGc = { memoryInfo = memoryMetrics.forceGcAndCollect() },
                        onNavigateToMemory = onNavigateToMemory
                    )
                    
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    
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

/**
 * Memory status indicator dot
 */
@Composable
fun MemoryStatusIndicator(status: MemoryStatus, modifier: Modifier = Modifier) {
    val color = when (status) {
        MemoryStatus.GOOD -> Color(0xFF4CAF50)      // Green
        MemoryStatus.MODERATE -> Color(0xFFFFC107)  // Yellow/Amber
        MemoryStatus.WARNING -> Color(0xFFFF9800)   // Orange
        MemoryStatus.CRITICAL -> Color(0xFFF44336) // Red
    }
    
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Memory metrics section displayed in settings
 */
@Composable
fun MemoryMetricsSection(
    memoryInfo: MemoryInfo?,
    showDetails: Boolean,
    onToggleDetails: () -> Unit,
    onRefresh: () -> Unit,
    onForceGc: () -> Unit,
    onNavigateToMemory: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Section header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = "Memory",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Memory Metrics",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            Row {
                IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        if (memoryInfo != null) {
            // Quick summary
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when (memoryInfo.getStatus()) {
                        MemoryStatus.GOOD -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        MemoryStatus.MODERATE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)
                        MemoryStatus.WARNING -> Color(0xFFFF9800).copy(alpha = 0.2f)
                        MemoryStatus.CRITICAL -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // App Memory Usage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "App Memory (PSS)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = MemoryMetrics.formatMB(memoryInfo.totalPssMB),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Java Heap Progress
                    Text(
                        text = "Java Heap: ${String.format("%.0f", memoryInfo.javaHeapPercentUsed)}%",
                        style = MaterialTheme.typography.labelSmall
                    )
                    LinearProgressIndicator(
                        progress = { memoryInfo.javaHeapPercentUsed / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = when {
                            memoryInfo.javaHeapPercentUsed > 80 -> MaterialTheme.colorScheme.error
                            memoryInfo.javaHeapPercentUsed > 60 -> Color(0xFFFF9800)
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Device Memory Progress
                    Text(
                        text = "Device: ${String.format("%.0f", memoryInfo.deviceMemoryPercentUsed)}%",
                        style = MaterialTheme.typography.labelSmall
                    )
                    LinearProgressIndicator(
                        progress = { memoryInfo.deviceMemoryPercentUsed / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = when {
                            memoryInfo.deviceMemoryPercentUsed > 85 -> MaterialTheme.colorScheme.error
                            memoryInfo.deviceMemoryPercentUsed > 70 -> Color(0xFFFF9800)
                            else -> MaterialTheme.colorScheme.tertiary
                        },
                    )
                    
                    // Low memory warning
                    if (memoryInfo.isLowMemory) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "⚠️ LOW MEMORY WARNING",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Expandable details
            AnimatedVisibility(visible = showDetails) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Detailed Metrics",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        
                        MemoryDetailRow("Java Heap Used", MemoryMetrics.formatMB(memoryInfo.javaHeapUsedMB))
                        MemoryDetailRow("Java Heap Max", MemoryMetrics.formatMB(memoryInfo.javaHeapMaxMB))
                        MemoryDetailRow("Java Heap Available", MemoryMetrics.formatMB(memoryInfo.javaHeapAvailableMB))
                        
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        
                        MemoryDetailRow("Native Heap Used", MemoryMetrics.formatMB(memoryInfo.nativeHeapUsedMB))
                        MemoryDetailRow("Native Heap Size", MemoryMetrics.formatMB(memoryInfo.nativeHeapAllocatedMB))
                        
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        
                        MemoryDetailRow("Device Total", MemoryMetrics.formatMB(memoryInfo.deviceTotalMemoryMB))
                        MemoryDetailRow("Device Available", MemoryMetrics.formatMB(memoryInfo.deviceAvailableMemoryMB))
                        MemoryDetailRow("Low Memory Threshold", MemoryMetrics.formatMB(memoryInfo.lowMemoryThresholdMB))
                    }
                }
            }
            
            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onToggleDetails,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (showDetails) "Hide Details" else "Show Details")
                }
                
                OutlinedButton(
                    onClick = onForceGc,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Force GC")
                }
            }
            
            // Navigate to full memory screen button
            if (onNavigateToMemory != null) {
                TextButton(
                    onClick = onNavigateToMemory,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open Full Memory Dashboard")
                }
            }
        } else {
            // Loading state
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Loading memory info...", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Single row for memory detail display
 */
@Composable
fun MemoryDetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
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