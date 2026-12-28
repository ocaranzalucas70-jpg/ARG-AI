
package com.argai.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.argai.app.accessibility.ARGAccessibilityService

object PrivacyManager {

    data class PermissionStatus(
        val microphone: Boolean,
        val notifications: Boolean,
        val internetAvailable: Boolean,
        val accessibilityEnabled: Boolean,
        val screenCaptureAuthorized: Boolean
    )

    /**
     * Consulta el estado de los permisos.
     */
    fun getPermissionStatus(
        context: Context
    ): PermissionStatus {

        val microphone =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        val notifications =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        val accessibility =
            ARGAccessibilityService.instance != null

        return PermissionStatus(
            microphone = microphone,
            notifications = notifications,
            internetAvailable = true,
            accessibilityEnabled = accessibility,
            screenCaptureAuthorized = ScreenCaptureManager.isCapturing()
        )
    }

    /**
     * Comprueba si el usuario activó el servicio
     * de accesibilidad de ARG AI.
     */
    fun isAccessibilityEnabled(): Boolean {
        return ARGAccessibilityService.instance != null
    }

    /**
     * Comprueba si la captura de pantalla está activa.
     */
    fun isScreenCaptureActive(): Boolean {
        return ScreenCaptureManager.isCapturing()
    }

    /**
     * Elimina el historial local.
     */
    fun deleteConversationHistory(context: Context) {
        ConversationManager.clearHistory(context)
        ChatMemory.clearAll()
    }

    /**
     * Elimina solamente la memoria temporal.
     */
    fun clearTemporaryMemory() {
        ChatMemory.clearAll()
    }

    /**
     * Consulta las preferencias de privacidad.
     */
    fun isHistorySavingEnabled(context: Context): Boolean {
        return AppSettings.getSettings(context).saveHistory
    }

    /**
     * Genera un resumen del estado de privacidad.
     */
    fun getPrivacySummary(
        context: Context
    ): String {

        val status = getPermissionStatus(context)

        return buildString {
            appendLine("PRIVACIDAD DE ARG AI")
            appendLine()
            appendLine("Micrófono: ${status.microphone}")
            appendLine("Notificaciones: ${status.notifications}")
            appendLine("Accesibilidad: ${status.accessibilityEnabled}")
            appendLine("Captura de pantalla activa: ${status.screenCaptureAuthorized}")
            appendLine("Guardado del historial: ${isHistorySavingEnabled(context)}")
            appendLine()
            appendLine("Las capturas y acciones requieren autorización del usuario.")
        }
    }
}
