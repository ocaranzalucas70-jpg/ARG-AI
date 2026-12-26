
package com.argai.app

import android.content.Context
import java.io.File
import java.io.IOException

data class ARGProject(
    val id: String,
    val name: String,
    val description: String,
    val language: String,
    val path: String,
    val createdAt: Long,
    val updatedAt: Long,
    val fileCount: Int
)

data class ARGProjectFile(
    val name: String,
    val path: String,
    val extension: String,
    val sizeBytes: Long,
    val lastModified: Long
)

data class ARGProjectResult(
    val success: Boolean,
    val message: String,
    val project: ARGProject? = null,
    val content: String? = null
)

object ProjectManager {

    private const val PROJECTS_DIRECTORY = "arg_projects"
    private const val MAX_FILE_SIZE = 5L * 1024L * 1024L

    private fun getRoot(context: Context): File {
        return File(context.filesDir, PROJECTS_DIRECTORY)
            .apply { mkdirs() }
            .canonicalFile
    }

    private fun safeFile(
        context: Context,
        projectId: String,
        relativePath: String = ""
    ): File {
        require(
            projectId.matches(Regex("[a-zA-Z0-9_-]{1,64}"))
        ) {
            "ID de proyecto inválido."
        }

        val root = getRoot(context)
        val project = File(root, projectId).canonicalFile

        require(project.path.startsWith(root.path + File.separator)) {
            "Ruta de proyecto no permitida."
        }

        val target = File(project, relativePath).canonicalFile

        require(
            target.path == project.path ||
                target.path.startsWith(project.path + File.separator)
        ) {
            "Ruta fuera del proyecto."
        }

        return target
    }

    private fun countFiles(directory: File): Int {
        return directory.walkTopDown()
            .filter { it.isFile }
            .count()
    }

    fun createProject(
        context: Context,
        name: String,
        description: String = "",
        language: String = "Kotlin"
    ): ARGProjectResult {

        return try {
            val cleanName = name.trim()

            if (cleanName.isBlank()) {
                return ARGProjectResult(
                    false,
                    "El nombre del proyecto está vacío."
                )
            }

            if (cleanName.length > 80) {
                return ARGProjectResult(
                    false,
                    "El nombre supera los 80 caracteres."
                )
            }

            val id = "project_${System.currentTimeMillis()}"

            val directory = safeFile(context, id)

            if (!directory.mkdirs()) {
                return ARGProjectResult(
                    false,
                    "No se pudo crear el proyecto."
                )
            }

            val now = System.currentTimeMillis()

            File(directory, "project.info").writeText(
                """
                name=$cleanName
                description=${description.replace("\n", " ")}
                language=$language
                createdAt=$now
                updatedAt=$now
                """.trimIndent()
            )

            ARGProjectResult(
                true,
                "Proyecto creado correctamente.",
                getProject(context, id)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al crear el proyecto."
            )
        }
    }

    fun getProject(
        context: Context,
        projectId: String
    ): ARGProject? {

        return try {
            val directory = safeFile(context, projectId)
            val info = File(directory, "project.info")

            if (!info.exists()) return null

            val values = info.readLines()
                .mapNotNull {
                    val index = it.indexOf('=')
                    if (index < 0) null
                    else it.substring(0, index) to
                        it.substring(index + 1)
                }
                .toMap()

            ARGProject(
                id = projectId,
                name = values["name"] ?: projectId,
                description = values["description"] ?: "",
                language = values["language"] ?: "Desconocido",
                path = directory.absolutePath,
                createdAt = values["createdAt"]?.toLongOrNull() ?: 0L,
                updatedAt = values["updatedAt"]?.toLongOrNull() ?: 0L,
                fileCount = countFiles(directory) - 1
            )

        } catch (_: Exception) {
            null
        }
    }

    fun listProjects(context: Context): List<ARGProject> {
        val root = getRoot(context)

        return root.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { getProject(context, it.name) }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
    }

    fun createFile(
        context: Context,
        projectId: String,
        relativePath: String,
        content: String = ""
    ): ARGProjectResult {

        return try {
            require(relativePath.isNotBlank()) {
                "El nombre del archivo está vacío."
            }

            require(content.toByteArray().size <= MAX_FILE_SIZE) {
                "El archivo supera el límite de 5 MB."
            }

            val project = safeFile(context, projectId)

            require(project.exists()) {
                "El proyecto no existe."
            }

            val file = safeFile(context, projectId, relativePath)

            require(file != project) {
                "La ruta debe apuntar a un archivo."
            }

            file.parentFile?.mkdirs()

            if (file.exists()) {
                return ARGProjectResult(
                    false,
                    "El archivo ya existe."
                )
            }

            file.writeText(content, Charsets.UTF_8)

            updateTimestamp(context, projectId)

            ARGProjectResult(
                true,
                "Archivo creado correctamente.",
                getProject(context, projectId)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al crear el archivo."
            )
        }
    }

    fun readFile(
        context: Context,
        projectId: String,
        relativePath: String
    ): ARGProjectResult {

        return try {
            val file = safeFile(
                context,
                projectId,
                relativePath
            )

            require(file.exists() && file.isFile) {
                "El archivo no existe."
            }

            require(file.length() <= MAX_FILE_SIZE) {
                "El archivo supera el límite de 5 MB."
            }

            ARGProjectResult(
                true,
                "Archivo leído correctamente.",
                getProject(context, projectId),
                file.readText(Charsets.UTF_8)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al leer el archivo."
            )
        }
    }

    fun writeFile(
        context: Context,
        projectId: String,
        relativePath: String,
        content: String
    ): ARGProjectResult {

        return try {
            require(content.toByteArray().size <= MAX_FILE_SIZE) {
                "El archivo supera el límite de 5 MB."
            }

            val file = safeFile(
                context,
                projectId,
                relativePath
            )

            require(file != safeFile(context, projectId)) {
                "Ruta de archivo inválida."
            }

            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)

            updateTimestamp(context, projectId)

            ARGProjectResult(
                true,
                "Archivo actualizado correctamente.",
                getProject(context, projectId)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al escribir el archivo."
            )
        }
    }

    fun listFiles(
        context: Context,
        projectId: String
    ): List<ARGProjectFile> {

        return try {
            val directory = safeFile(context, projectId)

            if (!directory.exists()) return emptyList()

            directory.walkTopDown()
                .filter { it.isFile && it.name != "project.info" }
                .map {
                    ARGProjectFile(
                        name = it.name,
                        path = it.relativeTo(directory).path,
                        extension = it.extension.lowercase(),
                        sizeBytes = it.length(),
                        lastModified = it.lastModified()
                    )
                }
                .toList()

        } catch (_: Exception) {
            emptyList()
        }
    }

    fun deleteFile(
        context: Context,
        projectId: String,
        relativePath: String
    ): ARGProjectResult {

        return try {
            val file = safeFile(
                context,
                projectId,
                relativePath
            )

            require(file.isFile && file.name != "project.info") {
                "Archivo no válido."
            }

            if (!file.delete()) {
                throw IOException("No se pudo eliminar el archivo.")
            }

            updateTimestamp(context, projectId)

            ARGProjectResult(
                true,
                "Archivo eliminado correctamente.",
                getProject(context, projectId)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al eliminar."
            )
        }
    }

    fun deleteProject(
        context: Context,
        projectId: String
    ): Boolean {

        return try {
            val directory = safeFile(context, projectId)

            directory.exists() &&
                directory.isDirectory &&
                directory.deleteRecursively()

        } catch (_: Exception) {
            false
        }
    }

    fun exportProject(
        context: Context,
        projectId: String,
        destination: File
    ): ARGProjectResult {

        return try {
            val source = safeFile(context, projectId)

            require(source.exists()) {
                "El proyecto no existe."
            }

            require(
                !destination.canonicalPath.startsWith(
                    source.canonicalPath + File.separator
                )
            ) {
                "El destino no puede estar dentro del proyecto."
            }

            if (destination.exists()) {
                return ARGProjectResult(
                    false,
                    "El destino ya existe."
                )
            }

            destination.parentFile?.mkdirs()
            source.copyRecursively(destination)

            ARGProjectResult(
                true,
                "Proyecto exportado correctamente.",
                getProject(context, projectId)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                false,
                e.message ?: "Error al exportar."
            )
        }
    }

    private fun updateTimestamp(
        context: Context,
        projectId: String
    ) {
        val info = safeFile(
            context,
            projectId,
            "project.info"
        )

        if (!info.exists()) return

        val updated = info.readLines()
            .filterNot { it.startsWith("updatedAt=") }

        info.writeText(
            (updated + "updatedAt=${System.currentTimeMillis()}")
                .joinToString("\n")
        )
    }

    fun getProjectCount(context: Context): Int {
        return listProjects(context).size
    }
}
