
package com.argai.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter

object ChatExporter {

    enum class ExportFormat {
        TXT,
        JSON
    }

    data class ExportResult(
        val success: Boolean,
        val message: String,
        val fileName: String
    )

    /**
     * Exporta una conversación en formato TXT o JSON.
     *
     * El usuario selecciona el destino mediante una URI
     * obtenida del selector de archivos de Android.
     */
    fun exportConversation(
        context: Context,
        conversationId: String,
        destination: Uri,
        format: ExportFormat
    ): ExportResult {

        val conversation = ConversationManager.getConversation(
            context,
            conversationId
        ) ?: return ExportResult(
            false,
            "No se encontró la conversación.",
            ""
        )

        val fileName = buildFileName(
            conversation.title,
            format
        )

        return try {
            val output = context.contentResolver.openOutputStream(
                destination,
                "wt"
            ) ?: return ExportResult(
                false,
                "No se pudo abrir el archivo de destino.",
                fileName
            )

            output.use { stream ->
                OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->

                    when (format) {
                        ExportFormat.TXT -> {
                            writer.write(
                                buildText(conversation)
                            )
                        }

                        ExportFormat.JSON -> {
                            writer.write(
                                buildJson(conversation).toString(2)
                            )
                        }
                    }
                }
            }

            ExportResult(
                true,
                "Conversación exportada correctamente.",
                fileName
            )

        } catch (e: Exception) {
            ExportResult(
                false,
                e.message ?: "Error al exportar la conversación.",
                fileName
            )
        }
    }

    private fun buildText(
        conversation: ConversationManager.Conversation
    ): String {

        return buildString {
            appendLine("ARG AI - Historial de conversación")
            appendLine("Título: ${conversation.title}")
            appendLine("ID: ${conversation.id}")
            appendLine("Fecha: ${conversation.createdAt}")
            appendLine("----------------------------------------")
            appendLine()

            conversation.messages.forEach { message ->

                val sender = if (message.isUser) {
                    "USUARIO"
                } else {
                    "ARG AI"
                }

                appendLine("[$sender]")
                appendLine(message.text)

                message.provider?.let {
                    appendLine("Proveedor: $it")
                }

                appendLine("Fecha: ${message.timestamp}")
                appendLine()
            }
        }
    }

    private fun buildJson(
        conversation: ConversationManager.Conversation
    ): JSONObject {

        val root = JSONObject()

        root.put("application", "ARG AI")
        root.put("conversation_id", conversation.id)
        root.put("title", conversation.title)
        root.put("created_at", conversation.createdAt)
        root.put("updated_at", conversation.updatedAt)

        val messages = JSONArray()

        conversation.messages.forEach { message ->

            val item = JSONObject()

            item.put("id", message.id)
            item.put("text", message.text)
            item.put("is_user", message.isUser)
            item.put("timestamp", message.timestamp)
            item.put("provider", message.provider ?: JSONObject.NULL)

            messages.put(item)
        }

        root.put("messages", messages)

        return root
    }

    private fun buildFileName(
        title: String,
        format: ExportFormat
    ): String {

        val safeTitle = title
            .replace(Regex("[^a-zA-Z0-9áéíóúÁÉÍÓÚñÑ_-]"), "_")
            .take(40)
            .ifBlank { "conversacion" }

        val extension = when (format) {
            ExportFormat.TXT -> "txt"
            ExportFormat.JSON -> "json"
        }

        return "ARG_AI_${safeTitle}.$extension"
    }
}
