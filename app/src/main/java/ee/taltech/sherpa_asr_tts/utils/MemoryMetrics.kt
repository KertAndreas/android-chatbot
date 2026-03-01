package ee.taltech.sherpa_asr_tts.utils

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Data class representing memory metrics for the application
 */
data class MemoryInfo(
    // Java Heap Memory
    val javaHeapUsedMB: Float,
    val javaHeapMaxMB: Float,
    val javaHeapAvailableMB: Float,
    val javaHeapPercentUsed: Float,
    
    // Native Memory
    val nativeHeapUsedMB: Float,
    val nativeHeapAllocatedMB: Float,
    
    // Total PSS (actual memory footprint)
    val totalPssMB: Float,
    
    // Device Memory
    val deviceTotalMemoryMB: Float,
    val deviceAvailableMemoryMB: Float,
    val deviceMemoryPercentUsed: Float,
    val isLowMemory: Boolean,
    val lowMemoryThresholdMB: Float
) {
    /**
     * Get a summary string for quick display
     */
    fun getSummary(): String {
        return "App: ${String.format("%.1f", totalPssMB)} MB | Device: ${String.format("%.0f", deviceMemoryPercentUsed)}% used"
    }
    
    /**
     * Get memory status indicator
     */
    fun getStatus(): MemoryStatus {
        return when {
            isLowMemory -> MemoryStatus.CRITICAL
            javaHeapPercentUsed > 80 || deviceMemoryPercentUsed > 85 -> MemoryStatus.WARNING
            javaHeapPercentUsed > 60 || deviceMemoryPercentUsed > 70 -> MemoryStatus.MODERATE
            else -> MemoryStatus.GOOD
        }
    }
}

enum class MemoryStatus {
    GOOD,      // Memory usage is healthy
    MODERATE,  // Memory usage is moderate, should monitor
    WARNING,   // Memory usage is high, may cause issues
    CRITICAL   // Low memory condition, app may crash
}

/**
 * Utility class to collect and monitor memory metrics
 */
class MemoryMetrics(private val context: Context) {
    
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val memoryInfoObj = ActivityManager.MemoryInfo()
    
    private val _memoryInfo = MutableStateFlow<MemoryInfo?>(null)
    val memoryInfo: StateFlow<MemoryInfo?> = _memoryInfo.asStateFlow()
    
    /**
     * Collect current memory metrics
     */
    fun collectMetrics(): MemoryInfo {
        // Update device memory info
        activityManager.getMemoryInfo(memoryInfoObj)
        
        // Java Heap Memory
        val runtime = Runtime.getRuntime()
        val javaHeapMax = runtime.maxMemory().toFloat() / (1024 * 1024)
        val javaHeapTotal = runtime.totalMemory().toFloat() / (1024 * 1024)
        val javaHeapFree = runtime.freeMemory().toFloat() / (1024 * 1024)
        val javaHeapUsed = javaHeapTotal - javaHeapFree
        val javaHeapAvailable = javaHeapMax - javaHeapUsed
        val javaHeapPercent = (javaHeapUsed / javaHeapMax) * 100
        
        // Native Memory
        val nativeHeapUsed = Debug.getNativeHeapAllocatedSize().toFloat() / (1024 * 1024)
        val nativeHeapSize = Debug.getNativeHeapSize().toFloat() / (1024 * 1024)
        
        // Total PSS - requires getting process memory info
        val pids = intArrayOf(android.os.Process.myPid())
        val memoryInfoArray = activityManager.getProcessMemoryInfo(pids)
        val totalPss = if (memoryInfoArray.isNotEmpty()) {
            memoryInfoArray[0].totalPss.toFloat() / 1024 // PSS is in KB
        } else {
            javaHeapUsed + nativeHeapUsed // Fallback estimate
        }
        
        // Device Memory
        val deviceTotal = memoryInfoObj.totalMem.toFloat() / (1024 * 1024)
        val deviceAvailable = memoryInfoObj.availMem.toFloat() / (1024 * 1024)
        val deviceUsedPercent = ((deviceTotal - deviceAvailable) / deviceTotal) * 100
        val lowMemoryThreshold = memoryInfoObj.threshold.toFloat() / (1024 * 1024)
        
        val info = MemoryInfo(
            javaHeapUsedMB = javaHeapUsed,
            javaHeapMaxMB = javaHeapMax,
            javaHeapAvailableMB = javaHeapAvailable,
            javaHeapPercentUsed = javaHeapPercent,
            nativeHeapUsedMB = nativeHeapUsed,
            nativeHeapAllocatedMB = nativeHeapSize,
            totalPssMB = totalPss,
            deviceTotalMemoryMB = deviceTotal,
            deviceAvailableMemoryMB = deviceAvailable,
            deviceMemoryPercentUsed = deviceUsedPercent,
            isLowMemory = memoryInfoObj.lowMemory,
            lowMemoryThresholdMB = lowMemoryThreshold
        )
        
        _memoryInfo.value = info
        return info
    }
    
    /**
     * Force garbage collection and return new metrics
     * Note: This is just a hint to the JVM, not guaranteed
     */
    fun forceGcAndCollect(): MemoryInfo {
        System.gc()
        // Small delay to let GC run
        Thread.sleep(100)
        return collectMetrics()
    }
    
    companion object {
        /**
         * Format bytes to human readable string
         */
        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024 * 1024 * 1024 -> String.format("%.2f GB", bytes.toFloat() / (1024 * 1024 * 1024))
                bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes.toFloat() / (1024 * 1024))
                bytes >= 1024 -> String.format("%.2f KB", bytes.toFloat() / 1024)
                else -> "$bytes B"
            }
        }
        
        /**
         * Format MB to human readable string
         */
        fun formatMB(mb: Float): String {
            return when {
                mb >= 1024 -> String.format("%.2f GB", mb / 1024)
                else -> String.format("%.1f MB", mb)
            }
        }
    }
}