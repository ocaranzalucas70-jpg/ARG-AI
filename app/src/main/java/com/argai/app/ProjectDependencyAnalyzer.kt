
package com.argai.app

import android.content.Context

data class ARGDependencyIssue(
    val dependency: String,
    val severity: String,
    val category: String,
    val description: String,
    val recommendation: String
)

data class ARGDependencyAnalysisResult(
    val success: Boolean,
    val message: String,
    val totalDependencies: Int,
    val issueCount: Int,
    val issues: List<ARGDependencyIssue>
)

object ProjectDependencyAnalyzer {

    /**
     * Analiza las dependencias registradas en un proyecto.
     */
    fun analyze(
        context: Context,
        projectId: String
    ): ARGDependencyAnalysisResult {

        val dependencyResult =
            ProjectDependencyManager.getDependencies(context, projectId)

        if (!dependencyResult.success) {
            return ARGDependencyAnalysisResult(
                success = false,
                message = dependencyResult.message,
                totalDependencies = 0,
                issueCount = 0,
                issues = emptyList()
            )
        }

        val dependencies = dependencyResult.dependencies
        val issues = mutableListOf<ARGDependencyIssue>()

        // Detectar dependencias duplicadas.
        dependencies
            .groupBy { it.name.lowercase().trim() }
            .filterValues { it.size > 1 }
            .forEach { (name, entries) ->

                val versions = entries
                    .map { it.version }
                    .distinct()

                issues.add(
                    ARGDependencyIssue(
                        dependency = name,
                        severity = if (versions.size > 1) {
                            "ALTA"
                        } else {
                            "MEDIA"
                        },
                        category = "Duplicado",
                        description = if (versions.size > 1) {
                            "La dependencia aparece con distintas versiones: ${versions.joinToString()}."
                        } else {
                            "La dependencia está declarada más de una vez."
                        },
                        recommendation = "Revisar las declaraciones y conservar una configuración coherente."
                    )
                )
            }

        // Detectar versiones sin fijar.
        dependencies.forEach { dependency ->

            val version = dependency.version.trim()

            if (version.isBlank() ||
                version.equals("Sin fijar", true) ||
                version == "*" ||
                version.equals("latest", true)
            ) {
                issues.add(
                    ARGDependencyIssue(
                        dependency = dependency.name,
                        severity = "MEDIA",
                        category = "Versión no fijada",
                        description = "La dependencia no tiene una versión concreta.",
                        recommendation = "Definir una versión compatible y estable."
                    )
                )
            }

            // Detectar versiones dinámicas de Gradle.
            if (dependency.type.equals("Gradle", true) &&
                (
                    version.contains("+") ||
                    version.startsWith("latest.") ||
                    version.contains("SNAPSHOT", true)
                )
            ) {
                issues.add(
                    ARGDependencyIssue(
                        dependency = dependency.name,
                        severity = "MEDIA",
                        category = "Versión dinámica",
                        description = "Se detectó una versión dinámica o de desarrollo: $version.",
                        recommendation = "Considerar fijar una versión estable para reproducir compilaciones."
                    )
                )
            }
        }

        // Detectar declaraciones sospechosas.
        dependencies.forEach { dependency ->

            if (dependency.name.isBlank()) {
                issues.add(
                    ARGDependencyIssue(
                        dependency = "Desconocida",
                        severity = "ALTA",
                        category = "Declaración inválida",
                        description = "Se encontró una dependencia sin nombre.",
                        recommendation = "Revisar manualmente el archivo de dependencias."
                    )
                )
            }

            if (dependency.version.contains(" ")) {
                issues.add(
                    ARGDependencyIssue(
                        dependency = dependency.name,
                        severity = "MEDIA",
                        category = "Versión sospechosa",
                        description = "La versión contiene espacios.",
                        recommendation = "Verificar el formato de la versión declarada."
                    )
                )
            }
        }

        // Detectar posibles inconsistencias de configuración Gradle.
        dependencies
            .filter { it.type.equals("Gradle", true) }
            .groupBy { it.name.lowercase() }
            .forEach { (name, entries) ->

                val configurations = entries
                    .map { it.configuration }
                    .distinct()

                if (configurations.size > 1) {
                    issues.add(
                        ARGDependencyIssue(
                            dependency = name,
                            severity = "BAJA",
                            category = "Configuración múltiple",
                            description = "La misma dependencia utiliza varias configuraciones: ${configurations.joinToString()}.",
                            recommendation = "Comprobar si todas las configuraciones son necesarias."
                        )
                    )
                }
            }

        return ARGDependencyAnalysisResult(
            success = true,
            message = if (issues.isEmpty()) {
                "No se detectaron problemas en las dependencias analizadas."
            } else {
                "Análisis terminado. Se detectaron ${issues.size} posibles problemas."
            },
            totalDependencies = dependencies.size,
            issueCount = issues.size,
            issues = issues
        )
    }

    /**
     * Devuelve únicamente los problemas de prioridad alta.
     */
    fun getCriticalIssues(
        context: Context,
        projectId: String
    ): List<ARGDependencyIssue> {

        val result = analyze(context, projectId)

        if (!result.success) return emptyList()

        return result.issues.filter {
            it.severity == "ALTA"
        }
    }

    /**
     * Comprueba si hay problemas importantes.
     */
    fun hasCriticalIssues(
        context: Context,
        projectId: String
    ): Boolean {
        return getCriticalIssues(context, projectId).isNotEmpty()
    }

    /**
     * Genera un informe legible.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val result = analyze(context, projectId)

        if (!result.success) {
            return "No se pudo analizar el proyecto: ${result.message}"
        }

        return buildString {

            appendLine("ARG AI - ANÁLISIS DE DEPENDENCIAS")
            appendLine("----------------------------------------")
            appendLine("Dependencias: ${result.totalDependencies}")
            appendLine("Problemas: ${result.issueCount}")
            appendLine()

            if (result.issues.isEmpty()) {
                appendLine("No se detectaron problemas.")
            } else {

                result.issues.forEachIndexed { index, issue ->

                    appendLine("${index + 1}. ${issue.dependency}")
                    appendLine("Prioridad: ${issue.severity}")
                    appendLine("Categoría: ${issue.category}")
                    appendLine("Descripción: ${issue.description}")
                    appendLine("Recomendación: ${issue.recommendation}")
                    appendLine("----------------------------------------")
                }
            }

            appendLine()
            appendLine("IMPORTANTE:")
            appendLine("Este análisis es estático. No verifica la resolución real")
            appendLine("de paquetes ni garantiza compatibilidad de versiones.")
        }
    }
}
