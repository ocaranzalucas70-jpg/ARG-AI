
package com.argai.app

import android.content.Context
import java.net.URI

data class ARGRepositoryValidationIssue(
    val repositoryId: String,
    val repositoryName: String,
    val severity: String,
    val title: String,
    val description: String
)

data class ARGRepositoryValidationResult(
    val success: Boolean,
    val message: String,
    val totalRepositories: Int = 0,
    val validRepositories: Int = 0,
    val issues: List<ARGRepositoryValidationIssue> = emptyList()
) {
    val hasErrors: Boolean
        get() = issues.any { it.severity == "ERROR" }

    val hasWarnings: Boolean
        get() = issues.any { it.severity == "WARNING" }
}

object ProjectDependencyRepositoryValidator {

    private val allowedTypes = setOf(
        "maven",
        "mavenLocal",
        "google",
        "mavenCentral",
        "gradlePluginPortal",
        "custom"
    )

    private val suspiciousDomains = setOf(
        "example.com",
        "example.org",
        "localhost",
        "127.0.0.1"
    )

    private fun issue(
        repository: ARGDependencyRepository,
        severity: String,
        title: String,
        description: String
    ) = ARGRepositoryValidationIssue(
        repositoryId = repository.id,
        repositoryName = repository.name,
        severity = severity,
        title = title,
        description = description
    )

    private fun validateUrl(
        repository: ARGDependencyRepository,
        issues: MutableList<ARGRepositoryValidationIssue>
    ): Boolean {
        val uri = try {
            URI(repository.url.trim())
        } catch (_: Exception) {
            issues.add(
                issue(
                    repository,
                    "ERROR",
                    "URL inválida",
                    "La dirección del repositorio no tiene un formato válido."
                )
            )
            return false
        }

        if (!uri.scheme.equals("https", true)) {
            issues.add(
                issue(
                    repository,
                    "ERROR",
                    "Conexión no segura",
                    "El repositorio debe utilizar HTTPS."
                )
            )
            return false
        }

        if (uri.host.isNullOrBlank()) {
            issues.add(
                issue(
                    repository,
                    "ERROR",
                    "Dominio ausente",
                    "La URL no contiene un dominio válido."
                )
            )
            return false
        }

        if (uri.userInfo != null) {
            issues.add(
                issue(
                    repository,
                    "ERROR",
                    "Credenciales en URL",
                    "No se deben incluir usuarios o contraseñas en la URL."
                )
            )
            return false
        }

        if (uri.fragment != null) {
            issues.add(
                issue(
                    repository,
                    "WARNING",
                    "Fragmento en URL",
                    "La dirección contiene un fragmento que normalmente no es necesario."
                )
            )
        }

        val domain = uri.host.lowercase()

        if (
            domain in suspiciousDomains ||
            domain.endsWith(".local") ||
            domain.endsWith(".internal")
        ) {
            issues.add(
                issue(
                    repository,
                    "WARNING",
                    "Dominio local o de prueba",
                    "El dominio parece ser local o de pruebas y podría no funcionar en producción."
                )
            )
        }

        if (domain.contains("pastebin") ||
            domain.contains("raw.githubusercontent.com")
        ) {
            issues.add(
                issue(
                    repository,
                    "WARNING",
                    "Origen que requiere revisión",
                    "Verificá que el servidor sea realmente un repositorio Maven."
                )
            )
        }

        return true
    }

    fun validate(
        context: Context,
        projectId: String
    ): ARGRepositoryValidationResult {
        val repositoryResult =
            ProjectDependencyRepositoryManager.getRepositories(
                context,
                projectId
            )

        if (!repositoryResult.success) {
            return ARGRepositoryValidationResult(
                success = false,
                message = repositoryResult.message
            )
        }

        return validateRepositories(repositoryResult.repositories)
    }

    fun validateRepositories(
        repositories: List<ARGDependencyRepository>
    ): ARGRepositoryValidationResult {
        val issues = mutableListOf<ARGRepositoryValidationIssue>()

        var validCount = 0

        repositories.forEach { repository ->

            var valid = true

            if (repository.name.isBlank()) {
                issues.add(
                    issue(
                        repository,
                        "ERROR",
                        "Nombre vacío",
                        "El repositorio debe tener un nombre."
                    )
                )
                valid = false
            }

            if (repository.type !in allowedTypes) {
                issues.add(
                    issue(
                        repository,
                        "ERROR",
                        "Tipo desconocido",
                        "El tipo de repositorio no está admitido por ARG AI."
                    )
                )
                valid = false
            }

            if (!validateUrl(repository, issues)) {
                valid = false
            }

            if (valid) validCount++
        }

        repositories
            .groupBy { it.url.trim().trimEnd('/').lowercase() }
            .filterValues { it.size > 1 }
            .values
            .forEach { duplicates ->
                duplicates.forEach { repository ->
                    issues.add(
                        issue(
                            repository,
                            "WARNING",
                            "Repositorio duplicado",
                            "La misma dirección aparece más de una vez."
                        )
                    )
                }
            }

        val errors = issues.count { it.severity == "ERROR" }
        val warnings = issues.count { it.severity == "WARNING" }

        return ARGRepositoryValidationResult(
            success = true,
            message = when {
                errors > 0 ->
                    "Se encontraron $errors errores y $warnings advertencias."

                warnings > 0 ->
                    "Repositorios revisados con $warnings advertencias."

                else ->
                    "Todos los repositorios superaron las verificaciones básicas."
            },
            totalRepositories = repositories.size,
            validRepositories = validCount,
            issues = issues
        )
    }

    fun generateReport(
        result: ARGRepositoryValidationResult
    ): String {
        return buildString {
            appendLine("INFORME DE VALIDACIÓN DE REPOSITORIOS")
            appendLine("====================================")
            appendLine("Total: ${result.totalRepositories}")
            appendLine("Válidos: ${result.validRepositories}")
            appendLine("Errores: ${result.issues.count { it.severity == "ERROR" }}")
            appendLine("Advertencias: ${result.issues.count { it.severity == "WARNING" }}")
            appendLine()

            if (result.issues.isEmpty()) {
                appendLine("No se detectaron problemas.")
            } else {
                result.issues.forEachIndexed { index, issue ->
                    appendLine("${index + 1}. [${issue.severity}] ${issue.title}")
                    appendLine("   Repositorio: ${issue.repositoryName}")
                    appendLine("   ${issue.description}")
                    appendLine()
                }
            }

            appendLine("Resultado: ${result.message}")
        }
    }

    fun getCriticalIssues(
        result: ARGRepositoryValidationResult
    ): List<ARGRepositoryValidationIssue> {
        return result.issues.filter {
            it.severity == "ERROR"
        }
    }

    fun hasCriticalIssues(
        result: ARGRepositoryValidationResult
    ): Boolean {
        return getCriticalIssues(result).isNotEmpty()
    }
}
