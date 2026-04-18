package ee.taltech.sherpa_asr_tts.ui.testing

import android.annotation.SuppressLint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import ee.taltech.sherpa_asr_tts.VadState
import ee.taltech.sherpa_asr_tts.data.models.AsrLogEntry
import ee.taltech.sherpa_asr_tts.data.models.TtsLogEntry

/**
 * Screen for testing ASR and TTS independently without LLM
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun AsrTtsTestScreen(
    viewModel: AsrTtsTestViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionStates = rememberMultiplePermissionsState(
        listOf(android.Manifest.permission.RECORD_AUDIO)
    )
    
    if (permissionStates.allPermissionsGranted) {
        AsrTtsTestContent(
            viewModel = viewModel,
            onNavigateBack = onNavigateBack,
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = "Audio permission required for testing")
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { permissionStates.launchMultiplePermissionRequest() }) {
                Text(text = "Grant Permission")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun AsrTtsTestContent(
    viewModel: AsrTtsTestViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording by viewModel.isRecording.collectAsState()
    val recognizedText by viewModel.recognizedText.collectAsState()
    val partialText by viewModel.partialText.collectAsState()
    val isTtsPlaying by viewModel.isTtsPlaying.collectAsState()
    val ttsInputText by viewModel.ttsInputText.collectAsState()
    val vadState by viewModel.vadState.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()
    
    // Logging state
    val isLoggingEnabled by viewModel.isLoggingEnabled.collectAsState()
    val currentSessionId by viewModel.currentSessionId.collectAsState()
    val asrLogEntries by viewModel.asrLogEntries.collectAsState()
    val ttsLogEntries by viewModel.ttsLogEntries.collectAsState()
    
    val clipboardManager = LocalClipboardManager.current
    
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text("ASR/TTS Testing")
                        if (isLoggingEnabled) {
                            Text(
                                text = "Session: $currentSessionId • Logging ON",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF4CAF50)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ASR Testing Section
            AsrTestSection(
                isRecording = isRecording,
                recognizedText = recognizedText,
                partialText = partialText,
                vadState = vadState,
                audioLevel = audioLevel,
                onStartRecording = { viewModel.startRecording() },
                onStopRecording = { viewModel.stopRecording() },
                onClearText = { viewModel.clearRecognizedText() },
                onCopyText = { clipboardManager.setText(AnnotatedString(recognizedText)) },
                onPlayRecognizedText = { viewModel.playTtsForText(recognizedText) }
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))
            
            // TTS Testing Section
            TtsTestSection(
                ttsInputText = ttsInputText,
                isTtsPlaying = isTtsPlaying,
                onTextChange = { viewModel.updateTtsInputText(it) },
                onPlayTts = { viewModel.playTts() }
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))
            
            // Logging Section
            LoggingSection(
                asrLogEntries = asrLogEntries,
                ttsLogEntries = ttsLogEntries,
                onClearLogs = { viewModel.clearLogs() },
                onPrintSummary = { viewModel.printLogSummary() }
            )
        }
    }
}

@Composable
fun AsrTestSection(
    isRecording: Boolean,
    recognizedText: String,
    partialText: String,
    vadState: VadState,
    audioLevel: Float,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onClearText: () -> Unit,
    onCopyText: () -> Unit,
    onPlayRecognizedText: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Speech Recognition (ASR)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Click the microphone to start recording, speak, then click again to stop",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Microphone button with animation
            RecordingButton(
                isRecording = isRecording,
                vadState = vadState,
                audioLevel = audioLevel,
                onClick = {
                    if (isRecording) {
                        onStopRecording()
                    } else {
                        onStartRecording()
                    }
                }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Status indicator
            Text(
                text = when {
                    isRecording && vadState == VadState.SPEECH -> "Listening... (Speech detected)"
                    isRecording -> "Listening..."
                    else -> "Tap microphone to start"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isRecording) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            // Audio level indicator when recording
            if (isRecording) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { audioLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = when (vadState) {
                        VadState.SPEECH -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    }
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Partial text (while speaking)
            if (partialText.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = partialText,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            
            // Recognized text result
            Text(
                text = "Recognized Text:",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.Start)
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    if (recognizedText.isEmpty()) {
                        Text(
                            text = "Recognized text will appear here...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    } else {
                        Text(
                            text = recognizedText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OutlinedButton(
                    onClick = onClearText,
                    enabled = recognizedText.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
                
                OutlinedButton(
                    onClick = onCopyText,
                    enabled = recognizedText.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy")
                }
                
                OutlinedButton(
                    onClick = onPlayRecognizedText,
                    enabled = recognizedText.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Speak")
                }
            }
        }
    }
}

@Composable
fun RecordingButton(
    isRecording: Boolean,
    vadState: VadState,
    audioLevel: Float,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "recording")
    
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.1f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    
    val backgroundColor by animateColorAsState(
        targetValue = when {
            isRecording && vadState == VadState.SPEECH -> Color(0xFF4CAF50) // Green when speech detected
            isRecording -> MaterialTheme.colorScheme.error // Red when recording
            else -> MaterialTheme.colorScheme.primary
        },
        label = "backgroundColor"
    )
    
    Box(
        modifier = Modifier
            .size(80.dp)
            .scale(if (isRecording) scale else 1f)
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = if (isRecording) "Stop Recording" else "Start Recording",
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

@Composable
fun TtsTestSection(
    ttsInputText: String,
    isTtsPlaying: Boolean,
    onTextChange: (String) -> Unit,
    onPlayTts: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Text-to-Speech (TTS)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Type a sentence and press the play button to hear it spoken",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            OutlinedTextField(
                value = ttsInputText,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Enter text to speak") },
                placeholder = { Text("Type something here...") },
                minLines = 3,
                maxLines = 5
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Button(
                onClick = onPlayTts,
                enabled = ttsInputText.isNotBlank() && !isTtsPlaying,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (isTtsPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isTtsPlaying) "Playing..." else "Play")
            }
            
            if (isTtsPlaying) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun LoggingSection(
    asrLogEntries: List<AsrLogEntry>,
    ttsLogEntries: List<TtsLogEntry>,
    onClearLogs: () -> Unit,
    onPrintSummary: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pipeline Logs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                Row {
                    OutlinedButton(
                        onClick = onPrintSummary,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text("Print Summary", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onClearLogs) {
                        Text("Clear", fontSize = 12.sp)
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "ASR Logs: ${asrLogEntries.size} | TTS Logs: ${ttsLogEntries.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Show last ASR log entry
            if (asrLogEntries.isNotEmpty()) {
                val lastAsr = asrLogEntries.last()
                LogEntryCard(
                    title = "Last ASR Log",
                    content = buildString {
                        appendLine("Status: ${lastAsr.asrStatus}")
                        appendLine("Transcript: ${lastAsr.finalTranscript?.take(50) ?: "N/A"}")
                        appendLine("First Partial Latency: ${lastAsr.getFirstPartialLatencyMs() ?: "N/A"}ms")
                        appendLine("Final Latency: ${lastAsr.getFinalLatencyAfterSpeechMs() ?: "N/A"}ms")
                        appendLine("Total Latency: ${lastAsr.getTotalAsrLatencyMs() ?: "N/A"}ms")
                        append("Speech Duration: ${lastAsr.getSpeechDurationMs() ?: "N/A"}ms")
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            
            // Show last TTS log entry
            if (ttsLogEntries.isNotEmpty()) {
                val lastTts = ttsLogEntries.last()
                LogEntryCard(
                    title = "Last TTS Log",
                    content = buildString {
                        appendLine("Status: ${lastTts.ttsStatus}")
                        appendLine("Text: ${lastTts.ttsInputText?.take(50) ?: "N/A"}")
                        appendLine("Start Latency: ${lastTts.getTtsStartLatencyMs() ?: "N/A"}ms")
                        appendLine("Playback Duration: ${lastTts.getPlaybackDurationMs() ?: "N/A"}ms")
                        appendLine("Total Time: ${lastTts.getTotalTtsTimeMs() ?: "N/A"}ms")
                        append("Chars/sec: ${lastTts.getCharsPerSecond()?.let { "%.1f".format(it) } ?: "N/A"}")
                    }
                )
            }
            
            if (asrLogEntries.isEmpty() && ttsLogEntries.isEmpty()) {
                Text(
                    text = "No logs yet. Start recording or play TTS to generate logs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "💡 Tip: Use 'adb logcat | grep -E \"ASR_LOG|TTS_LOG\"' to see detailed logs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun LogEntryCard(
    title: String,
    content: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}
