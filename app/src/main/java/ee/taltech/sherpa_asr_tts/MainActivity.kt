package ee.taltech.sherpa_asr_tts

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import ee.taltech.sherpa_asr_tts.ui.theme.SherpaasrttsTheme
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {


    companion object {
        val TAG = this::class.java.declaringClass!!.simpleName
    }

    private val vm by viewModels<MainViewModel>(
        factoryProducer = {
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(
                        SharedAsr(
                            applicationContext,
                            GlobalScope
                        ),
                        applicationContext,
                        GlobalScope
                    ) as T
                }
            }
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SherpaasrttsTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    PermissionsCheck(
                        vm = vm,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
        // Start listening for final sentences when activity is created
        vm.startListeningForFinalSentences()
    }

}


@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsCheck(vm: MainViewModel, modifier: Modifier = Modifier) {
    val permissionStates = rememberMultiplePermissionsState(
        listOf(
            android.Manifest.permission.RECORD_AUDIO,
        )
    )
    if (permissionStates.allPermissionsGranted) {
        // launch the service, has 5 sec to turn into fg service
        //val context = LocalContext.current
        //val serviceIntent = Intent(context.applicationContext, LocationService::class.java)
        //context.startForegroundService(serviceIntent)

        MainView(vm = vm, modifier = modifier)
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

@SuppressLint("MissingPermission")
@Composable
fun MainView(vm: MainViewModel, modifier: Modifier = Modifier) {
    val text = vm.getAsrText()
        .filter { !it.startsWith("final:") }
        .collectAsState(initial = "-")

    val finalText = vm.getAsrText()
        .filter { it.startsWith("final: ") }
        .map { it.removePrefix("final: ") }
        .collectAsState(initial = "-")

    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .padding(Dp(16f))
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, // Disable ripple effect
                onClick = { focusManager.clearFocus() }
            ),
        horizontalAlignment = Alignment.Start
    )
    {
        // Settings dropdown
        SettingsDropdown(vm = vm)
        
        Text("ASR Stream", modifier = Modifier.padding(top = Dp(8f)))
        Box(
            modifier = Modifier
                .height(Dp(100f))
                .fillMaxWidth(),
            contentAlignment = Alignment.TopStart
        ) {
            Text(text.value)
        }

        Text("Final sentence")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = finalText.value, modifier = Modifier.weight(1f))
            Button(
                onClick = { vm.playFinalSentence(finalText.value) },
                modifier = Modifier.padding(start = Dp(8f))
            ) {
                Text("Play")
            }
        }

        // LLM Response Section
        LlmResponseView(vm = vm, finalText = finalText.value)
    }
}

@Composable
fun SettingsDropdown(vm: MainViewModel, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    var autoPlayChecked by remember { mutableStateOf(vm.getAutoPlayTts()) }
    var muteAsrChecked by remember { mutableStateOf(vm.getMuteAsrDuringTts()) }
    var autoProcessLlm by remember { mutableStateOf(vm.getAutoProcessLlm()) }
    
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
                                vm.setAutoPlayTts(it)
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
                            checked = muteAsrChecked,
                            onCheckedChange = {
                                muteAsrChecked = it
                                vm.setMuteAsrDuringTts(it)
                            }
                        )
                        Text(
                            "Mute ASR during TTS playback",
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
                                vm.setAutoProcessLlm(it)
                            }
                        )
                        Text(
                            "Auto-process with LLM when sentence is complete",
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
fun LlmResponseView(vm: MainViewModel, finalText: String, modifier: Modifier = Modifier) {
    val llmResponse by vm.llmResponse.collectAsState()
    val isLlmProcessing by vm.isLlmProcessing.collectAsState()
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dp(16f))
    ) {
        Text("LLM Response", modifier = Modifier.padding(bottom = Dp(8f)))
        
        // LLM response display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dp(150f))
                .padding(bottom = Dp(8f))
        ) {
            if (isLlmProcessing) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                Text(llmResponse)
            }
        }
        
        // Manual LLM process button
        Button(
            onClick = { vm.processFinalSentenceWithLlm(finalText) },
            enabled = !isLlmProcessing && finalText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Process with LLM")
        }
    }
}