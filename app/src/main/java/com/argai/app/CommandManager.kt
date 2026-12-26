
package com.argai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.util.Locale

enum class ARGCommandType {
    OPEN_APP,
    OPEN_SETTINGS,
    GO_HOME,
    GO_BACK,
    SYSTEM_STATUS,
    UNKNOWN
}

data class ARGCommand(
    val type: ARGCommandType,
    val argument: String = ""
)

data class ARGCommandResult(
    val success: Boolean,
    val message: String
)

object CommandManager {

    fun parseCommand(text: String): ARGCommand {
        val command = text.trim().lowercase(Locale.ROOT)

        return when {
            command in listOf(
                "inicio",
                "ir al inicio",
                "volver al inicio"
            ) -> ARGCommand(ARGCommandType.GO_HOME)

            command in listOf(
                "atrás",
                "volver atrás",
                "retroceder"
            ) -> ARGCommand(ARGCommandType.GO_BACK)

            command in listOf(
                "abrir ajustes",
                "abrir configuración",
                "configuración del teléfono"
            ) -> ARGCommand(ARGCommandType.OPEN_SETTINGS)

            command in listOf(
                "estado del sistema",
                "estado del teléfono",
                "información del sistema"
            ) -> ARGCommand(ARGCommandType.SYSTEM_STATUS)

            command.startsWith("abrir ") -> {
                ARGCommand(
                    ARGCommandType.OPEN_APP,
                    command.removePrefix("abrir ").trim()
                )
            }

            else -> ARGCommand(ARGCommandType.UNKNOWN, text)
        }
    }

    fun executeCommand(
        context: Context,
        command: ARGCommand
    ): ARGCommandResult {
        return try {
            when (command.type) {

                ARGCommandType.OPEN_APP -> {
                    openApp(context, command.argument)
                }

                ARGCommandType.OPEN_SETTINGS -> {
                    openSettings(context)
                }

                ARGCommandType.GO_HOME -> {
                    ARGCommandResult(
                        false,
                        "Para ir al inicio, usá el botón de inicio de Android o habilitá el servicio de accesibilidad."
                    )
                }

                ARGCommandType.GO_BACK -> {
                    ARGCommandResult(
                        false,
                        "Para volver atrás, usá el botón de navegación o habilitá el servicio de accesibilidad."
                    )
                }

                ARGCommandType.SYSTEM_STATUS -> {
                    ARGCommandResult(
                        true,
                        SystemMonitor.formatReport(context)
                    )
                }

                ARGCommandType.UNKNOWN -> {
                    ARGCommandResult(
                        false,
                        "No reconocí ese comando: ${command.argument}"
                    )
                }
            }
        } catch (e: Exception) {
            ARGCommandResult(
                false,
                e.message ?: "No se pudo ejecutar el comando."
            )
        }
    }

    private fun openApp(
        context: Context,
        appName: String
    ): ARGCommandResult {
        if (appName.isBlank()) {
            return ARGCommandResult(
                false,
                "Indicá qué aplicación querés abrir."
            )
        }

        val packageName = resolvePackageName(appName)
            ?: return ARGCommandResult(
                false,
                "Todavía no conozco el paquete de esa aplicación."
            )

        val intent = context.packageManager
            .getLaunchIntentForPackage(packageName)
            ?: return ARGCommandResult(
                false,
                "La aplicación no está instalada o no se puede abrir."
            )

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)

        return ARGCommandResult(
            true,
            "Abriendo $appName."
        )
    }

    private fun resolvePackageName(appName: String): String? {
        return when (appName.lowercase(Locale.ROOT)) {
            "youtube" -> "com.google.android.youtube"
            "chrome" -> "com.android.chrome"
            "google" -> "com.google.android.googlequicksearchbox"
            "gmail" -> "com.google.android.gm"
            "whatsapp" -> "com.whatsapp"
            "instagram" -> "com.instagram.android"
            "facebook" -> "com.facebook.katana"
            "ajustes", "configuración" -> "com.android.settings"
            "play store" -> "com.android.vending"
            else -> null
        }
    }

    private fun openSettings(context: Context): ARGCommandResult {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)

        return ARGCommandResult(
            true,
            "Abriendo la configuración del teléfono."
        )
    }

    /**
     * Abre una página web HTTPS.
     */
    fun openWebsite(
        context: Context,
        url: String
    ): ARGCommandResult {
        return try {
            val uri = Uri.parse(url.trim())

            if (uri.scheme != "https" || uri.host.isNullOrBlank()) {
                return ARGCommandResult(
                    false,
                    "Solo se permiten direcciones HTTPS válidas."
                )
            }

            val intent = Intent(
                Intent.ACTION_VIEW,
                uri
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(intent)

            ARGCommandResult(
                true,
                "Abriendo ${uri.host}."
            )

        } catch (e: Exception) {
            ARGCommandResult(
                false,
                e.message ?: "No se pudo abrir el sitio."
            )
        }
    }
}
