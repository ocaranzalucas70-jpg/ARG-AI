
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ARGBuildHistoryEntry(
    val id: String,
    val projectId: String,
    val projectName: String,
    val buildType: String,
    val projectType: String,
    val success: Boolean,
    val message: String,
    val output: String,
    val buildFile: String?,
    val durationMillis: Long,
    val timestamp: Long
)

data class ARGBuildHistoryResult(
    val success: Boolean,
    val message: String,
    val entries: List<ARGBuildHistoryEntry> = emptyList()
)

object ProjectBuildHistoryManager {

    private const val PREFS_NAME = "arg_build_history"
    private const val KEY_HISTORY = "build_history"
    private const val MAX_ENTRIES = 200

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private fun readEntries(context: Context): MutableList<ARGBuildHistoryEntry> {
        val json = preferences(context)
            .getString(KEY_HISTORY, "[]") ?: "[]"

        val entries = mutableListOf<ARGBuildHistoryEntry>()

        return try {
            val array = JSONArray(json)

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                entries.add(
                    ARGBuildHistoryEntry(
                        id = item.optString("id"),
                        projectId = item.optString("projectId"),
                        projectName = item.optString("projectName"),
                        buildType = item.optString("buildType"),
                        projectType = item.optString("projectType"),
                        success = item.optBoolean("success"),
                        message = item.optString("message"),
                        output = item.optString("output"),
                        buildFile = item.optString("buildFile")
                            .takeIf { it.isNotBlank() && it != "null" },
                        durationMillis = item.optLong("durationMillis"),
                        timestamp = item.optLong("timestamp")
                    )
                )
            }

            entries
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun saveEntries(
        context: Context,
        entries: List<ARGBuildHistoryEntry>
    ): Boolean {
        return try {
            val array = JSONArray()

            entries.take(MAX_ENTRIES).forEach { entry ->
                val item = JSONObject().apply {
                    put("id", entry.id)
                    put("projectId", entry.projectId)
                    put("projectName", entry.projectName)
                    put("buildType", entry.buildType)
                    put("projectType", entry.projectType)
                    put("success", entry.success)
                    put("message", entry.message)
                    put("output", entry.output)
                    put("buildFile", entry.buildFile)
                    put("durationMillis", entry.durationMillis)
                    put("timestamp", entry.timestamp)
                }

                array.put(item)
            }

            preferences(context)
                .edit()
                .putString(KEY_HISTORY, array.toString())
                .commit()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Registra una compilación finalizada.
     */
    fun addEntry(
        context: Context,
        projectId: String,
        projectName: String,
        buildType: String,
        projectType: String,
        success: Boolean,
        message: String,
        output: String = "",
        buildFile: String? = null,
        durationMillis: Long = 0L
    ): ARGBuildHistoryResult {

        if (projectId.isBlank()) {
            return ARGBuildHistoryResult(
                false,
                "El ID del proyecto está vacío."
            )
        }

        val entry = ARGBuildHistoryEntry(
            id = "build_${System.currentTimeMillis()}",
            projectId = projectId,
            projectName = projectName,
            buildType = buildType,
            projectType = projectType,
            success = success,
            message = message,
            output = output.take(30000),
            buildFile = buildFile,
            durationMillis = durationMillis.coerceAtLeast(0L),
            timestamp = System.currentTimeMillis()
        )

        val entries = readEntries(context)

        entries.add(0, entry)

        val saved = saveEntries(context, entries)

        return ARGBuildHistoryResult(
            success = saved,
            message = if (saved) {
                "Compilación registrada en el historial."
            } else {
                "No se pudo guardar el historial."
            },
            entries = if (saved) {
                entries.take(MAX_ENTRIES)
            } else {
                emptyList()
            }
        )
    }

    /**
     * Obtiene todo el historial.
     */
    fun getHistory(context: Context): List<ARGBuildHistoryEntry> {
        return readEntries(context)
            .sortedByDescending { it.timestamp }
    }

    /**
     * Obtiene el historial de un proyecto.
     */
    fun getProjectHistory(
        context: Context,
        projectId: String
    ): List<ARGBuildHistoryEntry> {
        return getHistory(context)
            .filter { it.projectId == projectId }
    }

    /**
     * Obtiene la última compilación.
     */
    fun getLastBuild(
        context: Context,
        projectId: String
    ): ARGBuildHistoryEntry? {
        return getProjectHistory(context, projectId)
            .firstOrNull()
    }

    /**
     * Obtiene la última compilación exitosa.
     */
    fun getLastSuccessfulBuild(
        context: Context,
        projectId: String
    ): ARGBuildHistoryEntry? {
        return getProjectHistory(context, projectId)
            .firstOrNull { it.success }
    }

    /**
     * Elimina una entrada por ID.
     */
    fun deleteEntry(
        context: Context,
        entryId: String
    ): Boolean {
        val entries = readEntries(context)
        val removed = entries.removeAll { it.id == entryId }

        return removed && saveEntries(context, entries)
    }

    /**
     * Elimina el historial de un proyecto.
     */
    fun clearProjectHistory(
        context: Context,
        projectId: String
    ): Boolean {
        val entries = readEntries(context)
        val removed = entries.removeAll {
            it.projectId == projectId
        }

        return !removed || saveEntries(context, entries)
    }

    /**
     * Elimina todo el historial.
     */
    fun clearAllHistory(context: Context): Boolean {
        return preferences(context)
            .edit()
            .remove(KEY_HISTORY)
            .commit()
    }

    /**
     * Cuenta las compilaciones de un proyecto.
     */
    fun getBuildCount(
        context: Context,
        projectId: String
    ): Int {
        return getProjectHistory(context, projectId).size
    }

    /**
     * Cuenta las compilaciones exitosas.
     */
    fun getSuccessfulBuildCount(
        context: Context,
        projectId: String
    ): Int {
        return getProjectHistory(context, projectId)
            .count { it.success }
    }

    /**
     * Convierte una fecha a texto legible.
     */
    fun formatDate(timestamp: Long): String {
        return SimpleDateFormat(
            "dd/MM/yyyy HH:mm:ss",
            Locale.getDefault()
        ).format(Date(timestamp))
    }

    /**
     * Formatea la duración de una compilación.
     */
    fun formatDuration(durationMillis: Long): String {
        val seconds = durationMillis.coerceAtLeast(0L) / 1000
        val minutes = seconds / 60
        val remainingSeconds = seconds % 60

        return if (minutes > 0) {
            "${minutes}m ${remainingSeconds}s"
        } else {
            "${remainingSeconds}s"
        }
    }

    /**
     * Genera un informe del historial de un proyecto.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val entries = getProjectHistory(context, projectId)

        if (entries.isEmpty()) {
            return "Todavía no hay compilaciones registradas."
        }

        val successful = entries.count { it.success }
        val failed = entries.size - successful

        return buildString {
            appendLine("ARG AI - HISTORIAL DE COMPILACIONES")
            appendLine("-----------------------------------")
            appendLine("Proyecto: ${entries.first().projectName}")
            appendLine("Total: ${entries.size}")
            appendLine("Exitosas: $successful")
            appendLine("Fallidas: $failed")
            appendLine()

            entries.forEachIndexed { index, entry ->
                appendLine("${index + 1}. ${entry.buildType.uppercase()}")
                appendLine("Estado: ${if (entry.success) "EXITOSA" else "FALLIDA"}")
                appendLine("Tipo: ${entry.projectType}")
                appendLine("Fecha: ${formatDate(entry.timestamp)}")
                appendLine("Duración: ${formatDuration(entry.durationMillis)}")
                appendLine("Mensaje: ${entry.message}")

                if (entry.output.isNotBlank()) {
                    appendLine("Salida:")
                    appendLine(entry.output.take(1000))
                }

                appendLine("-----------------------------------")
            }
        }
    }
}
