
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ARGDependencyRepository(
    val id: String,
    val name: String,
    val url: String,
    val type: String,
    val addedAt: Long
)

data class ARGRepositoryResult(
    val success: Boolean,
    val message: String,
    val repository: ARGDependencyRepository? = null,
    val repositories: List<ARGDependencyRepository> = emptyList()
)

object ProjectDependencyRepositoryManager {

    private const val FILE_NAME = ".arg_dependency_repositories.json"

    private val allowedTypes = setOf(
        "maven",
        "mavenLocal",
        "google",
        "mavenCentral",
        "gradlePluginPortal",
        "custom"
    )

    private fun getRepositoryFile(
        context: Context,
        projectId: String
    ): File {
        val project = ProjectManager.getProject(context, projectId)

        require(project.success) {
            "No se encontró el proyecto."
        }

        val root = File(project.path).canonicalFile
        val file = File(root, FILE_NAME).canonicalFile

        require(file.parentFile == root) {
            "Ruta de almacenamiento inválida."
        }

        return file
    }

    private fun normalizeUrl(url: String): String {
        return url.trim().removeSuffix("/")
    }

    private fun isValidUrl(url: String): Boolean {
        return try {
            val parsed = java.net.URI(url)

            parsed.scheme == "https" &&
                !parsed.host.isNullOrBlank() &&
                parsed.userInfo == null
        } catch (_: Exception) {
            false
        }
    }

    private fun repositoryFromJson(
        json: JSONObject
    ): ARGDependencyRepository {
        return ARGDependencyRepository(
            id = json.getString("id"),
            name = json.getString("name"),
            url = json.getString("url"),
            type = json.getString("type"),
            addedAt = json.optLong("addedAt", 0L)
        )
    }

    private fun saveRepositories(
        file: File,
        repositories: List<ARGDependencyRepository>
    ) {
        val array = JSONArray()

        repositories.forEach { repository ->
            val json = JSONObject().apply {
                put("id", repository.id)
                put("name", repository.name)
                put("url", repository.url)
                put("type", repository.type)
                put("addedAt", repository.addedAt)
            }

            array.put(json)
        }

        val temporary = File(file.parentFile, "${file.name}.tmp")

        temporary.writeText(array.toString(2), Charsets.UTF_8)

        if (file.exists() && !file.delete()) {
            temporary.delete()
            throw IllegalStateException(
                "No se pudo actualizar el archivo de repositorios."
            )
        }

        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IllegalStateException(
                "No se pudo guardar la configuración."
            )
        }
    }

    fun getRepositories(
        context: Context,
        projectId: String
    ): ARGRepositoryResult {
        return try {
            val file = getRepositoryFile(context, projectId)

            if (!file.exists()) {
                return ARGRepositoryResult(
                    success = true,
                    message = "No hay repositorios personalizados.",
                    repositories = emptyList()
                )
            }

            val array = JSONArray(
                file.readText(Charsets.UTF_8)
            )

            val repositories = mutableListOf<ARGDependencyRepository>()

            for (i in 0 until array.length()) {
                repositories.add(
                    repositoryFromJson(array.getJSONObject(i))
                )
            }

            ARGRepositoryResult(
                success = true,
                message = "Repositorios cargados.",
                repositories = repositories
            )

        } catch (e: Exception) {
            ARGRepositoryResult(
                success = false,
                message = e.message ?: "Error al cargar repositorios."
            )
        }
    }

    fun addRepository(
        context: Context,
        projectId: String,
        name: String,
        url: String,
        type: String = "custom"
    ): ARGRepositoryResult {
        return try {
            val cleanName = name.trim()
            val cleanUrl = normalizeUrl(url)
            val cleanType = type.trim()

            if (cleanName.isBlank()) {
                return ARGRepositoryResult(
                    false,
                    "El nombre del repositorio está vacío."
                )
            }

            if (cleanType !in allowedTypes) {
                return ARGRepositoryResult(
                    false,
                    "Tipo de repositorio no permitido."
                )
            }

            if (!isValidUrl(cleanUrl)) {
                return ARGRepositoryResult(
                    false,
                    "La URL debe ser HTTPS y tener un dominio válido."
                )
            }

            val file = getRepositoryFile(context, projectId)
            val current = getRepositories(context, projectId)

            if (!current.success) {
                return current
            }

            if (current.repositories.any {
                    it.url.equals(cleanUrl, ignoreCase = true)
                }) {
                return ARGRepositoryResult(
                    false,
                    "Este repositorio ya está registrado."
                )
            }

            val repository = ARGDependencyRepository(
                id = java.util.UUID.randomUUID().toString(),
                name = cleanName,
                url = cleanUrl,
                type = cleanType,
                addedAt = System.currentTimeMillis()
            )

            val updated = current.repositories + repository

            saveRepositories(file, updated)

            ARGRepositoryResult(
                success = true,
                message = "Repositorio agregado correctamente.",
                repository = repository,
                repositories = updated
            )

        } catch (e: Exception) {
            ARGRepositoryResult(
                false,
                e.message ?: "No se pudo agregar el repositorio."
            )
        }
    }

    fun removeRepository(
        context: Context,
        projectId: String,
        repositoryId: String
    ): ARGRepositoryResult {
        return try {
            val file = getRepositoryFile(context, projectId)
            val current = getRepositories(context, projectId)

            if (!current.success) {
                return current
            }

            val updated = current.repositories.filterNot {
                it.id == repositoryId
            }

            if (updated.size == current.repositories.size) {
                return ARGRepositoryResult(
                    false,
                    "No se encontró el repositorio."
                )
            }

            saveRepositories(file, updated)

            ARGRepositoryResult(
                true,
                "Repositorio eliminado.",
                repositories = updated
            )

        } catch (e: Exception) {
            ARGRepositoryResult(
                false,
                e.message ?: "Error al eliminar el repositorio."
            )
        }
    }

    fun findRepository(
        context: Context,
        projectId: String,
        repositoryId: String
    ): ARGDependencyRepository? {
        return getRepositories(context, projectId)
            .repositories
            .firstOrNull { it.id == repositoryId }
    }

    fun repositoryExists(
        context: Context,
        projectId: String,
        url: String
    ): Boolean {
        val cleanUrl = normalizeUrl(url)

        return getRepositories(context, projectId)
            .repositories
            .any {
                it.url.equals(cleanUrl, ignoreCase = true)
            }
    }

    fun clearRepositories(
        context: Context,
        projectId: String
    ): ARGRepositoryResult {
        return try {
            val file = getRepositoryFile(context, projectId)

            if (file.exists() && !file.delete()) {
                return ARGRepositoryResult(
                    false,
                    "No se pudo eliminar la configuración."
                )
            }

            ARGRepositoryResult(
                true,
                "Todos los repositorios personalizados fueron eliminados."
            )

        } catch (e: Exception) {
            ARGRepositoryResult(
                false,
                e.message ?: "Error al limpiar repositorios."
            )
        }
    }

    fun generateReport(
        context: Context,
        projectId: String
    ): String {
        val result = getRepositories(context, projectId)

        if (!result.success) {
            return "Error: ${result.message}"
        }

        if (result.repositories.isEmpty()) {
            return "El proyecto no tiene repositorios personalizados."
        }

        return buildString {
            appendLine("REPOSITORIOS DEL PROYECTO")
            appendLine("=========================")
            appendLine("Total: ${result.repositories.size}")
            appendLine()

            result.repositories.forEachIndexed { index, repository ->
                appendLine("${index + 1}. ${repository.name}")
                appendLine("   Tipo: ${repository.type}")
                appendLine("   URL: ${repository.url}")
                appendLine("   ID: ${repository.id}")
                appendLine()
            }
        }
    }
}
