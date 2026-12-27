
package com.argai.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class ARGProjectSettings(
    val projectId: String,
    val autoSave: Boolean = true,
    val autoSaveInterval: Long = 30_000L,
    val language: String = "General",
    val theme: String = "dark",
    val fontSize: Float = 14f,
    val tabSize: Int = 4,
    val wordWrap: Boolean = true,
    val lineNumbers: Boolean = true,
    val minimap: Boolean = false,
    val formatOnSave: Boolean = false,
    val encoding: String = "UTF-8"
)

object ProjectSettings {

    private const val SETTINGS_FILE = ".arg_settings.json"

    private fun getSettingsFile(
        context: Context,
        projectId: String
    ): File {

        if (!projectId.matches(Regex("[a-zA-Z0-9_-]{1,64}"))) {
            throw IOException("Identificador de proyecto inválido.")
        }

        val root = File(
            context.filesDir,
            "arg_projects"
        ).canonicalFile

        val project = File(
            root,
            projectId
        ).canonicalFile

        if (!project.path.startsWith(root.path + File.separator)) {
            throw IOException("Ruta no permitida.")
        }

        if (!project.isDirectory) {
            throw IOException("El proyecto no existe.")
        }

        return File(project, SETTINGS_FILE)
    }

    /**
     * Obtiene las preferencias de un proyecto.
     */
    fun getSettings(
        context: Context,
        projectId: String
    ): ARGProjectSettings {

        return try {
            val file = getSettingsFile(context, projectId)

            if (!file.exists()) {
                return ARGProjectSettings(projectId = projectId)
            }

            if (file.length() > 64 * 1024) {
                return ARGProjectSettings(projectId = projectId)
            }

            val json = JSONObject(
                file.readText(Charsets.UTF_8)
            )

            ARGProjectSettings(
                projectId = projectId,
                autoSave = json.optBoolean("autoSave", true),
                autoSaveInterval = json.optLong(
                    "autoSaveInterval",
                    30_000L
                ).coerceIn(5_000L, 600_000L),
                language = json.optString("language", "General"),
                theme = json.optString("theme", "dark"),
                fontSize = json.optDouble("fontSize", 14.0)
                    .toFloat()
                    .coerceIn(8f, 32f),
                tabSize = json.optInt("tabSize", 4)
                    .coerceIn(1, 8),
                wordWrap = json.optBoolean("wordWrap", true),
                lineNumbers = json.optBoolean("lineNumbers", true),
                minimap = json.optBoolean("minimap", false),
                formatOnSave = json.optBoolean("formatOnSave", false),
                encoding = json.optString("encoding", "UTF-8")
            )

        } catch (_: Exception) {
            ARGProjectSettings(projectId = projectId)
        }
    }

    /**
     * Guarda todas las preferencias.
     */
    fun saveSettings(
        context: Context,
        settings: ARGProjectSettings
    ): Boolean {

        return try {
            val file = getSettingsFile(
                context,
                settings.projectId
            )

            val safeSettings = settings.copy(
                autoSaveInterval = settings.autoSaveInterval
                    .coerceIn(5_000L, 600_000L),
                fontSize = settings.fontSize.coerceIn(8f, 32f),
                tabSize = settings.tabSize.coerceIn(1, 8),
                theme = if (settings.theme in listOf("dark", "light", "system")) {
                    settings.theme
                } else {
                    "dark"
                },
                encoding = if (settings.encoding in listOf("UTF-8", "UTF-16", "ISO-8859-1")) {
                    settings.encoding
                } else {
                    "UTF-8"
                }
            )

            val json = JSONObject().apply {
                put("autoSave", safeSettings.autoSave)
                put("autoSaveInterval", safeSettings.autoSaveInterval)
                put("language", safeSettings.language.take(80))
                put("theme", safeSettings.theme)
                put("fontSize", safeSettings.fontSize.toDouble())
                put("tabSize", safeSettings.tabSize)
                put("wordWrap", safeSettings.wordWrap)
                put("lineNumbers", safeSettings.lineNumbers)
                put("minimap", safeSettings.minimap)
                put("formatOnSave", safeSettings.formatOnSave)
                put("encoding", safeSettings.encoding)
            }

            val temporaryFile = File(
                file.parentFile,
                "$SETTINGS_FILE.tmp"
            )

            temporaryFile.writeText(
                json.toString(2),
                Charsets.UTF_8
            )

            if (file.exists() && !file.delete()) {
                temporaryFile.delete()
                return false
            }

            if (!temporaryFile.renameTo(file)) {
                temporaryFile.delete()
                return false
            }

            true

        } catch (_: Exception) {
            false
        }
    }

    /**
     * Actualiza una preferencia sin modificar las demás.
     */
    fun updateSettings(
        context: Context,
        projectId: String,
        update: (ARGProjectSettings) -> ARGProjectSettings
    ): Boolean {

        return try {
            val current = getSettings(
                context,
                projectId
            )

            val updated = update(current).copy(
                projectId = projectId
            )

            saveSettings(
                context,
                updated
            )

        } catch (_: Exception) {
            false
        }
    }

    /**
     * Restablece las preferencias originales.
     */
    fun resetSettings(
        context: Context,
        projectId: String
    ): Boolean {

        return try {
            val file = getSettingsFile(
                context,
                projectId
            )

            if (file.exists()) {
                file.delete()
            } else {
                true
            }

        } catch (_: Exception) {
            false
        }
    }

    /**
     * Activa o desactiva el autoguardado.
     */
    fun setAutoSave(
        context: Context,
        projectId: String,
        enabled: Boolean
    ): Boolean {

        return updateSettings(context, projectId) {
            it.copy(autoSave = enabled)
        }
    }

    /**
     * Cambia el tema del editor.
     */
    fun setTheme(
        context: Context,
        projectId: String,
        theme: String
    ): Boolean {

        if (theme !in listOf("dark", "light", "system")) {
            return false
        }

        return updateSettings(context, projectId) {
            it.copy(theme = theme)
        }
    }

    /**
     * Cambia el tamaño de fuente.
     */
    fun setFontSize(
        context: Context,
        projectId: String,
        size: Float
    ): Boolean {

        if (size !in 8f..32f) return false

        return updateSettings(context, projectId) {
            it.copy(fontSize = size)
        }
    }
}
