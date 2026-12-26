
package com.argai.app

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream

data class ProjectImportResult(
    val success: Boolean,
    val message: String,
    val projectId: String? = null,
    val project: ARGProject? = null
)

object ProjectImporter {

    private const val MAX_FILES = 2000
    private const val MAX_TOTAL_SIZE = 100L * 1024L * 1024L
    private const val BUFFER_SIZE = 8192

    /**
     * Importa un proyecto ZIP desde una URI del selector de archivos.
     */
    fun importProject(
        context: Context,
        uri: Uri
    ): ProjectImportResult {

        val root = File(context.filesDir, "arg_projects")

        if (!root.exists() && !root.mkdirs()) {
            return ProjectImportResult(
                false,
                "No se pudo crear la carpeta de proyectos."
            )
        }

        val importId = "import_${UUID.randomUUID().toString().replace("-", "")}"
        val temporaryDirectory = File(root, "tmp_$importId")
        val finalDirectory = File(root, importId)

        return try {
            if (!temporaryDirectory.mkdirs()) {
                throw IOException("No se pudo crear la carpeta temporal.")
            }

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("No se pudo abrir el archivo ZIP.")

            var totalBytes = 0L
            var fileCount = 0
            val extractedPaths = HashSet<String>()

            inputStream.use { input ->
                ZipInputStream(BufferedInputStream(input)).use { zip ->

                    val buffer = ByteArray(BUFFER_SIZE)

                    while (true) {
                        val entry = zip.nextEntry ?: break

                        fileCount++

                        if (fileCount > MAX_FILES) {
                            throw IOException(
                                "El ZIP supera el límite de $MAX_FILES entradas."
                            )
                        }

                        val entryName = validateEntryName(entry.name)

                        if (!extractedPaths.add(entryName)) {
                            throw IOException(
                                "El ZIP contiene rutas duplicadas: $entryName"
                            )
                        }

                        val destination = File(
                            temporaryDirectory,
                            entryName
                        )

                        val rootPath = temporaryDirectory.canonicalPath
                        val destinationPath = destination.canonicalPath

                        if (!destinationPath.startsWith(rootPath + File.separator)) {
                            throw IOException("Ruta de archivo no permitida.")
                        }

                        if (entry.isDirectory) {
                            if (!destination.exists() && !destination.mkdirs()) {
                                throw IOException(
                                    "No se pudo crear una carpeta del proyecto."
                                )
                            }
                        } else {
                            val parent = destination.parentFile
                                ?: throw IOException("Ruta de destino inválida.")

                            if (!parent.exists() && !parent.mkdirs()) {
                                throw IOException(
                                    "No se pudo crear una carpeta de destino."
                                )
                            }

                            if (destination.exists()) {
                                throw IOException(
                                    "El ZIP intenta sobrescribir un archivo."
                                )
                            }

                            FileOutputStream(destination).use { output ->
                                while (true) {
                                    val read = zip.read(buffer)

                                    if (read == -1) break

                                    totalBytes += read

                                    if (totalBytes > MAX_TOTAL_SIZE) {
                                        throw IOException(
                                            "El proyecto supera el límite de 100 MB."
                                        )
                                    }

                                    output.write(buffer, 0, read)
                                }
                            }
                        }

                        zip.closeEntry()
                    }
                }
            }

            val metadataFile = File(temporaryDirectory, "project.info")

            if (!metadataFile.exists() || !metadataFile.isFile) {
                throw IOException(
                    "El ZIP no contiene el archivo project.info."
                )
            }

            if (metadataFile.length() > 1024 * 1024) {
                throw IOException("El archivo de información del proyecto es demasiado grande.")
            }

            if (finalDirectory.exists()) {
                throw IOException("Ya existe una carpeta con ese identificador.")
            }

            if (!temporaryDirectory.renameTo(finalDirectory)) {
                throw IOException("No se pudo finalizar la importación.")
            }

            val importedProject = ProjectManager.getProject(
                context,
                importId
            )

            ProjectImportResult(
                success = true,
                message = "Proyecto importado correctamente.",
                projectId = importId,
                project = importedProject
            )

        } catch (e: Exception) {

            deleteRecursively(temporaryDirectory)

            ProjectImportResult(
                success = false,
                message = e.message ?: "Error al importar el proyecto."
            )
        }
    }

    /**
     * Valida los nombres de las entradas del ZIP.
     */
    private fun validateEntryName(name: String): String {

        if (name.isBlank()) {
            throw IOException("El ZIP contiene una ruta vacía.")
        }

        if (name.contains('\u0000')) {
            throw IOException("El ZIP contiene una ruta inválida.")
        }

        val normalized = name.replace('\\', '/')

        if (normalized.startsWith("/") ||
            normalized.matches(Regex("^[A-Za-z]:.*"))
        ) {
            throw IOException("No se permiten rutas absolutas.")
        }

        val parts = normalized.split("/")

        if (parts.any { it == ".." || it == "." }) {
            throw IOException("El ZIP contiene una ruta no permitida.")
        }

        val cleanParts = parts.filter { it.isNotEmpty() }

        if (cleanParts.isEmpty()) {
            throw IOException("Nombre de archivo inválido.")
        }

        return cleanParts.joinToString("/")
    }

    /**
     * Elimina una carpeta y todo su contenido.
     */
    private fun deleteRecursively(file: File) {
        try {
            if (file.isDirectory) {
                file.listFiles()?.forEach { child ->
                    deleteRecursively(child)
                }
            }

            file.delete()
        } catch (_: Exception) {
            // Evita que un error de limpieza oculte el error original.
        }
    }
}
