
package com.argai.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ARGCodeChangeProposal(
    val success: Boolean,
    val message: String,
    val projectId: String? = null,
    val filePath: String? = null,
    val originalContent: String? = null,
    val proposedContent: String? = null
)

data class ARGCodeApplyResult(
    val success: Boolean,
    val message: String,
    val filePath: String? = null
)

object ProjectCodeAssistant {

    private const val MAX_FILE_SIZE = 50000

    /**
     * Genera una propuesta de modificación sin alterar el archivo.
     */
    suspend fun proposeChange(
        context: Context,
        projectId: String,
        filePath: String,
        instructions: String
    ): ARGCodeChangeProposal = withContext(Dispatchers.IO) {

        if (
            projectId.isBlank() ||
            filePath.isBlank() ||
            instructions.isBlank()
        ) {
            return@withContext ARGCodeChangeProposal(
                false,
                "Faltan datos para generar la modificación."
            )
        }

        try {
            val project = ProjectManager.getProject(
                context,
                projectId
            ) ?: return@withContext ARGCodeChangeProposal(
                false,
                "No se encontró el proyecto."
            )

            val fileResult = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (!fileResult.success) {
                return@withContext ARGCodeChangeProposal(
                    false,
                    "No se pudo leer el archivo."
                )
            }

            val original = fileResult.content ?: ""

            if (original.length > MAX_FILE_SIZE) {
                return@withContext ARGCodeChangeProposal(
                    false,
                    "El archivo supera el límite de análisis."
                )
            }

            val prompt = """
                Sos ARG AI, un asistente experto en programación.

                Necesitás modificar un archivo existente.

                PROYECTO:
                ${project.name}

                ARCHIVO:
                $filePath

                CÓDIGO ORIGINAL:
                ```text
                $original
                ```

                MODIFICACIÓN SOLICITADA:
                $instructions

                REGLAS:
                1. Conservá las funciones existentes que no necesiten cambios.
                2. No inventes dependencias ni APIs.
                3. No elimines funcionalidades sin justificación.
                4. Conservá el lenguaje de programación original.
                5. Devolvé el archivo completo modificado.
                6. No agregues explicaciones fuera del código.
                7. Si no podés realizar la modificación con seguridad,
                   explicá el problema en lugar de inventar código.
            """.trimIndent()

            val response = AIEngine.sendMessage(prompt)

            if (!response.success) {
                return@withContext ARGCodeChangeProposal(
                    false,
                    response.error ?: "La IA no pudo generar el cambio.",
                    projectId,
                    filePath,
                    original
                )
            }

            val proposed = extractCode(response.content)

            if (proposed.isBlank()) {
                return@withContext ARGCodeChangeProposal(
                    false,
                    "La IA devolvió una propuesta vacía.",
                    projectId,
                    filePath,
                    original
                )
            }

            ARGCodeChangeProposal(
                success = true,
                message = "Propuesta generada. Revisala antes de aplicarla.",
                projectId = projectId,
                filePath = filePath,
                originalContent = original,
                proposedContent = proposed
            )

        } catch (e: Exception) {
            ARGCodeChangeProposal(
                false,
                "Error al generar la propuesta: ${e.message}",
                projectId,
                filePath
            )
        }
    }

    /**
     * Aplica una propuesta solamente cuando el usuario lo solicita.
     * Comprueba que el archivo original no haya cambiado.
     */
    suspend fun applyChange(
        context: Context,
        proposal: ARGCodeChangeProposal
    ): ARGCodeApplyResult = withContext(Dispatchers.IO) {

        if (!proposal.success) {
            return@withContext ARGCodeApplyResult(
                false,
                "La propuesta no es válida."
            )
        }

        val projectId = proposal.projectId
        val filePath = proposal.filePath
        val original = proposal.originalContent
        val proposed = proposal.proposedContent

        if (
            projectId.isNullOrBlank() ||
            filePath.isNullOrBlank() ||
            original == null ||
            proposed.isNullOrBlank()
        ) {
            return@withContext ARGCodeApplyResult(
                false,
                "La propuesta está incompleta.",
                filePath
            )
        }

        try {
            val current = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (!current.success) {
                return@withContext ARGCodeApplyResult(
                    false,
                    "No se pudo verificar el archivo original.",
                    filePath
                )
            }

            if (current.content != original) {
                return@withContext ARGCodeApplyResult(
                    false,
                    "El archivo cambió desde que se generó la propuesta. Generá una nueva.",
                    filePath
                )
            }

            // Guardar una versión previa antes de modificar.
            ProjectVersionManager.saveVersion(
                context,
                projectId,
                filePath,
                "Antes de aplicar cambio de ARG AI"
            )

            val result = ProjectManager.writeFile(
                context,
                projectId,
                filePath,
                proposed
            )

            if (!result.success) {
                return@withContext ARGCodeApplyResult(
                    false,
                    result.message,
                    filePath
                )
            }

            ProjectWorkspaceManager.setDirty(
                context,
                projectId,
                filePath,
                false
            )

            ARGCodeApplyResult(
                true,
                "Modificación aplicada correctamente.",
                filePath
            )

        } catch (e: Exception) {
            ARGCodeApplyResult(
                false,
                "Error al aplicar la modificación: ${e.message}",
                filePath
            )
        }
    }

    /**
     * Descarta una propuesta sin modificar el archivo.
     */
    fun discardProposal(
        proposal: ARGCodeChangeProposal
    ): ARGCodeApplyResult {
        return ARGCodeApplyResult(
            true,
            "Propuesta descartada.",
            proposal.filePath
        )
    }

    /**
     * Extrae el código de una respuesta que puede contener
     * bloques Markdown.
     */
    private fun extractCode(response: String): String {

        val text = response.trim()

        if (!text.startsWith("```")) {
            return text
        }

        val firstNewLine = text.indexOf('\n')

        if (firstNewLine == -1) {
            return text
        }

        val closingFence = text.lastIndexOf("```")

        if (closingFence <= firstNewLine) {
            return text
        }

        return text.substring(
            firstNewLine + 1,
            closingFence
        ).trim()
    }
}
