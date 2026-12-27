
package com.argai.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ARGCodeIssue(
    val severity: String,
    val title: String,
    val description: String,
    val filePath: String? = null,
    val suggestedFix: String? = null
)

data class ARGCodeReviewResult(
    val success: Boolean,
    val message: String,
    val projectId: String? = null,
    val projectName: String? = null,
    val issues: List<ARGCodeIssue> = emptyList(),
    val summary: String = "",
    val rawResponse: String? = null
)

object ProjectCodeReviewManager {

    private const val MAX_FILES = 40
    private const val MAX_FILE_CHARS = 10000
    private const val MAX_TOTAL_CHARS = 60000

    /**
     * Revisa el proyecto activo.
     */
    suspend fun reviewActiveProject(
        context: Context
    ): ARGCodeReviewResult {

        val project = ProjectActivityManager.getActiveProject(context)
            ?: return ARGCodeReviewResult(
                false,
                "No hay ningún proyecto activo."
            )

        return reviewProject(context, project.id)
    }

    /**
     * Revisa un proyecto específico.
     */
    suspend fun reviewProject(
        context: Context,
        projectId: String
    ): ARGCodeReviewResult = withContext(Dispatchers.IO) {

        if (projectId.isBlank()) {
            return@withContext ARGCodeReviewResult(
                false,
                "El ID del proyecto está vacío."
            )
        }

        try {
            val project = ProjectManager.getProject(
                context,
                projectId
            ) ?: return@withContext ARGCodeReviewResult(
                false,
                "No se encontró el proyecto."
            )

            val files = ProjectManager.listFiles(
                context,
                projectId
            ).take(MAX_FILES)

            if (files.isEmpty()) {
                return@withContext ARGCodeReviewResult(
                    true,
                    "El proyecto no contiene archivos para revisar.",
                    projectId,
                    project.name
                )
            }

            val code = StringBuilder()

            code.appendLine("PROYECTO: ${project.name}")
            code.appendLine("DESCRIPCIÓN: ${project.description}")
            code.appendLine()

            var includedFiles = 0

            for (file in files) {

                if (code.length >= MAX_TOTAL_CHARS) break

                val result = ProjectManager.readFile(
                    context,
                    projectId,
                    file.path
                )

                if (!result.success) continue

                val content = result.content ?: continue

                val remaining = MAX_TOTAL_CHARS - code.length
                if (remaining <= 0) break

                val limited = content.take(
                    minOf(MAX_FILE_CHARS, remaining)
                )

                code.appendLine("ARCHIVO: ${file.path}")
                code.appendLine("```")
                code.appendLine(limited)
                code.appendLine("```")
                code.appendLine()

                includedFiles++
            }

            if (includedFiles == 0) {
                return@withContext ARGCodeReviewResult(
                    false,
                    "No se pudieron leer archivos del proyecto.",
                    projectId,
                    project.name
                )
            }

            val prompt = """
                Sos un ingeniero senior de software especializado
                en auditoría y revisión de código.

                Revisá el siguiente proyecto.

                ${code}

                ANALIZÁ:

                1. Errores de sintaxis evidentes.
                2. Posibles errores lógicos.
                3. Problemas de rendimiento.
                4. Problemas de seguridad.
                5. Código duplicado.
                6. Funciones incompletas.
                7. Dependencias y compatibilidad.
                8. Organización y arquitectura.
                9. Posibles problemas de compilación.
                10. Mejoras recomendadas.

                FORMATO OBLIGATORIO:

                RESUMEN:
                Explicación general del estado del proyecto.

                ERROR:
                Problema crítico que puede impedir el funcionamiento.

                ADVERTENCIA:
                Problema potencial que necesita revisión.

                MEJORA:
                Recomendación de optimización.

                Para cada problema indicá el archivo y la causa.
                No inventes errores ni afirmes haber compilado el proyecto.
                Diferenciá los problemas comprobables de las sospechas.
                Respondé en español.
            """.trimIndent()

            val response = AIEngine.sendMessage(prompt)

            if (!response.success) {
                return@withContext ARGCodeReviewResult(
                    false,
                    response.error ?: "No se pudo completar la revisión.",
                    projectId,
                    project.name
                )
            }

            val raw = response.content

            ARGCodeReviewResult(
                success = true,
                message = "Revisión de código completada.",
                projectId = projectId,
                projectName = project.name,
                issues = parseIssues(raw),
                summary = extractSummary(raw),
                rawResponse = raw
            )

        } catch (e: Exception) {
            ARGCodeReviewResult(
                false,
                "Error durante la revisión: ${e.message}",
                projectId
            )
        }
    }

    /**
     * Revisa un archivo individual.
     */
    suspend fun reviewFile(
        context: Context,
        projectId: String,
        filePath: String
    ): ARGCodeReviewResult = withContext(Dispatchers.IO) {

        try {
            val project = ProjectManager.getProject(
                context,
                projectId
            ) ?: return@withContext ARGCodeReviewResult(
                false,
                "Proyecto no encontrado."
            )

            val file = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (!file.success) {
                return@withContext ARGCodeReviewResult(
                    false,
                    "No se pudo leer el archivo.",
                    projectId,
                    project.name
                )
            }

            val content = file.content ?: ""

            val prompt = """
                Sos ARG AI, especialista en revisión de software.

                Revisá este archivo:

                Proyecto: ${project.name}
                Archivo: $filePath

                CÓDIGO:
                ```
                ${content.take(MAX_FILE_CHARS)}
                ```

                Detectá:
                - Errores potenciales.
                - Problemas lógicos.
                - Seguridad.
                - Rendimiento.
                - Compatibilidad.
                - Mejoras.

                Indicá gravedad, explicación y solución sugerida.
                No inventes errores.
                Respondé en español.
            """.trimIndent()

            val response = AIEngine.sendMessage(prompt)

            ARGCodeReviewResult(
                success = response.success,
                message = if (response.success) {
                    "Archivo revisado."
                } else {
                    response.error ?: "Error al revisar archivo."
                },
                projectId = projectId,
                projectName = project.name,
                issues = if (response.success) {
                    parseIssues(response.content)
                } else {
                    emptyList()
                },
                summary = if (response.success) {
                    extractSummary(response.content)
                } else {
                    ""
                },
                rawResponse = if (response.success) {
                    response.content
                } else {
                    null
                }
            )

        } catch (e: Exception) {
            ARGCodeReviewResult(
                false,
                "Error al revisar archivo: ${e.message}",
                projectId
            )
        }
    }

    /**
     * Convierte las secciones de la respuesta en problemas.
     * La respuesta original siempre se conserva.
     */
    private fun parseIssues(response: String): List<ARGCodeIssue> {

        val issues = mutableListOf<ARGCodeIssue>()

        val lines = response.lines()

        var currentSeverity = "INFO"
        var currentTitle = ""
        var currentDescription = StringBuilder()

        fun saveIssue() {
            if (currentTitle.isBlank()) return

            val text = currentDescription.toString().trim()

            issues.add(
                ARGCodeIssue(
                    severity = currentSeverity,
                    title = currentTitle,
                    description = text.ifBlank {
                        "Consultar el informe original."
                    },
                    filePath = extractFilePath(text),
                    suggestedFix = null
                )
            )
        }

        for (line in lines) {

            val normalized = line.trim()

            val severity = when {
                normalized.startsWith("ERROR:", true) ||
                    normalized.startsWith("ERROR ", true) -> "ERROR"

                normalized.startsWith("ADVERTENCIA:", true) ||
                    normalized.startsWith("ADVERTENCIA ", true) -> "WARNING"

                normalized.startsWith("MEJORA:", true) ||
                    normalized.startsWith("MEJORA ", true) -> "INFO"

                else -> null
            }

            if (severity != null) {
                saveIssue()

                currentSeverity = severity

                currentTitle = normalized
                    .substringAfter(":")
                    .ifBlank { normalized }
                    .trim()

                currentDescription = StringBuilder()
            } else if (currentTitle.isNotBlank()) {
                currentDescription.appendLine(normalized)
            }
        }

        saveIssue()

        return issues
    }

    private fun extractSummary(response: String): String {

        val lines = response.lines()

        val start = lines.indexOfFirst {
            it.trim().startsWith("RESUMEN:", true)
        }

        if (start == -1) {
            return response.take(1500)
        }

        val result = StringBuilder()

        for (i in start + 1 until lines.size) {
            val line = lines[i].trim()

            if (
                line.startsWith("ERROR:", true) ||
                line.startsWith("ADVERTENCIA:", true) ||
                line.startsWith("MEJORA:", true)
            ) {
                break
            }

            result.appendLine(line)
        }

        return result.toString().trim()
    }

    private fun extractFilePath(text: String): String? {

        val match = Regex(
            """(?:archivo|file)\s*:\s*([^\s,]+)""",
            RegexOption.IGNORE_CASE
        ).find(text)

        return match?.groupValues?.getOrNull(1)
    }
}
