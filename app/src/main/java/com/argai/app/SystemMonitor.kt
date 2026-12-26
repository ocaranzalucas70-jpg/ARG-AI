
package com.argai.app

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import android.os.StatFs
import java.util.Locale

data class SystemSnapshot(
    val totalRamMB: Long,
    val availableRamMB: Long,
    val usedRamMB: Long,
    val appHeapUsedMB: Long,
    val appHeapMaxMB: Long,
    val storageAvailableGB: Double,
    val lowMemory: Boolean,
    val appCpuTimeMs: Long,
    val timestamp: Long
) {
    val ramUsagePercent: Int
        get() = if (totalRamMB > 0) {
            ((usedRamMB * 100) / totalRamMB).toInt().coerceIn(0, 100)
        } else {
            0
        }

    val appHeapUsagePercent: Int
        get() = if (appHeapMaxMB > 0) {
            ((appHeapUsedMB * 100) / appHeapMaxMB).toInt().coerceIn(0, 100)
        } else {
            0
        }
}

object SystemMonitor {

    fun getSnapshot(context: Context): SystemSnapshot {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val totalRam = memoryInfo.totalMem / (1024L * 1024L)
        val availableRam = memoryInfo.availMem / (1024L * 1024L)
        val usedRam = (totalRam - availableRam).coerceAtLeast(0L)

        val runtime = Runtime.getRuntime()

        val heapUsed = (
            runtime.totalMemory() - runtime.freeMemory()
        ) / (1024L * 1024L)

        val heapMax = runtime.maxMemory() / (1024L * 1024L)

        val storageAvailable = try {
            val stats = StatFs(context.filesDir.absolutePath)
            val bytes = stats.availableBlocksLong * stats.blockSizeLong
            bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        } catch (_: Exception) {
            0.0
        }

        val cpuTime = try {
            Process.getElapsedCpuTime()
        } catch (_: Exception) {
            0L
        }

        return SystemSnapshot(
            totalRamMB = totalRam,
            availableRamMB = availableRam,
            usedRamMB = usedRam,
            appHeapUsedMB = heapUsed,
            appHeapMaxMB = heapMax,
            storageAvailableGB = storageAvailable,
            lowMemory = memoryInfo.lowMemory,
            appCpuTimeMs = cpuTime,
            timestamp = System.currentTimeMillis()
        )
    }

    fun isMemoryLow(context: Context): Boolean {
        return getSnapshot(context).lowMemory
    }

    fun formatReport(context: Context): String {
        val snapshot = getSnapshot(context)

        return buildString {
            appendLine("ARG AI - Estado del sistema")
            appendLine()
            appendLine("RAM total: ${snapshot.totalRamMB} MB")
            appendLine("RAM utilizada: ${snapshot.usedRamMB} MB")
            appendLine("RAM disponible: ${snapshot.availableRamMB} MB")
            appendLine("Uso de RAM: ${snapshot.ramUsagePercent}%")
            appendLine()
            appendLine("Memoria de ARG AI:")
            appendLine("Heap utilizado: ${snapshot.appHeapUsedMB} MB")
            appendLine("Heap máximo: ${snapshot.appHeapMaxMB} MB")
            appendLine("Uso del heap: ${snapshot.appHeapUsagePercent}%")
            appendLine()
            appendLine(
                "Almacenamiento libre: ${
                    String.format(
                        Locale.getDefault(),
                        "%.2f",
                        snapshot.storageAvailableGB
                    )
                } GB"
            )
            appendLine("Memoria del sistema baja: ${if (snapshot.lowMemory) "Sí" else "No"}")
            appendLine("Tiempo acumulado de CPU: ${snapshot.appCpuTimeMs} ms")
        }
    }

    fun getRamUsagePercent(context: Context): Int {
        return getSnapshot(context).ramUsagePercent
    }

    fun getAppMemoryUsageMB(): Long {
        val runtime = Runtime.getRuntime()
        return (
            runtime.totalMemory() - runtime.freeMemory()
        ) / (1024L * 1024L)
    }

    fun getAppMaxMemoryMB(): Long {
        return Runtime.getRuntime().maxMemory() / (1024L * 1024L)
    }
}
