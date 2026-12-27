
package com.argai.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ARGProjectAIResult(
    val success: Boolean,
    val message: String,
    val response: String? = null,
    val projectId: String? = null
)

object ProjectAIManager {

    private const val MAX_FILES = 30
    private const val MAX_FILE_CHARS = 12000
    private const val MAX_CONTEXT_CHARS = 80000

    /**
     * Obtiene el proyecto actualmente activo.
     */
    fun getActiveProject(context: Context): ARGProject? {
        return ProjectActivityManager.getActiveProject(context)
    }

    /**
     * Comprueba si existe un proyecto activo.
     */
    fun hasActiveProject(context: Context): Boolean {
        return getActiveProject(context) != null
    }

    /**
     * Construye el contexto del proyecto para la IA.
     */
    suspend fun buildProjectContext(
        context: Context,
        projectId: String
    ): String = withContext(Dispatchers.IO) {

        val project = ProjectManager.getProject(
            context,
            projectId
        ) ?: return@withContext ""

        val files = ProjectManager.listFiles(
            context,
            projectId
        ).take(MAX_FILES)

        val result = StringBuilder()

        result.appendLine("PROYECTO ACTIVO")
        result.appendLine("Nombre: ${project.name}")
        result.appendLine("Descripción: ${project.description}")
        result.appendLine()
        result.appendLine("ARCHIVOS DEL PROYECTO")
        result.appendLine()

        for (file in files) {

            if (result.length >= MAX_CONTEXT_CHARS) {
                result.appendLine()
                result.appendLine("[Contexto limitado por tamaño]")
                break
            }

            val filePath = file.path

            val fileResult = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (!fileResult.success) continue

            val content = fileResult.content ?: continue

            val remaining = MAX_CONTEXT_CHARS - result.length

            if (remaining <= 0) break

            val limitedContent = content.take(
                minOf(MAX_FILE_CHARS, remaining)
            )

            result.appendLine("ARCHIVO: $filePath")
            result.appendLine("```")
            result.appendLine(limitedContent)
            result.appendLine("```")
            result.appendLine()

            if (content.length > limitedContent.length) {
                result.appendLine("[Archivo truncado]")
            }
        }

        result.toString()
    }

    /**
     * Envía una pregunta a la IA utilizando el proyecto activo.
     */
    suspend fun askAboutProject(
        context: Context,
        question: String
    ): ARGProjectAIResult = withContext(Dispatchers.IO) {

        if (question.isBlank()) {
            return@withContext ARGProjectAIResult(
                false,
                "La pregunta está vacía."
            )
        }

        val project = ProjectActivityManager.getActiveProject(context)
            ?: return@withContext ARGProjectAIResult(
                false,
                "Primero tenés que abrir un proyecto."
            )

        try {
            val projectContext = buildProjectContext(
                context,
                project.id
            )

            if (projectContext.isBlank()) {
                return@withContext ARGProjectAIResult(
                    false,
                    "No se pudo obtener el contexto del proyecto.",
                    projectId = project.id
                )
            }

            val prompt = """
                Sos ARG AI, un asistente especializado en programación.

                Estás trabajando con el siguiente proyecto:

                $projectContext

                INSTRUCCIONES:
                - Analizá el proyecto antes de responder.
                - No inventes archivos ni funciones.
                - Conservá la arquitectura existente.
                - Cuando propongas código, indicá el nombre del archivo.
                - Si modificás código, entregá el archivo completo cuando sea necesario.
                - Explicá los posibles errores y dependencias.
                - No afirmes que modificaste archivos si solamente proporcionaste código.

                CONSULTA DEL USUARIO:
                $question
            """.trimIndent()

            val response = AIEngine.sendMessage(prompt)

            ARGProjectAIResult(
                success = response.success,
                message = if (response.success) {
                    "Análisis del proyecto completado."
                } else {
                    "No se pudo analizar el proyecto."
                },
                response = if (response.success) {
                    response.content
                } else {
                    null
                },
                projectId = project.id
            )

        } catch (e: Exception) {
            ARGProjectAIResult(
                false,
                "Error al consultar el proyecto: ${e.message}",
                projectId = project.id
            )
        }
    }

    /**
     * Analiza un archivo específico.
     */
    suspend fun analyzeFile(
        context: Context,
        projectId: String,
        filePath: String,
        question: String
    ): ARGProjectAIResult {

        if (projectId.isBlank() || filePath.isBlank()) {
            return ARGProjectAIResult(
                false,
                "Proyecto o archivo inválido."
            )
        }

        return withContext(Dispatchers.IO) {

            try {
                val project = ProjectManager.getProject(
                    context,
                    projectId
                ) ?: return@withContext ARGProjectAIResult(
                    false,
                    "No se encontró el proyecto."
                )

                val file = ProjectManager.readFile(
                    context,
                    projectId,
                    filePath
                )

                if (!file.success) {
                    return@withContext ARGProjectAIResult(
                        false,
                        "No se pudo leer el archivo."
                    )
                }

                val content = file.content ?: ""

                val prompt = """
                    Sos ARG AI, un asistente experto en programación.

                    Proyecto: ${project.name}
                    Archivo: $filePath

                    CONTENIDO:
                    ```
                    ${content.take(MAX_FILE_CHARS)}
                    ```

                    CONSULTA:
                    ${question.ifBlank { "Analizá este archivo y explicá su funcionamiento." }}

                    Respondé en español.
                    No inventes contenido que no aparece en el archivo.
                """.trimIndent()

                val response = AIEngine.sendMessage(prompt)

                ARGProjectAIResult(
                    success = response.success,
                    message = if (response.success) {
                        "Archivo analizado."
                    } else {
                        "No se pudo analizar el archivo."
                    },
                    response = if (response.success) {
                        response.content
                    } else {
                        null
                    },
                    projectId = project.id
                )

            } catch (e: Exception) {
                ARGProjectAIResult(
                    false,
                    "Error al analizar archivo: ${e.message}",
                    projectId = projectId
                )
            }
        }
    }
}
