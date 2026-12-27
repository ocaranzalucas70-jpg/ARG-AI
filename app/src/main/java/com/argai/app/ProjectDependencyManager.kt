
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ARGDependency(
    val name: String,
    val version: String,
    val type: String,
    val configuration: String = "implementation",
    val sourceFile: String = ""
)

data class ARGDependencyResult(
    val success: Boolean,
    val message: String,
    val dependencies: List<ARGDependency> = emptyList(),
    val modifiedFile: String? = null
)

object ProjectDependencyManager {

    private const val MAX_FILE_SIZE = 2 * 1024 * 1024

    /**
     * Detecta el sistema de dependencias del proyecto.
     */
    fun detectDependencySystem(
        context: Context,
        projectId: String
    ): String {

        val result = ProjectManager.getProject(context, projectId)

        if (!result.success || result.project == null) {
            return "unknown"
        }

        val root = File(result.project.path)

        return when {
            File(root, "app/build.gradle.kts").exists() ||
            File(root, "app/build.gradle").exists() ||
            File(root, "build.gradle.kts").exists() ||
            File(root, "build.gradle").exists() -> "gradle"

            File(root, "package.json").exists() -> "npm"

            File(root, "requirements.txt").exists() ||
            File(root, "pyproject.toml").exists() -> "pip"

            else -> "unknown"
        }
    }

    /**
     * Obtiene las dependencias del proyecto.
     */
    fun getDependencies(
        context: Context,
        projectId: String
    ): ARGDependencyResult {

        val result = ProjectManager.getProject(context, projectId)

        if (!result.success || result.project == null) {
            return ARGDependencyResult(
                false,
                "No se encontró el proyecto."
            )
        }

        val root = File(result.project.path)

        return when (detectDependencySystem(context, projectId)) {
            "gradle" -> readGradleDependencies(root)
            "npm" -> readNpmDependencies(root)
            "pip" -> readPythonDependencies(root)
            else -> ARGDependencyResult(
                false,
                "No se reconoció el sistema de dependencias."
            )
        }
    }

    private fun readGradleDependencies(root: File): ARGDependencyResult {

        val candidates = listOf(
            File(root, "app/build.gradle.kts"),
            File(root, "app/build.gradle"),
            File(root, "build.gradle.kts"),
            File(root, "build.gradle")
        )

        val file = candidates.firstOrNull {
            it.exists() && it.isFile
        } ?: return ARGDependencyResult(
            false,
            "No se encontró un archivo Gradle."
        )

        return try {
            if (file.length() > MAX_FILE_SIZE) {
                return ARGDependencyResult(
                    false,
                    "El archivo Gradle supera el tamaño permitido."
                )
            }

            val dependencies = mutableListOf<ARGDependency>()

            val regex = Regex(
                """(?:implementation|api|compileOnly|runtimeOnly|testImplementation|androidTestImplementation)\s*\(?\s*["']([^:"']+):([^:"']+):([^"']+)["']\s*\)?"""
            )

            file.readLines().forEach { line ->
                val match = regex.find(line) ?: return@forEach

                dependencies.add(
                    ARGDependency(
                        name = "${match.groupValues[1]}:${match.groupValues[2]}",
                        version = match.groupValues[3],
                        type = "Gradle",
                        configuration = line.trim().substringBefore("(")
                            .substringBefore(" "),
                        sourceFile = file.relativeTo(root).path
                    )
                )
            }

            ARGDependencyResult(
                true,
                "Dependencias Gradle detectadas.",
                dependencies
            )

        } catch (e: Exception) {
            ARGDependencyResult(
                false,
                "Error leyendo Gradle: ${e.message}"
            )
        }
    }

    private fun readNpmDependencies(root: File): ARGDependencyResult {

        val file = File(root, "package.json")

        if (!file.exists()) {
            return ARGDependencyResult(
                false,
                "No se encontró package.json."
            )
        }

        return try {
            if (file.length() > MAX_FILE_SIZE) {
                return ARGDependencyResult(
                    false,
                    "package.json supera el tamaño permitido."
                )
            }

            val json = JSONObject(file.readText())
            val dependencies = mutableListOf<ARGDependency>()

            val sections = listOf(
                "dependencies",
                "devDependencies",
                "peerDependencies",
                "optionalDependencies"
            )

            sections.forEach { section ->
                val objectJson = json.optJSONObject(section) ?: return@forEach

                val keys = objectJson.keys()

                while (keys.hasNext()) {
                    val name = keys.next()

                    dependencies.add(
                        ARGDependency(
                            name = name,
                            version = objectJson.optString(name),
                            type = "NPM",
                            configuration = section,
                            sourceFile = "package.json"
                        )
                    )
                }
            }

            ARGDependencyResult(
                true,
                "Dependencias NPM detectadas.",
                dependencies
            )

        } catch (e: Exception) {
            ARGDependencyResult(
                false,
                "Error leyendo package.json: ${e.message}"
            )
        }
    }

    private fun readPythonDependencies(root: File): ARGDependencyResult {

        val dependencies = mutableListOf<ARGDependency>()

        val requirements = File(root, "requirements.txt")

        if (requirements.exists()) {
            if (requirements.length() > MAX_FILE_SIZE) {
                return ARGDependencyResult(
                    false,
                    "requirements.txt supera el tamaño permitido."
                )
            }

            requirements.readLines().forEach { line ->
                val value = line.trim()

                if (value.isBlank() ||
                    value.startsWith("#") ||
                    value.startsWith("-")
                ) {
                    return@forEach
                }

                val parts = value.split(
                    Regex("""==|>=|<=|~=|!=|>|<"""),
                    limit = 2
                )

                dependencies.add(
                    ARGDependency(
                        name = parts[0].trim(),
                        version = parts.getOrNull(1)?.trim() ?: "Sin fijar",
                        type = "Python",
                        configuration = "requirements",
                        sourceFile = "requirements.txt"
                    )
                )
            }
        }

        return ARGDependencyResult(
            true,
            "Dependencias Python detectadas.",
            dependencies
        )
    }

    /**
     * Agrega una dependencia Gradle.
     *
     * No descarga paquetes ni ejecuta Gradle.
     */
    fun addGradleDependency(
        context: Context,
        projectId: String,
        dependency: String,
        configuration: String = "implementation"
    ): ARGDependencyResult {

        val allowedConfigurations = setOf(
            "implementation",
            "api",
            "compileOnly",
            "runtimeOnly",
            "testImplementation",
            "androidTestImplementation"
        )

        if (configuration !in allowedConfigurations) {
            return ARGDependencyResult(
                false,
                "Configuración Gradle no permitida."
            )
        }

        if (!dependency.matches(
                Regex("""[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[A-Za-z0-9_.+-]+""")
            )
        ) {
            return ARGDependencyResult(
                false,
                "Formato incorrecto. Usa grupo:artefacto:versión."
            )
        }

        val projectResult = ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return ARGDependencyResult(
                false,
                "No se encontró el proyecto."
            )
        }

        val root = File(projectResult.project.path)

        val candidates = listOf(
            File(root, "app/build.gradle.kts"),
            File(root, "app/build.gradle"),
            File(root, "build.gradle.kts"),
            File(root, "build.gradle")
        )

        val file = candidates.firstOrNull {
            it.exists() && it.isFile
        } ?: return ARGDependencyResult(
            false,
            "No se encontró un archivo Gradle."
        )

        return try {
            if (file.length() > MAX_FILE_SIZE) {
                return ARGDependencyResult(
                    false,
                    "El archivo Gradle supera el tamaño permitido."
                )
            }

            val original = file.readText()

            val isKotlinDsl = file.name.endsWith(".kts")

            val dependencyRegex = Regex(
                """(?:implementation|api|compileOnly|runtimeOnly|testImplementation|androidTestImplementation)\s*\(?\s*["']${Regex.escape(dependency)}["']"""
            )

            if (dependencyRegex.containsMatchIn(original)) {
                return ARGDependencyResult(
                    false,
                    "La dependencia ya existe."
                )
            }

            val blockRegex = Regex(
                """(?m)^dependencies\s*\{"""
            )

            val match = blockRegex.find(original)

            if (match == null) {
                return ARGDependencyResult(
                    false,
                    "No se encontró el bloque dependencies {}."
                )
            }

            val backup = File(
                file.parentFile,
                "${file.name}.arg-backup"
            )

            if (!backup.exists()) {
                file.copyTo(backup, overwrite = false)
            }

            val insertion = if (isKotlinDsl) {
                "\n    $configuration(\"$dependency\")\n"
            } else {
                "\n    $configuration '$dependency'\n"
            }

            val insertPosition = match.range.last + 1

            val updated = original.substring(0, insertPosition) +
                insertion +
                original.substring(insertPosition)

            val temporary = File(
                file.parentFile,
                "${file.name}.arg-tmp"
            )

            temporary.writeText(updated)

            if (!temporary.renameTo(file)) {
                temporary.copyTo(file, overwrite = true)
                temporary.delete()
            }

            ARGDependencyResult(
                true,
                "Dependencia agregada. Se creó una copia de seguridad.",
                modifiedFile = file.relativeTo(root).path
            )

        } catch (e: Exception) {
            ARGDependencyResult(
                false,
                "No se pudo modificar Gradle: ${e.message}"
            )
        }
    }

    /**
     * Genera un informe de dependencias.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val result = getDependencies(context, projectId)

        if (!result.success) {
            return result.message
        }

        return buildString {
            appendLine("ARG AI - DEPENDENCIAS")
            appendLine("-----------------------------")
            appendLine("Total: ${result.dependencies.size}")
            appendLine()

            result.dependencies.forEachIndexed { index, dependency ->
                appendLine("${index + 1}. ${dependency.name}")
                appendLine("Versión: ${dependency.version}")
                appendLine("Tipo: ${dependency.type}")
                appendLine("Configuración: ${dependency.configuration}")
                appendLine("Archivo: ${dependency.sourceFile}")
                appendLine()
            }
        }
    }

    /**
     * Comprueba si una dependencia está registrada.
     */
    fun containsDependency(
        context: Context,
        projectId: String,
        name: String
    ): Boolean {

        val result = getDependencies(context, projectId)

        if (!result.success) return false

        return result.dependencies.any {
            it.name.equals(name, ignoreCase = true) ||
            it.name.endsWith(":$name", ignoreCase = true)
        }
    }

    /**
     * Obtiene la cantidad de dependencias.
     */
    fun getDependencyCount(
        context: Context,
        projectId: String
    ): Int {
        val result = getDependencies(context, projectId)

        return if (result.success) {
            result.dependencies.size
        } else {
            0
        }
    }
}
