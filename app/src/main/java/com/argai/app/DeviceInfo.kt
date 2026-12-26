
package com.argai.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.app.ActivityManager

object DeviceInfo {

    data class DeviceDetails(
        val manufacturer: String,
        val model: String,
        val brand: String,
        val androidVersion: String,
        val sdkVersion: Int,
        val deviceName: String,
        val processorAbi: String,
        val totalMemoryMB: Long,
        val availableMemoryMB: Long,
        val totalStorageGB: Double,
        val availableStorageGB: Double,
        val supportsMicrophone: Boolean,
        val supportsCamera: Boolean,
        val supportsBluetooth: Boolean,
        val supportsTouchscreen: Boolean
    )

    fun getDetails(context: Context): DeviceDetails {

        val activityManager =
            context.getSystemService(
                Context.ACTIVITY_SERVICE
            ) as ActivityManager

        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val totalMemory =
            memoryInfo.totalMem / (1024 * 1024)

        val availableMemory =
            memoryInfo.availMem / (1024 * 1024)

        val stat = StatFs(
            Environment.getDataDirectory().absolutePath
        )

        val totalStorage =
            stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        val availableStorage =
            stat.availableBytes / (1024.0 * 1024.0 * 1024.0)

        val packageManager = context.packageManager

        return DeviceDetails(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkVersion = Build.VERSION.SDK_INT,
            deviceName = Build.DEVICE.orEmpty(),
            processorAbi = Build.SUPPORTED_ABIS.firstOrNull()
                ?: "Desconocida",
            totalMemoryMB = totalMemory,
            availableMemoryMB = availableMemory,
            totalStorageGB = totalStorage,
            availableStorageGB = availableStorage,
            supportsMicrophone = packageManager.hasSystemFeature(
                PackageManager.FEATURE_MICROPHONE
            ),
            supportsCamera = packageManager.hasSystemFeature(
                PackageManager.FEATURE_CAMERA_ANY
            ),
            supportsBluetooth = packageManager.hasSystemFeature(
                PackageManager.FEATURE_BLUETOOTH
            ),
            supportsTouchscreen = packageManager.hasSystemFeature(
                PackageManager.FEATURE_TOUCHSCREEN
            )
        )
    }

    /**
     * Comprueba si el dispositivo cumple
     * los requisitos básicos de ARG AI.
     */
    fun isCompatible(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }

    /**
     * Genera un informe técnico.
     */
    fun generateReport(context: Context): String {

        val device = getDetails(context)

        return buildString {
            appendLine("ARG AI - INFORMACIÓN DEL DISPOSITIVO")
            appendLine()
            appendLine("Fabricante: ${device.manufacturer}")
            appendLine("Modelo: ${device.model}")
            appendLine("Marca: ${device.brand}")
            appendLine("Android: ${device.androidVersion}")
            appendLine("SDK: ${device.sdkVersion}")
            appendLine("Procesador ABI: ${device.processorAbi}")
            appendLine()
            appendLine("RAM total: ${device.totalMemoryMB} MB")
            appendLine("RAM disponible: ${device.availableMemoryMB} MB")
            appendLine(
                "Almacenamiento total: ${
                    "%.2f".format(device.totalStorageGB)
                } GB"
            )
            appendLine(
                "Almacenamiento libre: ${
                    "%.2f".format(device.availableStorageGB)
                } GB"
            )
            appendLine()
            appendLine("Micrófono: ${device.supportsMicrophone}")
            appendLine("Cámara: ${device.supportsCamera}")
            appendLine("Bluetooth: ${device.supportsBluetooth}")
            appendLine("Pantalla táctil: ${device.supportsTouchscreen}")
            appendLine()
            appendLine("Compatible con ARG AI: ${isCompatible()}")
        }
    }
}
