
package com.argai.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {

    private const val BACKUP_VERSION = 1

    data class BackupResult(
        val success: Boolean,
        val message: String
    )

    /**
     * Exporta las conversaciones y configuraciones a un archivo JSON.
     */
    fun exportBackup(
        context: Context,
        destination: Uri
    ): BackupResult {
        return try {
            val conversations = ConversationManager.getAllConversations(context)

            val conversationArray = JSONArray()

            conversations.forEach { conversation ->
                val conversationObject = JSONObject().apply {
                    put("id", conversation.id)
                    put("title", conversation.title)
                    put("createdAt", conversation.createdAt)
                    put("updatedAt", conversation.updatedAt)

                    val messages = JSONArray()

                    conversation.messages.forEach { message ->
                        messages.put(JSONObject().apply {
                            put("id", message.id)
                            put(
                                "role",
                                if (message.isUser) "user" else "assistant"
                            )
                            put("content", message.text)
                            put("timestamp", message.timestamp)
                        })
                    }

                    put("messages", messages)
                }

                conversationArray.put(conversationObject)
            }

            val appSettings = AppSettings.getSettings(context)
            val settings = JSONObject().apply {
                put("theme", ThemeManager.getSavedTheme(context))
                put("language", appSettings.language)
                put("voiceEnabled", appSettings.voiceEnabled)
                put("notificationsEnabled", appSettings.notificationsEnabled)
                put("autoSpeak", appSettings.autoSpeak)
                put("saveHistory", appSettings.saveHistory)
            }

            val backup = JSONObject().apply {
                put("backupVersion", BACKUP_VERSION)
                put("app", "ARG AI")
                put("createdAt", System.currentTimeMillis())
                put("settings", settings)
                put("conversations", conversationArray)
            }

            context.contentResolver.openOutputStream(destination)?.use { stream ->
                OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                    writer.write(backup.toString(2))
                }
            } ?: return BackupResult(
                false,
                "No se pudo abrir el archivo de destino."
            )

            BackupResult(true, "Copia de seguridad creada correctamente.")

        } catch (e: Exception) {
            BackupResult(
                false,
                e.message ?: "Error al crear la copia de seguridad."
            )
        }
    }

    /**
     * Restaura conversaciones desde un archivo JSON.
     * Las conversaciones existentes se conservan.
     */
    fun importBackup(
        context: Context,
        source: Uri
    ): BackupResult {
        return try {
            val content = context.contentResolver
                .openInputStream(source)
                ?.use { input ->
                    BufferedReader(
                        InputStreamReader(input, Charsets.UTF_8)
                    ).readText()
                } ?: return BackupResult(
                    false,
                    "No se pudo leer el archivo."
                )

            val backup = JSONObject(content)

            if (backup.optString("app") != "ARG AI") {
                return BackupResult(
                    false,
                    "El archivo no pertenece a ARG AI."
                )
            }

            if (backup.optInt("backupVersion", -1) != BACKUP_VERSION) {
                return BackupResult(
                    false,
                    "Versión de copia de seguridad no compatible."
                )
            }

            val conversations = backup.optJSONArray("conversations")
                ?: return BackupResult(
                    false,
                    "El archivo no contiene conversaciones."
                )

            var imported = 0

            for (index in 0 until conversations.length()) {
                val item = conversations.getJSONObject(index)

                val messagesJson = item.optJSONArray("messages")
                    ?: JSONArray()

                val conversation = ConversationManager.createConversation(
                    context,
                    item.optString("title", "Nueva conversación")
                )

                for (messageIndex in 0 until messagesJson.length()) {
                    val message = messagesJson.getJSONObject(messageIndex)
                    val role = message.optString("role")
                    val isUser = message.optBoolean(
                        "isUser",
                        role.equals("user", ignoreCase = true)
                    )

                    ConversationManager.addMessage(
                        context = context,
                        conversationId = conversation.id,
                        text = message.optString(
                            "content",
                            message.optString("text")
                        ),
                        isUser = isUser,
                        provider = message.optString("provider")
                            .takeIf { it.isNotBlank() }
                    )
                }

                imported++
            }

            BackupResult(
                true,
                "Se importaron $imported conversaciones."
            )

        } catch (e: Exception) {
            BackupResult(
                false,
                e.message ?: "Error al restaurar la copia."
            )
        }
    }

    /**
     * Devuelve un nombre sugerido para el archivo de respaldo.
     */
    fun getBackupFileName(): String {
        val date = SimpleDateFormat(
            "yyyy-MM-dd_HH-mm",
            Locale.getDefault()
        ).format(Date())

        return "ARG_AI_Backup_$date.json"
    }
}
