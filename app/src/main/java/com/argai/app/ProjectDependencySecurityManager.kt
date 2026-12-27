
package com.argai.app

import android.content.Context
import java.io.File

data class ARGDependencySecurityIssue(
    val id: String,
    val severity: String,
    val category: String,
    val file: String,
    val description: String,
    val recommendation: String
)

data class ARGDependencySecurityResult(
    val success: Boolean,
    val message: String,
    val filesScanned: Int,
    val issues: List<ARGDependencySecurityIssue>,
    val criticalCount: Int,
    val warningCount: Int
)

object ProjectDependencySecurityManager {

    private const val MAX_FILES = 500
    private const val MAX_FILE_SIZE = 2L * 1024L * 1024L

    private val inspectedFiles = setOf(
        "build.gradle",
        "build.gradle.kts",
        "settings.gradle",
        "settings.gradle.kts",
        "gradle.properties",
        "pom.xml",
        "package.json",
        "requirements.txt",
        "pyproject.toml",
        ".npmrc",
        ".pypirc",
        "local.properties"
    )

    private val secretPatterns = listOf(
        Regex("""(?i)(api[_-]?key|secret|access[_-]?token|password)\s*[:=]\s*["'][^"']{8,}["']"""),
        Regex("""(?i)(ghp_[A-Za-z0-9]{20,})"""),
        Regex("""(?i)(sk-[A-Za-z0-9_-]{20,})"""),
        Regex("""(?i)(AIza[0-9A-Za-z_-]{30,})""")
    )

    /**
     * Analiza los archivos de configuración de dependencias.
     */
    fun analyze(
        context: Context,
        projectId: String
    ): ARGDependencySecurityResult {

        val projectResult =
            ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return failure("No se encontró el proyecto.")
        }

        return try {

            val root = File(projectResult.project.path).canonicalFile

            if (!root.exists() || !root.isDirectory) {
                return failure("La carpeta del proyecto no existe.")
            }

            val issues = mutableListOf<ARGDependencySecurityIssue>()

            val files = root.walkTopDown()
                .onEnter { directory ->
                    directory.name !in setOf(
                        ".git",
                        "build",
                        ".gradle",
                        ".arg_versions",
                        ".arg_dependency_backups"
                    )
                }
                .filter { file ->
                    file.isFile &&
                    file.name in inspectedFiles
                }
                .take(MAX_FILES)
                .toList()

            files.forEach { file ->

                val canonical = file.canonicalFile

                if (!canonical.toPath().startsWith(root.toPath())) {
                    return@forEach
                }

                if (file.length() > MAX_FILE_SIZE) {
                    issues.add(
                        issue(
                            severity = "MEDIA",
                            category = "Archivo grande",
                            file = file.relativeTo(root).path,
                            description = "El archivo supera el tamaño máximo de análisis.",
                            recommendation = "Revisar manualmente el archivo."
                        )
                    )
                    return@forEach
                }

                val content = file.readText()
                val relativePath = file.relativeTo(root).path

                inspectSecrets(
                    content,
                    relativePath,
                    issues
                )

                inspectInsecureRepositories(
                    content,
                    relativePath,
                    issues
                )

                inspectDynamicVersions(
                    content,
                    relativePath,
                    issues
                )

                inspectDangerousConfiguration(
                    content,
                    relativePath,
                    issues
                )
            }

            val critical = issues.count {
                it.severity == "ALTA"
            }

            val warnings = issues.count {
                it.severity == "MEDIA" ||
                it.severity == "BAJA"
            }

            ARGDependencySecurityResult(
                success = true,
                message = if (issues.isEmpty()) {
                    "No se detectaron problemas en los archivos analizados."
                } else {
                    "Análisis terminado. Se encontraron ${issues.size} posibles problemas."
                },
                filesScanned = files.size,
                issues = issues,
                criticalCount = critical,
                warningCount = warnings
            )

        } catch (e: Exception) {
            failure("Error durante el análisis: ${e.message}")
        }
    }

    private fun inspectSecrets(
        content: String,
        file: String,
        issues: MutableList<ARGDependencySecurityIssue>
    ) {

        secretPatterns.forEachIndexed { index, pattern ->

            if (pattern.containsMatchIn(content)) {
                issues.add(
                    issue(
                        severity = "ALTA",
                        category = "Posible credencial expuesta",
                        file = file,
                        description = "Se encontró un patrón compatible con una clave, token o contraseña.",
                        recommendation = "No publiques credenciales. Trasládalas a almacenamiento seguro o variables de entorno y revoca las que se hayan expuesto."
                    )
                )
            }
        }
    }

    private fun inspectInsecureRepositories(
        content: String,
        file: String,
        issues: MutableList<ARGDependencySecurityIssue>
    ) {

        val httpRegex = Regex(
            """(?i)(?:url\s*=?\s*|maven\s*\(\s*["'])http://[^\s"' )]+"""
        )

        if (httpRegex.containsMatchIn(content)) {
            issues.add(
                issue(
                    severity = "ALTA",
                    category = "Repositorio HTTP",
                    file = file,
                    description = "Se encontró una dirección HTTP sin cifrado.",
                    recommendation = "Usar HTTPS y verificar que el repositorio sea confiable."
                )
            )
        }

        val insecureFlag = Regex(
            """(?i)allowInsecureProtocol\s*=\s*true"""
        )

        if (insecureFlag.containsMatchIn(content)) {
            issues.add(
                issue(
                    severity = "ALTA",
                    category = "Protocolo inseguro permitido",
                    file = file,
                    description = "Gradle permite descargar dependencias desde un repositorio sin HTTPS.",
                    recommendation = "Desactivar allowInsecureProtocol cuando sea posible."
                )
            )
        }
    }

    private fun inspectDynamicVersions(
        content: String,
        file: String,
        issues: MutableList<ARGDependencySecurityIssue>
    ) {

        val dynamicRegex = Regex(
            """(?i)(?:implementation|api|compileOnly|runtimeOnly|testImplementation)\s*\(?\s*["'][^"']+:[^"']+:(?:\+|latest\.[^"']+|\*|[^"']*SNAPSHOT)[^"']*["']"""
        )

        if (dynamicRegex.containsMatchIn(content)) {
            issues.add(
                issue(
                    severity = "MEDIA",
                    category = "Versión dinámica",
                    file = file,
                    description = "Se detectó una versión dinámica o de desarrollo.",
                    recommendation = "Fijar versiones concretas y revisar las actualizaciones antes de incorporarlas."
                )
            )
        }
    }

    private fun inspectDangerousConfiguration(
        content: String,
        file: String,
        issues: MutableList<ARGDependencySecurityIssue>
    ) {

        val patterns = listOf(
            Triple(
                Regex("""(?i)checkValidity\s*=\s*false"""),
                "Validación desactivada",
                "Revisar la configuración y mantener las verificaciones de seguridad."
            ),
            Triple(
                Regex("""(?i)disable\s*=\s*true"""),
                "Verificación desactivada",
                "Comprobar qué verificación se deshabilitó y por qué."
            ),
            Triple(
                Regex("""(?i)verify-signature\s*=\s*false"""),
                "Firma desactivada",
                "Mantener la verificación de firmas cuando el gestor la admita."
            ),
            Triple(
                Regex("""(?i)strict-ssl\s*=\s*false"""),
                "SSL estricto desactivado",
                "Volver a activar la validación SSL."
            )
        )

        patterns.forEach { (regex, category, recommendation) ->

            if (regex.containsMatchIn(content)) {
                issues.add(
                    issue(
                        severity = "MEDIA",
                        category = category,
                        file = file,
                        description = "Se encontró una configuración que puede reducir la seguridad.",
                        recommendation = recommendation
                    )
                )
            }
        }
    }

    private fun issue(
        severity: String,
        category: String,
        file: String,
        description: String,
        recommendation: String
    ) = ARGDependencySecurityIssue(
        id = "security_${System.currentTimeMillis()}_${category.hashCode()}",
        severity = severity,
        category = category,
        file = file,
        description = description,
        recommendation = recommendation
    )

    private fun failure(
        message: String
    ) = ARGDependencySecurityResult(
        success = false,
        message = message,
        filesScanned = 0,
        issues = emptyList(),
        criticalCount = 0,
        warningCount = 0
    )

    /**
     * Devuelve únicamente los problemas de prioridad alta.
     */
    fun getCriticalIssues(
        context: Context,
        projectId: String
    ): List<ARGDependencySecurityIssue> {

        return analyze(context, projectId)
            .issues
            .filter { it.severity == "ALTA" }
    }

    /**
     * Comprueba si el proyecto tiene alertas importantes.
     */
    fun hasCriticalIssues(
        context: Context,
        projectId: String
    ): Boolean {
        return getCriticalIssues(context, projectId).isNotEmpty()
    }

    /**
     * Genera un informe completo.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val result = analyze(context, projectId)

        if (!result.success) {
            return "No se pudo analizar la seguridad: ${result.message}"
        }

        return buildString {

            appendLine("ARG AI - INFORME DE SEGURIDAD")
            appendLine("----------------------------------")
            appendLine("Archivos analizados: ${result.filesScanned}")
            appendLine("Problemas: ${result.issues.size}")
            appendLine("Prioridad alta: ${result.criticalCount}")
            appendLine("Advertencias: ${result.warningCount}")
            appendLine()

            if (result.issues.isEmpty()) {
                appendLine("No se detectaron problemas.")
            } else {

                result.issues.forEachIndexed { index, item ->

                    appendLine("${index + 1}. ${item.category}")
                    appendLine("Prioridad: ${item.severity}")
                    appendLine("Archivo: ${item.file}")
                    appendLine("Descripción: ${item.description}")
                    appendLine("Recomendación: ${item.recommendation}")
                    appendLine("----------------------------------")
                }
            }

            appendLine()
            appendLine("NOTA:")
            appendLine("Este análisis es estático y no sustituye una auditoría")
            appendLine("de seguridad ni verifica la reputación de los paquetes.")
        }
    }
}
