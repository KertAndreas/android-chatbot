package ee.taltech.sherpa_asr_tts.ui.memory

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ee.taltech.sherpa_asr_tts.utils.MemoryInfo
import ee.taltech.sherpa_asr_tts.utils.MemoryMetrics
import ee.taltech.sherpa_asr_tts.utils.MemoryStatus
import kotlinx.coroutines.delay

/**
 * Full Memory Dashboard Screen with comprehensive memory metrics
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val memoryMetrics = remember { MemoryMetrics(context) }
    var memoryInfo by remember { mutableStateOf<MemoryInfo?>(null) }
    var autoRefresh by remember { mutableStateOf(true) }
    
    // Auto-refresh metrics
    LaunchedEffect(autoRefresh) {
        if (autoRefresh) {
            while (true) {
                memoryInfo = memoryMetrics.collectMetrics()
                delay(1000) // Refresh every second
            }
        }
    }
    
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memory Dashboard")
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
                actions = {
                    IconButton(onClick = { memoryInfo = memoryMetrics.collectMetrics() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh"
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
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (memoryInfo != null) {
                val info = memoryInfo!!
                
                // Status Overview Card
                StatusOverviewCard(info)
                
                // App Memory Card
                AppMemoryCard(info)
                
                // Java Heap Card
                JavaHeapCard(info)
                
                // Native Memory Card
                NativeMemoryCard(info)
                
                // Device Memory Card
                DeviceMemoryCard(info)
                
                // Actions Card
                ActionsCard(
                    autoRefresh = autoRefresh,
                    onToggleAutoRefresh = { autoRefresh = !autoRefresh },
                    onForceGc = { memoryInfo = memoryMetrics.forceGcAndCollect() },
                    onRefresh = { memoryInfo = memoryMetrics.collectMetrics() }
                )
                
            } else {
                // Loading state
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Collecting memory metrics...")
                    }
                }
            }
        }
    }
}

@Composable
fun StatusOverviewCard(info: MemoryInfo, modifier: Modifier = Modifier) {
    val status = info.getStatus()
    val statusColor by animateColorAsState(
        targetValue = when (status) {
            MemoryStatus.GOOD -> Color(0xFF4CAF50)
            MemoryStatus.MODERATE -> Color(0xFFFFC107)
            MemoryStatus.WARNING -> Color(0xFFFF9800)
            MemoryStatus.CRITICAL -> Color(0xFFF44336)
        },
        label = "statusColor"
    )
    
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = statusColor.copy(alpha = 0.15f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Memory Status",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when (status) {
                        MemoryStatus.GOOD -> "Healthy"
                        MemoryStatus.MODERATE -> "Moderate"
                        MemoryStatus.WARNING -> "Warning"
                        MemoryStatus.CRITICAL -> "Critical"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }
            
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(statusColor),
                contentAlignment = Alignment.Center
            ) {
                if (status == MemoryStatus.CRITICAL || status == MemoryStatus.WARNING) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Warning",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = "Memory",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
        
        if (info.isLowMemory) {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Warning",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "System reports LOW MEMORY condition!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun AppMemoryCard(info: MemoryInfo, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Application Memory",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // Total PSS (actual memory footprint)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Total Memory (PSS)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Actual memory footprint",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                Text(
                    text = MemoryMetrics.formatMB(info.totalPssMB),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun JavaHeapCard(info: MemoryInfo, modifier: Modifier = Modifier) {
    val heapColor = when {
        info.javaHeapPercentUsed > 80 -> MaterialTheme.colorScheme.error
        info.javaHeapPercentUsed > 60 -> Color(0xFFFF9800)
        else -> MaterialTheme.colorScheme.primary
    }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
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
                    text = "Java Heap",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${String.format("%.1f", info.javaHeapPercentUsed)}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = heapColor,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LinearProgressIndicator(
                progress = { info.javaHeapPercentUsed / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = heapColor,
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            MemoryStatRow("Used", MemoryMetrics.formatMB(info.javaHeapUsedMB))
            MemoryStatRow("Available", MemoryMetrics.formatMB(info.javaHeapAvailableMB))
            MemoryStatRow("Maximum", MemoryMetrics.formatMB(info.javaHeapMaxMB))
        }
    }
}

@Composable
fun NativeMemoryCard(info: MemoryInfo, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Native Memory",
                style = MaterialTheme.typography.titleMedium
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Used by native libraries (ONNX, Sherpa, etc.)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            MemoryStatRow("Allocated", MemoryMetrics.formatMB(info.nativeHeapUsedMB))
            MemoryStatRow("Heap Size", MemoryMetrics.formatMB(info.nativeHeapAllocatedMB))
        }
    }
}

@Composable
fun DeviceMemoryCard(info: MemoryInfo, modifier: Modifier = Modifier) {
    val deviceColor = when {
        info.deviceMemoryPercentUsed > 85 -> MaterialTheme.colorScheme.error
        info.deviceMemoryPercentUsed > 70 -> Color(0xFFFF9800)
        else -> MaterialTheme.colorScheme.tertiary
    }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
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
                    text = "Device Memory",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${String.format("%.1f", info.deviceMemoryPercentUsed)}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = deviceColor,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LinearProgressIndicator(
                progress = { info.deviceMemoryPercentUsed / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = deviceColor,
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            MemoryStatRow("Total", MemoryMetrics.formatMB(info.deviceTotalMemoryMB))
            MemoryStatRow("Available", MemoryMetrics.formatMB(info.deviceAvailableMemoryMB))
            MemoryStatRow("Low Memory Threshold", MemoryMetrics.formatMB(info.lowMemoryThresholdMB))
        }
    }
}

@Composable
fun ActionsCard(
    autoRefresh: Boolean,
    onToggleAutoRefresh: () -> Unit,
    onForceGc: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Actions",
                style = MaterialTheme.typography.titleMedium
            )
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleAutoRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (autoRefresh) "Pause Auto-Refresh" else "Start Auto-Refresh")
                }
            }
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh")
                }
                
                Button(
                    onClick = onForceGc,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Text("Force GC")
                }
            }
            
            Text(
                text = "Note: Force GC sends a hint to the JVM to run garbage collection. This may temporarily free some memory but is not guaranteed.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MemoryStatRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}