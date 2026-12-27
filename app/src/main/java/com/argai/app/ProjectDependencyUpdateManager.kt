
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ARGDependencyUpdate(
    val id: String,
    val dependencyName: String,
    val currentVersion: String,
    val newVersion: String,
    val sourceFile: String,
    val status: String,
    val createdAt: Long
)

data class ARGDependencyUpdateResult(
    val success: Boolean,
    val message: String,
    val update: ARGDependencyUpdate? = null,
    val updates: List<ARGDependencyUpdate> = emptyList()
)

object ProjectDependencyUpdateManager {

    private const val PREFS_NAME = "arg_dependency_updates"
    private const val MAX_UPDATES = 300
    private const val MAX_FILE_SIZE = 2 * 1024 * 1024

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private fun historyKey(projectId: String) =
        "updates_$projectId"

    private fun readHistory(
        context: Context,
        projectId: String
    ): MutableList<ARGDependencyUpdate> {

        val raw = preferences(context)
            .getString(historyKey(projectId), "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<ARGDependencyUpdate>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                result.add(
                    ARGDependencyUpdate(
                        id = item.optString("id"),
                        dependencyName = item.optString("dependencyName"),
                        currentVersion = item.optString("currentVersion"),
                        newVersion = item.optString("newVersion"),
                        sourceFile = item.optString("sourceFile"),
                        status = item.optString("status"),
                        createdAt = item.optLong("createdAt")
                    )
                )
            }

            result
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun saveHistory(
        context: Context,
        projectId: String,
        updates: List<ARGDependencyUpdate>
    ): Boolean {

        return try {
            val array = JSONArray()

            updates.takeLast(MAX_UPDATES).forEach { update ->
                array.put(
                    JSONObject().apply {
                        put("id", update.id)
                        put("dependencyName", update.dependencyName)
                        put("currentVersion", update.currentVersion)
                        put("newVersion", update.newVersion)
                        put("sourceFile", update.sourceFile)
                        put("status", update.status)
                        put("createdAt", update.createdAt)
                    }
                )
            }

            preferences(context)
                .edit()
                .putString(historyKey(projectId), array.toString())
                .commit()

        } catch (_: Exception) {
            false
        }
    }

    /**
     * Prepara una actualización sin modificar archivos.
     */
    fun prepareUpdate(
        context: Context,
        projectId: String,
        dependencyName: String,
        newVersion: String
    ): ARGDependencyUpdateResult {

        if (dependencyName.isBlank() || newVersion.isBlank()) {
            return ARGDependencyUpdateResult(
                false,
                "El nombre y la versión son obligatorios."
            )
        }

        if (!newVersion.matches(
                Regex("""[A-Za-z0-9_.+*-]+""")
            )
        ) {
            return ARGDependencyUpdateResult(
                false,
                "El formato de la versión no es válido."
            )
        }

        val dependencyResult =
            ProjectDependencyManager.getDependencies(context, projectId)

        if (!dependencyResult.success) {
            return ARGDependencyUpdateResult(
                false,
                dependencyResult.message
            )
        }

        val dependency = dependencyResult.dependencies.firstOrNull {
            it.name.equals(dependencyName, true) ||
            it.name.endsWith(":$dependencyName", true)
        } ?: return ARGDependencyUpdateResult(
            false,
            "No se encontró la dependencia solicitada."
        )

        val existing = readHistory(context, projectId).firstOrNull {
            it.dependencyName.equals(dependency.name, true) &&
            it.sourceFile == dependency.sourceFile &&
            it.status == "PENDIENTE"
        }

        if (existing != null) {
            return ARGDependencyUpdateResult(
                false,
                "Ya existe una actualización pendiente para esta dependencia.",
                update = existing
            )
        }

        val update = ARGDependencyUpdate(
            id = "dep_${System.currentTimeMillis()}",
            dependencyName = dependency.name,
            currentVersion = dependency.version,
            newVersion = newVersion,
            sourceFile = dependency.sourceFile,
            status = "PENDIENTE",
            createdAt = System.currentTimeMillis()
        )

        val history = readHistory(context, projectId)
        history.add(update)

        if (!saveHistory(context, projectId, history)) {
            return ARGDependencyUpdateResult(
                false,
                "No se pudo guardar la actualización propuesta."
            )
        }

        return ARGDependencyUpdateResult(
            true,
            "Actualización preparada. Todavía no se modificó ningún archivo.",
            update = update
        )
    }

    /**
     * Obtiene las actualizaciones pendientes.
     */
    fun getPendingUpdates(
        context: Context,
        projectId: String
    ): List<ARGDependencyUpdate> {

        return readHistory(context, projectId)
            .filter { it.status == "PENDIENTE" }
    }

    /**
     * Obtiene el historial de actualizaciones.
     */
    fun getUpdateHistory(
        context: Context,
        projectId: String
    ): List<ARGDependencyUpdate> {
        return readHistory(context, projectId)
            .sortedByDescending { it.createdAt }
    }

    /**
     * Cancela una propuesta pendiente.
     */
    fun cancelUpdate(
        context: Context,
        projectId: String,
        updateId: String
    ): ARGDependencyUpdateResult {

        val history = readHistory(context, projectId)

        val index = history.indexOfFirst {
            it.id == updateId && it.status == "PENDIENTE"
        }

        if (index == -1) {
            return ARGDependencyUpdateResult(
                false,
                "No se encontró una actualización pendiente."
            )
        }

        val updated = history[index].copy(
            status = "CANCELADA"
        )

        history[index] = updated

        val saved = saveHistory(context, projectId, history)

        return ARGDependencyUpdateResult(
            saved,
            if (saved) "Actualización cancelada." else "No se pudo guardar el cambio.",
            update = updated
        )
    }

    /**
     * Aplica una actualización Gradle o NPM.
     *
     * Crea una copia de seguridad antes de escribir.
     * No descarga paquetes ni ejecuta el gestor de dependencias.
     */
    fun applyUpdate(
        context: Context,
        projectId: String,
        updateId: String
    ): ARGDependencyUpdateResult {

        val history = readHistory(context, projectId)

        val index = history.indexOfFirst {
            it.id == updateId && it.status == "PENDIENTE"
        }

        if (index == -1) {
            return ARGDependencyUpdateResult(
                false,
                "No se encontró una actualización pendiente."
            )
        }

        val update = history[index]

        val projectResult = ProjectManager.getProject(context, projectId)

        if (!projectResult.success || projectResult.project == null) {
            return ARGDependencyUpdateResult(
                false,
                "No se encontró el proyecto."
            )
        }

        val root = File(projectResult.project.path)
            .canonicalFile

        val target = File(root, update.sourceFile)
            .canonicalFile

        if (!target.toPath().startsWith(root.toPath()) ||
            !target.isFile
        ) {
            return ARGDependencyUpdateResult(
                false,
                "La ruta del archivo no es válida."
            )
        }

        if (target.length() > MAX_FILE_SIZE) {
            return ARGDependencyUpdateResult(
                false,
                "El archivo supera el tamaño permitido."
            )
        }

        return try {

            val original = target.readText()
            val updatedContent: String

            when {
                update.sourceFile.endsWith(".gradle") ||
                update.sourceFile.endsWith(".gradle.kts") -> {

                    val coordinate = update.dependencyName

                    val dependencyRegex = Regex(
                        """((?:implementation|api|compileOnly|runtimeOnly|testImplementation|androidTestImplementation)\s*\(?\s*["'])${Regex.escape(coordinate)}:([^"']+)(["'])"""
                    )

                    if (!dependencyRegex.containsMatchIn(original)) {
                        return ARGDependencyUpdateResult(
                            false,
                            "No se encontró la declaración Gradle exacta."
                        )
                    }

                    updatedContent = dependencyRegex.replace(original) { match ->
                        match.groupValues[1] +
                        coordinate + ":" + update.newVersion +
                        match.groupValues[3]
                    }
                }

                update.sourceFile == "package.json" -> {

                    val json = JSONObject(original)
                    val sections = listOf(
                        "dependencies",
                        "devDependencies",
                        "peerDependencies",
                        "optionalDependencies"
                    )

                    var found = false

                    sections.forEach { section ->
                        val dependencies = json.optJSONObject(section)
                            ?: return@forEach

                        if (dependencies.has(update.dependencyName)) {
                            dependencies.put(
                                update.dependencyName,
                                update.newVersion
                            )
                            found = true
                        }
                    }

                    if (!found) {
                        return ARGDependencyUpdateResult(
                            false,
                            "No se encontró la dependencia en package.json."
                        )
                    }

                    updatedContent = json.toString(2)
                }

                else -> {
                    return ARGDependencyUpdateResult(
                        false,
                        "Este formato todavía no admite actualizaciones automáticas."
                    )
                }
            }

            val backup = File(
                target.parentFile,
                "${target.name}.arg-backup-${update.id}"
            )

            target.copyTo(backup, overwrite = false)

            val temporary = File(
                target.parentFile,
                "${target.name}.arg-tmp-${update.id}"
            )

            temporary.writeText(updatedContent)

            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }

            val applied = update.copy(status = "APLICADA")
            history[index] = applied

            if (!saveHistory(context, projectId, history)) {
                return ARGDependencyUpdateResult(
                    false,
                    "El archivo fue actualizado, pero no se pudo guardar el historial. La copia de seguridad está disponible.",
                    update = applied
                )
            }

            ARGDependencyUpdateResult(
                true,
                "Dependencia actualizada. Copia de seguridad: ${backup.name}",
                update = applied
            )

        } catch (e: Exception) {
            ARGDependencyUpdateResult(
                false,
                "Error aplicando actualización: ${e.message}"
            )
        }
    }

    /**
     * Elimina propuestas ya finalizadas.
     */
    fun clearCompletedUpdates(
        context: Context,
        projectId: String
    ): Boolean {

        val history = readHistory(context, projectId)

        val pending = history.filter {
            it.status == "PENDIENTE"
        }

        return saveHistory(context, projectId, pending)
    }

    /**
     * Genera un informe de actualizaciones.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val history = getUpdateHistory(context, projectId)

        if (history.isEmpty()) {
            return "No hay actualizaciones registradas."
        }

        return buildString {
            appendLine("ARG AI - ACTUALIZACIONES")
            appendLine("--------------------------------")

            history.forEachIndexed { index, update ->
                appendLine("${index + 1}. ${update.dependencyName}")
                appendLine("Versión anterior: ${update.currentVersion}")
                appendLine("Versión propuesta: ${update.newVersion}")
                appendLine("Estado: ${update.status}")
                appendLine("Archivo: ${update.sourceFile}")
                appendLine()
            }
        }
    }
}
