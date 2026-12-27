
package com.argai.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ARGBuildPlan(
    val projectId: String,
    val projectName: String,
    val projectType: String,
    val buildCommand: String,
    val workingDirectory: String,
    val outputPath: String?,
    val requiredFiles: List<String>,
    val warnings: List<String>
)

data class ARGBuildResult(
    val success: Boolean,
    val message: String,
    val plan: ARGBuildPlan? = null,
    val output: String? = null,
    val buildFile: String? = null
)

data class ARGBuildValidation(
    val valid: Boolean,
    val projectType: String,
    val detectedFiles: List<String>,
    val missingFiles: List<String>,
    val warnings: List<String>
)

object ProjectBuildManager {

    private const val MAX_PROJECT_FILES = 500

    /**
     * Analiza la estructura del proyecto.
     */
    fun validateProject(
        context: Context,
        projectId: String
    ): ARGBuildValidation {

        val projectResult = ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return ARGBuildValidation(
                valid = false,
                projectType = "Desconocido",
                detectedFiles = emptyList(),
                missingFiles = emptyList(),
                warnings = listOf("No se pudo encontrar el proyecto.")
            )
        }

        val project = projectResult.project
        val root = File(project.path)

        if (!root.exists() || !root.isDirectory) {
            return ARGBuildValidation(
                valid = false,
                projectType = "Desconocido",
                detectedFiles = emptyList(),
                missingFiles = emptyList(),
                warnings = listOf("La carpeta del proyecto no existe.")
            )
        }

        val detected = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val androidProject =
            File(root, "settings.gradle").exists() ||
            File(root, "settings.gradle.kts").exists()

        val pythonProject =
            File(root, "requirements.txt").exists() ||
            File(root, "pyproject.toml").exists() ||
            File(root, "setup.py").exists()

        val webProject =
            File(root, "index.html").exists() ||
            File(root, "package.json").exists()

        val projectType = when {
            androidProject -> "Android"
            pythonProject -> "Python"
            webProject -> "Web"
            else -> "General"
        }

        when (projectType) {

            "Android" -> {
                val settings = listOf(
                    "settings.gradle",
                    "settings.gradle.kts"
                ).any { File(root, it).exists() }

                val build = listOf(
                    "build.gradle",
                    "build.gradle.kts"
                ).any { File(root, it).exists() }

                val appBuild = listOf(
                    "app/build.gradle",
                    "app/build.gradle.kts"
                ).any { File(root, it).exists() }

                val manifest = File(
                    root,
                    "app/src/main/AndroidManifest.xml"
                ).exists()

                if (settings) detected.add("Configuración Gradle")
                if (build) detected.add("Build Gradle")
                if (appBuild) detected.add("Configuración del módulo app")
                if (manifest) detected.add("AndroidManifest.xml")

                if (!settings) missing.add("settings.gradle o settings.gradle.kts")
                if (!build) missing.add("build.gradle o build.gradle.kts")
                if (!appBuild) missing.add("app/build.gradle o app/build.gradle.kts")
                if (!manifest) missing.add("app/src/main/AndroidManifest.xml")

                if (!File(root, "gradlew").exists()) {
                    warnings.add("No se encontró gradlew en la raíz del proyecto.")
                }

                if (!File(root, "local.properties").exists()) {
                    warnings.add("No se encontró local.properties. Puede ser necesario configurar el Android SDK.")
                }
            }

            "Python" -> {
                listOf(
                    "requirements.txt",
                    "pyproject.toml",
                    "setup.py"
                ).forEach {
                    if (File(root, it).exists()) detected.add(it)
                }

                if (detected.isEmpty()) {
                    warnings.add("No se encontró un archivo de configuración Python reconocido.")
                }
            }

            "Web" -> {
                if (File(root, "index.html").exists()) {
                    detected.add("index.html")
                }

                if (File(root, "package.json").exists()) {
                    detected.add("package.json")
                }

                if (!File(root, "index.html").exists() &&
                    !File(root, "package.json").exists()
                ) {
                    warnings.add("No se encontró un punto de entrada web.")
                }
            }

            else -> {
                warnings.add("No se pudo identificar un sistema de compilación.")
            }
        }

        val fileCount = root.walkTopDown()
            .filter { it.isFile }
            .take(MAX_PROJECT_FILES + 1)
            .count()

        if (fileCount > MAX_PROJECT_FILES) {
            warnings.add("El proyecto supera el límite de análisis de $MAX_PROJECT_FILES archivos.")
        }

        return ARGBuildValidation(
            valid = missing.isEmpty() && projectType != "General",
            projectType = projectType,
            detectedFiles = detected,
            missingFiles = missing,
            warnings = warnings
        )
    }

    /**
     * Prepara un plan de compilación sin ejecutar comandos.
     */
    fun createBuildPlan(
        context: Context,
        projectId: String,
        buildType: String = "debug"
    ): ARGBuildResult {

        val projectResult = ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return ARGBuildResult(
                success = false,
                message = "No se pudo encontrar el proyecto."
            )
        }

        val project = projectResult.project
        val root = File(project.path)

        val validation = validateProject(context, projectId)

        if (!validation.valid) {
            return ARGBuildResult(
                success = false,
                message = "El proyecto no está preparado para compilarse.",
                output = (
                    validation.missingFiles +
                    validation.warnings
                ).joinToString("\n")
            )
        }

        val normalizedType = buildType.lowercase(Locale.ROOT)

        if (normalizedType !in listOf("debug", "release")) {
            return ARGBuildResult(
                success = false,
                message = "Tipo de compilación no válido. Usa debug o release."
            )
        }

        val command: String
        val outputPath: String?

        when (validation.projectType) {

            "Android" -> {
                command = if (normalizedType == "release") {
                    "./gradlew assembleRelease"
                } else {
                    "./gradlew assembleDebug"
                }

                outputPath = if (normalizedType == "release") {
                    "app/build/outputs/apk/release/"
                } else {
                    "app/build/outputs/apk/debug/"
                }
            }

            "Python" -> {
                command = "python -m compileall ."
                outputPath = null
            }

            "Web" -> {
                command = if (File(root, "package.json").exists()) {
                    "npm run build"
                } else {
                    "Validar archivos HTML"
                }

                outputPath = if (File(root, "package.json").exists()) {
                    "dist/"
                } else {
                    null
                }
            }

            else -> {
                return ARGBuildResult(
                    success = false,
                    message = "Tipo de proyecto no compatible."
                )
            }
        }

        val plan = ARGBuildPlan(
            projectId = projectId,
            projectName = project.name,
            projectType = validation.projectType,
            buildCommand = command,
            workingDirectory = root.absolutePath,
            outputPath = outputPath,
            requiredFiles = validation.detectedFiles,
            warnings = validation.warnings
        )

        return ARGBuildResult(
            success = true,
            message = "Plan de compilación preparado correctamente.",
            plan = plan
        )
    }

    /**
     * Devuelve la ruta esperada del APK.
     */
    fun getExpectedApkPath(
        context: Context,
        projectId: String,
        buildType: String = "debug"
    ): File? {

        val projectResult = ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return null
        }

        val type = if (buildType.equals("release", true)) {
            "release"
        } else {
            "debug"
        }

        val directory = File(
            projectResult.project.path,
            "app/build/outputs/apk/$type"
        )

        if (!directory.exists()) return null

        return directory.walkTopDown()
            .firstOrNull {
                it.isFile && it.extension.equals("apk", true)
            }
    }

    /**
     * Comprueba si ya existe un APK compilado.
     */
    fun hasCompiledApk(
        context: Context,
        projectId: String,
        buildType: String = "debug"
    ): Boolean {
        return getExpectedApkPath(
            context,
            projectId,
            buildType
        ) != null
    }

    /**
     * Genera un informe de validación.
     */
    fun generateBuildReport(
        context: Context,
        projectId: String
    ): String {

        val validation = validateProject(context, projectId)

        val date = SimpleDateFormat(
            "dd/MM/yyyy HH:mm",
            Locale.getDefault()
        ).format(Date())

        return buildString {
            appendLine("ARG AI - INFORME DE PROYECTO")
            appendLine("Fecha: $date")
            appendLine("--------------------------------")
            appendLine("Tipo: ${validation.projectType}")
            appendLine("Estado: ${if (validation.valid) "Preparado" else "Incompleto"}")
            appendLine()

            appendLine("ARCHIVOS DETECTADOS:")
            validation.detectedFiles.forEach {
                appendLine("- $it")
            }

            appendLine()
            appendLine("ARCHIVOS FALTANTES:")
            if (validation.missingFiles.isEmpty()) {
                appendLine("- Ninguno")
            } else {
                validation.missingFiles.forEach {
                    appendLine("- $it")
                }
            }

            appendLine()
            appendLine("ADVERTENCIAS:")
            if (validation.warnings.isEmpty()) {
                appendLine("- Ninguna")
            } else {
                validation.warnings.forEach {
                    appendLine("- $it")
                }
            }
        }
    }
}
