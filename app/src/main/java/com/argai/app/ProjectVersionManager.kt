
package com.argai.app

import android.content.Context
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ProjectFileVersion(
    val id: String,
    val projectId: String,
    val filePath: String,
    val createdAt: Long,
    val sizeBytes: Long,
    val description: String
)

data class ProjectVersionResult(
    val success: Boolean,
    val message: String,
    val version: ProjectFileVersion? = null,
    val versions: List<ProjectFileVersion> = emptyList()
)

object ProjectVersionManager {

    private const val VERSION_FOLDER = ".arg_versions"
    private const val MAX_VERSIONS_PER_FILE = 30
    private const val MAX_VERSION_SIZE = 5L * 1024L * 1024L

    private fun getVersionRoot(
        context: Context,
        projectId: String
    ): File {

        require(projectId.matches(Regex("[a-zA-Z0-9_-]{1,64}"))) {
            "Identificador de proyecto inválido."
        }

        val projectRoot = File(
            File(context.filesDir, "arg_projects"),
            projectId
        ).canonicalFile

        val root = File(
            projectRoot,
            VERSION_FOLDER
        ).canonicalFile

        if (!root.path.startsWith(projectRoot.path + File.separator)) {
            throw IOException("Ruta de versiones no permitida.")
        }

        if (!projectRoot.isDirectory) {
            throw IOException("El proyecto no existe.")
        }

        if (!root.exists() && !root.mkdirs()) {
            throw IOException("No se pudo crear el historial.")
        }

        return root
    }

    private fun getFileVersionDirectory(
        context: Context,
        projectId: String,
        filePath: String
    ): File {

        val root = getVersionRoot(context, projectId)

        val safeName = filePath
            .replace('\\', '/')
            .replace("/", "__")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")

        if (safeName.isBlank() || safeName == "." || safeName == "..") {
            throw IOException("Nombre de archivo inválido.")
        }

        return File(root, safeName).canonicalFile
    }

    /**
     * Guarda una nueva versión del archivo.
     */
    fun saveVersion(
        context: Context,
        projectId: String,
        filePath: String,
        description: String = "Guardado manual"
    ): ProjectVersionResult {

        return try {
            val fileResult = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (!fileResult.success) {
                return ProjectVersionResult(
                    false,
                    fileResult.message
                )
            }

            val content = fileResult.content
                ?: return ProjectVersionResult(
                    false,
                    "El archivo no contiene texto."
                )

            val contentBytes = content.toByteArray(Charsets.UTF_8)

            if (contentBytes.size > MAX_VERSION_SIZE) {
                return ProjectVersionResult(
                    false,
                    "El archivo supera el límite de 5 MB."
                )
            }

            val directory = getFileVersionDirectory(
                context,
                projectId,
                filePath
            )

            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("No se pudo crear la carpeta de versiones.")
            }

            val now = System.currentTimeMillis()
            val versionId = "v_${now}_${UUID.randomUUID().toString().take(8)}"

            val versionFile = File(directory, "$versionId.txt")
            val metadataFile = File(directory, "$versionId.meta")

            versionFile.writeBytes(contentBytes)

            val safeDescription = description
                .replace("\n", " ")
                .replace("\r", " ")
                .take(200)

            metadataFile.writeText(
                listOf(
                    "id=$versionId",
                    "projectId=$projectId",
                    "filePath=${filePath.replace("\n", "")}",
                    "createdAt=$now",
                    "sizeBytes=${contentBytes.size}",
                    "description=$safeDescription"
                ).joinToString("\n"),
                Charsets.UTF_8
            )

            val version = ProjectFileVersion(
                id = versionId,
                projectId = projectId,
                filePath = filePath,
                createdAt = now,
                sizeBytes = contentBytes.size.toLong(),
                description = safeDescription
            )

            pruneOldVersions(directory)

            ProjectVersionResult(
                true,
                "Versión guardada correctamente.",
                version = version
            )

        } catch (e: Exception) {
            ProjectVersionResult(
                false,
                e.message ?: "No se pudo guardar la versión."
            )
        }
    }

    /**
     * Obtiene el historial de un archivo.
     */
    fun getVersions(
        context: Context,
        projectId: String,
        filePath: String
    ): ProjectVersionResult {

        return try {
            val directory = getFileVersionDirectory(
                context,
                projectId,
                filePath
            )

            if (!directory.exists()) {
                return ProjectVersionResult(
                    true,
                    "Este archivo todavía no tiene versiones."
                )
            }

            val versions = directory.listFiles()
                ?.filter {
                    it.isFile && it.extension == "meta"
                }
                ?.mapNotNull { metadata ->
                    readMetadata(metadata)
                }
                ?.filter {
                    it.projectId == projectId &&
                    it.filePath == filePath
                }
                ?.sortedByDescending {
                    it.createdAt
                }
                ?: emptyList()

            ProjectVersionResult(
                true,
                "Historial obtenido correctamente.",
                versions = versions
            )

        } catch (e: Exception) {
            ProjectVersionResult(
                false,
                e.message ?: "No se pudo obtener el historial."
            )
        }
    }

    /**
     * Restaura una versión anterior del archivo.
     * Antes de restaurar, guarda el contenido actual.
     */
    fun restoreVersion(
        context: Context,
        projectId: String,
        filePath: String,
        versionId: String
    ): ProjectVersionResult {

        return try {
            if (!versionId.matches(Regex("v_[0-9]+_[a-zA-Z0-9]+"))) {
                throw IOException("Identificador de versión inválido.")
            }

            val directory = getFileVersionDirectory(
                context,
                projectId,
                filePath
            )

            val versionFile = File(
                directory,
                "$versionId.txt"
            ).canonicalFile

            if (!versionFile.path.startsWith(directory.canonicalPath + File.separator)) {
                throw IOException("Ruta de versión no permitida.")
            }

            if (!versionFile.isFile) {
                throw IOException("La versión solicitada no existe.")
            }

            val current = ProjectManager.readFile(
                context,
                projectId,
                filePath
            )

            if (current.success) {
                saveVersion(
                    context,
                    projectId,
                    filePath,
                    "Copia automática antes de restaurar"
                )
            }

            val content = versionFile.readText(Charsets.UTF_8)

            val writeResult = ProjectManager.writeFile(
                context,
                projectId,
                filePath,
                content
            )

            if (!writeResult.success) {
                throw IOException(writeResult.message)
            }

            ProjectVersionResult(
                true,
                "Versión restaurada correctamente."
            )

        } catch (e: Exception) {
            ProjectVersionResult(
                false,
                e.message ?: "No se pudo restaurar la versión."
            )
        }
    }

    /**
     * Elimina versiones antiguas y conserva las últimas 30.
     */
    private fun pruneOldVersions(directory: File) {

        val metadata = directory.listFiles()
            ?.filter {
                it.isFile && it.extension == "meta"
            }
            ?.sortedByDescending {
                it.lastModified()
            }
            ?: return

        metadata.drop(MAX_VERSIONS_PER_FILE).forEach { old ->
            val versionId = old.nameWithoutExtension

            File(directory, "$versionId.txt").delete()
            old.delete()
        }
    }

    /**
     * Lee los metadatos de una versión.
     */
    private fun readMetadata(file: File): ProjectFileVersion? {

        return try {
            val values = file.readLines(Charsets.UTF_8)
                .mapNotNull { line ->
                    val separator = line.indexOf('=')

                    if (separator <= 0) {
                        null
                    } else {
                        line.substring(0, separator) to
                            line.substring(separator + 1)
                    }
                }
                .toMap()

            ProjectFileVersion(
                id = values["id"] ?: return null,
                projectId = values["projectId"] ?: return null,
                filePath = values["filePath"] ?: return null,
                createdAt = values["createdAt"]?.toLongOrNull()
                    ?: return null,
                sizeBytes = values["sizeBytes"]?.toLongOrNull()
                    ?: return null,
                description = values["description"] ?: ""
            )

        } catch (_: Exception) {
            null
        }
    }

    /**
     * Elimina el historial de un archivo.
     */
    fun deleteFileHistory(
        context: Context,
        projectId: String,
        filePath: String
    ): ProjectVersionResult {

        return try {
            val directory = getFileVersionDirectory(
                context,
                projectId,
                filePath
            )

            if (!directory.exists()) {
                return ProjectVersionResult(
                    true,
                    "No hay historial para eliminar."
                )
            }

            directory.deleteRecursively()

            ProjectVersionResult(
                true,
                "Historial eliminado correctamente."
            )

        } catch (e: Exception) {
            ProjectVersionResult(
                false,
                e.message ?: "No se pudo eliminar el historial."
            )
        }
    }

    /**
     * Devuelve la fecha de una versión en formato legible.
     */
    fun formatDate(timestamp: Long): String {

        return SimpleDateFormat(
            "dd/MM/yyyy HH:mm:ss",
            Locale.getDefault()
        ).format(Date(timestamp))
    }
}
