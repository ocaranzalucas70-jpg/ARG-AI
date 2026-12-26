
package com.argai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class DocumentInfo(
    val name: String,
    val extension: String,
    val sizeBytes: Long,
    val characterCount: Int,
    val wordCount: Int,
    val lineCount: Int
)

data class DocumentResult(
    val success: Boolean,
    val message: String,
    val info: DocumentInfo? = null,
    val content: String = ""
)

data class DocumentChunk(
    val index: Int,
    val total: Int,
    val content: String
)

object DocumentAnalyzer {

    private const val MAX_DOCUMENT_SIZE = 10L * 1024L * 1024L
    private const val MAX_CHUNK_SIZE = 12000

    private val supportedExtensions = setOf(
        "txt",
        "json",
        "xml",
        "html",
        "htm",
        "csv",
        "md",
        "log",
        "kt",
        "java",
        "py",
        "js",
        "css"
    )

    suspend fun analyzeFile(file: File): DocumentResult =
        withContext(Dispatchers.IO) {

            try {
                if (!file.exists() || !file.isFile) {
                    return@withContext DocumentResult(
                        false,
                        "El archivo no existe."
                    )
                }

                if (file.length() > MAX_DOCUMENT_SIZE) {
                    return@withContext DocumentResult(
                        false,
                        "El documento supera el límite de 10 MB."
                    )
                }

                val extension = file.extension.lowercase(Locale.ROOT)

                if (extension !in supportedExtensions) {
                    return@withContext DocumentResult(
                        false,
                        "Formato no compatible: $extension"
                    )
                }

                val content = file.readText(Charsets.UTF_8)

                if (content.isBlank()) {
                    return@withContext DocumentResult(
                        false,
                        "El documento está vacío."
                    )
                }

                DocumentResult(
                    success = true,
                    message = "Documento analizado correctamente.",
                    info = createInfo(
                        file.name,
                        extension,
                        file.length(),
                        content
                    ),
                    content = content
                )

            } catch (e: Exception) {
                DocumentResult(
                    false,
                    e.message ?: "No se pudo analizar el documento."
                )
            }
        }

    fun analyzeText(
        name: String,
        content: String
    ): DocumentResult {
        if (content.isBlank()) {
            return DocumentResult(
                false,
                "El contenido está vacío."
            )
        }

        if (content.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT_SIZE) {
            return DocumentResult(
                false,
                "El contenido supera el límite de 10 MB."
            )
        }

        val extension = name.substringAfterLast(
            '.',
            ""
        ).lowercase(Locale.ROOT)

        return DocumentResult(
            success = true,
            message = "Texto analizado correctamente.",
            info = createInfo(
                name,
                extension,
                content.toByteArray(Charsets.UTF_8).size.toLong(),
                content
            ),
            content = content
        )
    }

    private fun createInfo(
        name: String,
        extension: String,
        size: Long,
        content: String
    ): DocumentInfo {
        return DocumentInfo(
            name = name,
            extension = extension,
            sizeBytes = size,
            characterCount = content.length,
            wordCount = content.trim()
                .split(Regex("\\s+"))
                .count { it.isNotBlank() },
            lineCount = content.lines().size
        )
    }

    /**
     * Divide un documento largo en fragmentos.
     */
    fun splitIntoChunks(
        content: String,
        maxChunkSize: Int = MAX_CHUNK_SIZE
    ): List<DocumentChunk> {
        require(maxChunkSize > 0) {
            "El tamaño del fragmento debe ser mayor que cero."
        }

        if (content.isEmpty()) return emptyList()

        val pieces = mutableListOf<String>()
        var start = 0

        while (start < content.length) {
            var end = minOf(
                start + maxChunkSize,
                content.length
            )

            if (end < content.length) {
                val paragraphBreak = content.lastIndexOf(
                    "\n\n",
                    end
                )

                val lineBreak = content.lastIndexOf(
                    '\n',
                    end
                )

                val preferredEnd = when {
                    paragraphBreak > start -> paragraphBreak
                    lineBreak > start -> lineBreak
                    else -> end
                }

                end = preferredEnd
            }

            if (end <= start) {
                end = minOf(
                    start + maxChunkSize,
                    content.length
                )
            }

            pieces.add(content.substring(start, end).trim())
            start = end
        }

        val total = pieces.size

        return pieces.mapIndexed { index, piece ->
            DocumentChunk(
                index = index + 1,
                total = total,
                content = piece
            )
        }
    }

    /**
     * Construye una solicitud de resumen.
     * El envío real depende del AIEngine.
     */
    fun buildSummaryPrompt(
        documentName: String,
        content: String
    ): String {
        return """
            Analizá el siguiente documento.

            Nombre: $documentName

            Necesito:
            1. Un resumen claro.
            2. Los puntos más importantes.
            3. Los datos relevantes.
            4. Las conclusiones principales.

            No inventes información.
            Si algo no está en el documento, indicá que no aparece.

            DOCUMENTO:
            $content
        """.trimIndent()
    }

    /**
     * Genera un resumen utilizando el proveedor seleccionado.
     */
    suspend fun summarizeDocument(
        documentName: String,
        content: String
    ): String {
        val prompt = buildSummaryPrompt(
            documentName,
            content
        )

        val response = AIEngine.sendMessage(prompt)

        return if (response.success) {
            response.text
        } else {
            "No se pudo resumir el documento: ${
                response.error ?: "Error desconocido"
            }"
        }
    }
}
