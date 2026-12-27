
package com.argai.app

import android.content.Context
import java.io.File

data class ARGRepositoryIntegrationResult(
    val success: Boolean,
    val message: String,
    val modifiedFile: String? = null,
    val backupFile: String? = null,
    val repositoriesAdded: Int = 0
)

object ProjectDependencyRepositoryIntegrationManager {

    private const val START_MARKER =
        "// ARG_AI_REPOSITORIES_START"

    private const val END_MARKER =
        "// ARG_AI_REPOSITORIES_END"

    private fun getProjectRoot(
        context: Context,
        projectId: String
    ): File {
        val project = ProjectManager.getProject(context, projectId)

        require(project.success) {
            "No se encontró el proyecto."
        }

        return File(project.path).canonicalFile
    }

    private fun getSettingsFile(root: File): File? {
        val kotlinFile = File(root, "settings.gradle.kts")
        val groovyFile = File(root, "settings.gradle")

        return when {
            kotlinFile.isFile -> kotlinFile
            groovyFile.isFile -> groovyFile
            else -> null
        }
    }

    private fun escapeKotlin(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
            .replace("\n", "")
            .replace("\r", "")
    }

    private fun escapeGroovy(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "")
            .replace("\r", "")
    }

    private fun generateKotlinBlock(
        repositories: List<ARGDependencyRepository>
    ): String {
        return buildString {
            appendLine(START_MARKER)
            appendLine("dependencyResolutionManagement {")
            appendLine("    repositories {")

            repositories.forEach { repository ->
                val name = escapeKotlin(repository.name)
                val url = escapeKotlin(repository.url)

                appendLine("        // $name (${repository.type})")
                appendLine("        maven {")
                appendLine("            name = \"$name\"")
                appendLine("            url = uri(\"$url\")")
                appendLine("        }")
            }

            appendLine("    }")
            appendLine("}")
            append(END_MARKER)
        }
    }

    private fun generateGroovyBlock(
        repositories: List<ARGDependencyRepository>
    ): String {
        return buildString {
            appendLine(START_MARKER)
            appendLine("dependencyResolutionManagement {")
            appendLine("    repositories {")

            repositories.forEach { repository ->
                val name = escapeGroovy(repository.name)
                val url = escapeGroovy(repository.url)

                appendLine("        // $name (${repository.type})")
                appendLine("        maven {")
                appendLine("            name = '$name'")
                appendLine("            url = uri('$url')")
                appendLine("        }")
            }

            appendLine("    }")
            appendLine("}")
            append(END_MARKER)
        }
    }

    private fun replaceManagedBlock(
        original: String,
        newBlock: String
    ): String {
        val start = original.indexOf(START_MARKER)
        val end = original.indexOf(END_MARKER)

        if (start >= 0 && end >= start) {
            val endPosition = end + END_MARKER.length

            return original.substring(0, start) +
                newBlock +
                original.substring(endPosition)
        }

        require(start < 0 && end < 0) {
            "Se encontraron marcadores de configuración incompletos."
        }

        return original.trimEnd() +
            "\n\n" +
            newBlock +
            "\n"
    }

    fun applyRepositories(
        context: Context,
        projectId: String
    ): ARGRepositoryIntegrationResult {
        return try {
            val root = getProjectRoot(context, projectId)
            val settingsFile = getSettingsFile(root)
                ?: return ARGRepositoryIntegrationResult(
                    false,
                    "No se encontró settings.gradle ni settings.gradle.kts."
                )

            val repositoryResult =
                ProjectDependencyRepositoryManager.getRepositories(
                    context,
                    projectId
                )

            if (!repositoryResult.success) {
                return ARGRepositoryIntegrationResult(
                    false,
                    repositoryResult.message
                )
            }

            val repositories = repositoryResult.repositories

            if (repositories.isEmpty()) {
                return ARGRepositoryIntegrationResult(
                    false,
                    "No hay repositorios personalizados para integrar."
                )
            }

            val original = settingsFile.readText(Charsets.UTF_8)

            val newBlock = if (
                settingsFile.name.endsWith(".kts")
            ) {
                generateKotlinBlock(repositories)
            } else {
                generateGroovyBlock(repositories)
            }

            val updated = replaceManagedBlock(
                original,
                newBlock
            )

            if (updated == original) {
                return ARGRepositoryIntegrationResult(
                    true,
                    "La configuración ya estaba actualizada.",
                    modifiedFile = settingsFile.name,
                    repositoriesAdded = repositories.size
                )
            }

            val backup = File(
                root,
                "${settingsFile.name}.arg-backup"
            )

            backup.writeText(
                original,
                Charsets.UTF_8
            )

            val temporary = File(
                root,
                "${settingsFile.name}.arg-tmp"
            )

            temporary.writeText(
                updated,
                Charsets.UTF_8
            )

            if (!temporary.renameTo(settingsFile)) {
                temporary.delete()

                return ARGRepositoryIntegrationResult(
                    false,
                    "No se pudo reemplazar el archivo de configuración.",
                    backupFile = backup.name
                )
            }

            ARGRepositoryIntegrationResult(
                true,
                "Repositorios integrados correctamente.",
                modifiedFile = settingsFile.name,
                backupFile = backup.name,
                repositoriesAdded = repositories.size
            )

        } catch (e: Exception) {
            ARGRepositoryIntegrationResult(
                false,
                e.message ?: "Error al integrar repositorios."
            )
        }
    }

    fun removeIntegration(
        context: Context,
        projectId: String
    ): ARGRepositoryIntegrationResult {
        return try {
            val root = getProjectRoot(context, projectId)
            val settingsFile = getSettingsFile(root)
                ?: return ARGRepositoryIntegrationResult(
                    false,
                    "No se encontró el archivo settings."
                )

            val original = settingsFile.readText(Charsets.UTF_8)

            val start = original.indexOf(START_MARKER)
            val end = original.indexOf(END_MARKER)

            if (start < 0 || end < start) {
                return ARGRepositoryIntegrationResult(
                    false,
                    "No existe una integración administrada por ARG AI."
                )
            }

            val backup = File(
                root,
                "${settingsFile.name}.arg-backup"
            )

            backup.writeText(original, Charsets.UTF_8)

            val updated =
                original.substring(0, start) +
                original.substring(end + END_MARKER.length)

            val temporary = File(
                root,
                "${settingsFile.name}.arg-tmp"
            )

            temporary.writeText(updated.trimEnd() + "\n")

            if (!temporary.renameTo(settingsFile)) {
                temporary.delete()

                return ARGRepositoryIntegrationResult(
                    false,
                    "No se pudo actualizar settings.",
                    backupFile = backup.name
                )
            }

            ARGRepositoryIntegrationResult(
                true,
                "Integración eliminada correctamente.",
                modifiedFile = settingsFile.name,
                backupFile = backup.name
            )

        } catch (e: Exception) {
            ARGRepositoryIntegrationResult(
                false,
                e.message ?: "Error al eliminar la integración."
            )
        }
    }

    fun restoreBackup(
        context: Context,
        projectId: String
    ): ARGRepositoryIntegrationResult {
        return try {
            val root = getProjectRoot(context, projectId)
            val settingsFile = getSettingsFile(root)
                ?: return ARGRepositoryIntegrationResult(
                    false,
                    "No se encontró el archivo settings."
                )

            val backup = File(
                root,
                "${settingsFile.name}.arg-backup"
            )

            if (!backup.isFile) {
                return ARGRepositoryIntegrationResult(
                    false,
                    "No existe una copia de seguridad."
                )
            }

            backup.copyTo(settingsFile, overwrite = true)

            ARGRepositoryIntegrationResult(
                true,
                "Configuración restaurada desde la copia de seguridad.",
                modifiedFile = settingsFile.name,
                backupFile = backup.name
            )

        } catch (e: Exception) {
            ARGRepositoryIntegrationResult(
                false,
                e.message ?: "No se pudo restaurar la copia."
            )
        }
    }

    fun isIntegrated(
        context: Context,
        projectId: String
    ): Boolean {
        return try {
            val root = getProjectRoot(context, projectId)
            val file = getSettingsFile(root) ?: return false

            val content = file.readText(Charsets.UTF_8)

            content.contains(START_MARKER) &&
                content.contains(END_MARKER)
        } catch (_: Exception) {
            false
        }
    }
}
