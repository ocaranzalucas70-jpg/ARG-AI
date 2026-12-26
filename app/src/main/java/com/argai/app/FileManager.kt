
package com.argai.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

data class ARGFileInfo(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class ARGFileResult(
    val success: Boolean,
    val message: String,
    val content: String? = null,
    val fileInfo: ARGFileInfo? = null
)

object FileManager {

    private const val MAX_TEXT_SIZE = 5L * 1024L * 1024L

    /**
     * Obtiene información de un archivo seleccionado.
     */
    fun getFileInfo(
        context: Context,
        uri: Uri
    ): ARGFileInfo? {
        return try {
            var name = "archivo"
            var size = -1L

            context.contentResolver.query(
                uri,
                arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    OpenableColumns.SIZE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                    )

                    val sizeIndex = cursor.getColumnIndex(
                        OpenableColumns.SIZE
                    )

                    if (nameIndex >= 0) {
                        name = cursor.getString(nameIndex) ?: name
                    }

                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        size = cursor.getLong(sizeIndex)
                    }
                }
            }

            ARGFileInfo(
                name = name,
                mimeType = context.contentResolver.getType(uri)
                    ?: "application/octet-stream",
                sizeBytes = size
            )

        } catch (_: Exception) {
            null
        }
    }

    /**
     * Lee un archivo de texto.
     */
    fun readTextFile(
        context: Context,
        uri: Uri
    ): ARGFileResult {
        return try {
            val info = getFileInfo(context, uri)
                ?: return ARGFileResult(
                    false,
                    "No se pudo obtener información del archivo."
                )

            if (info.sizeBytes > MAX_TEXT_SIZE) {
                return ARGFileResult(
                    false,
                    "El archivo supera el límite de 5 MB."
                )
            }

            val content = context.contentResolver
                .openInputStream(uri)
                ?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0L

                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break

                        total += count

                        if (total > MAX_TEXT_SIZE) {
                            throw IOException(
                                "El archivo supera el límite de 5 MB."
                            )
                        }

                        output.write(buffer, 0, count)
                    }

                    output.toString(Charsets.UTF_8.name())
                } ?: return ARGFileResult(
                    false,
                    "No se pudo abrir el archivo."
                )

            ARGFileResult(
                success = true,
                message = "Archivo leído correctamente.",
                content = content,
                fileInfo = info
            )

        } catch (e: Exception) {
            ARGFileResult(
                false,
                e.message ?: "Error al leer el archivo."
            )
        }
    }

    /**
     * Exporta texto a una ubicación elegida por el usuario.
     */
    fun writeTextFile(
        context: Context,
        destination: Uri,
        content: String
    ): ARGFileResult {
        return try {
            context.contentResolver.openOutputStream(
                destination,
                "wt"
            )?.use { output ->
                output.write(
                    content.toByteArray(Charsets.UTF_8)
                )
                output.flush()
            } ?: return ARGFileResult(
                false,
                "No se pudo abrir el destino."
            )

            ARGFileResult(
                true,
                "Archivo guardado correctamente."
            )

        } catch (e: Exception) {
            ARGFileResult(
                false,
                e.message ?: "No se pudo guardar el archivo."
            )
        }
    }

    /**
     * Copia un archivo seleccionado al almacenamiento privado
     * de ARG AI.
     */
    fun copyToAppStorage(
        context: Context,
        source: Uri,
        destinationName: String
    ): ARGFileResult {
        return try {
            val safeName = destinationName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .take(120)
                .ifBlank { "archivo.bin" }

            val destination = File(
                context.filesDir,
                safeName
            )

            context.contentResolver.openInputStream(source)
                ?.use { input ->
                    destination.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return ARGFileResult(
                    false,
                    "No se pudo leer el archivo de origen."
                )

            ARGFileResult(
                success = true,
                message = "Archivo copiado al almacenamiento privado.",
                fileInfo = ARGFileInfo(
                    name = destination.name,
                    mimeType = "application/octet-stream",
                    sizeBytes = destination.length()
                )
            )

        } catch (e: Exception) {
            ARGFileResult(
                false,
                e.message ?: "Error al copiar el archivo."
            )
        }
    }

    /**
     * Lista archivos guardados en el almacenamiento privado.
     */
    fun listAppFiles(context: Context): List<ARGFileInfo> {
        return context.filesDir.listFiles()
            ?.filter { it.isFile }
            ?.map {
                ARGFileInfo(
                    name = it.name,
                    mimeType = "application/octet-stream",
                    sizeBytes = it.length()
                )
            }
            ?: emptyList()
    }

    /**
     * Elimina un archivo privado por su nombre.
     */
    fun deleteAppFile(
        context: Context,
        fileName: String
    ): Boolean {
        val safeName = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')

        val file = File(context.filesDir, safeName)

        return file.isFile && file.delete()
    }

    /**
     * Convierte bytes a una representación legible.
     */
    fun formatFileSize(bytes: Long): String {
        if (bytes < 0) return "Tamaño desconocido"

        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 ->
                "%.2f KB".format(bytes / 1024.0)

            bytes < 1024L * 1024L * 1024L ->
                "%.2f MB".format(bytes / (1024.0 * 1024.0))

            else ->
                "%.2f GB".format(
                    bytes / (1024.0 * 1024.0 * 1024.0)
                )
        }
    }
}
