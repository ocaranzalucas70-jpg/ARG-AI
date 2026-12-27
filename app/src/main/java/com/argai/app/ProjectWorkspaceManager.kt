
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ARGWorkspaceTab(
    val projectId: String,
    val filePath: String,
    val isPinned: Boolean = false,
    val isDirty: Boolean = false
)

data class ARGWorkspaceState(
    val projectId: String,
    val openTabs: List<ARGWorkspaceTab>,
    val selectedFilePath: String?,
    val recentFiles: List<String>
)

data class ARGWorkspaceResult(
    val success: Boolean,
    val message: String,
    val state: ARGWorkspaceState? = null
)

object ProjectWorkspaceManager {

    private const val PREFS_NAME = "arg_project_workspace"
    private const val KEY_PREFIX = "workspace_"
    private const val MAX_TABS = 50
    private const val MAX_RECENT_FILES = 30

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private fun workspaceKey(projectId: String): String {
        return KEY_PREFIX + projectId
    }

    private fun loadJson(
        context: Context,
        projectId: String
    ): JSONObject {
        val raw = preferences(context)
            .getString(workspaceKey(projectId), null)

        return try {
            if (raw.isNullOrBlank()) {
                JSONObject()
            } else {
                JSONObject(raw)
            }
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun saveJson(
        context: Context,
        projectId: String,
        json: JSONObject
    ) {
        preferences(context).edit()
            .putString(workspaceKey(projectId), json.toString())
            .apply()
    }

    private fun readTabs(json: JSONObject): List<ARGWorkspaceTab> {
        val array = json.optJSONArray("tabs") ?: JSONArray()
        val tabs = mutableListOf<ARGWorkspaceTab>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue

            val path = item.optString("filePath")
            if (path.isBlank()) continue

            tabs.add(
                ARGWorkspaceTab(
                    projectId = item.optString("projectId"),
                    filePath = path,
                    isPinned = item.optBoolean("isPinned", false),
                    isDirty = item.optBoolean("isDirty", false)
                )
            )
        }

        return tabs
    }

    private fun readRecentFiles(json: JSONObject): List<String> {
        val array = json.optJSONArray("recentFiles") ?: JSONArray()
        val files = mutableListOf<String>()

        for (i in 0 until array.length()) {
            val path = array.optString(i)
            if (path.isNotBlank() && path !in files) {
                files.add(path)
            }
        }

        return files
    }

    private fun writeTabs(
        json: JSONObject,
        tabs: List<ARGWorkspaceTab>
    ) {
        val array = JSONArray()

        tabs.forEach { tab ->
            array.put(
                JSONObject().apply {
                    put("projectId", tab.projectId)
                    put("filePath", tab.filePath)
                    put("isPinned", tab.isPinned)
                    put("isDirty", tab.isDirty)
                }
            )
        }

        json.put("tabs", array)
    }

    private fun writeRecentFiles(
        json: JSONObject,
        files: List<String>
    ) {
        val array = JSONArray()
        files.forEach { array.put(it) }
        json.put("recentFiles", array)
    }

    fun getWorkspace(
        context: Context,
        projectId: String
    ): ARGWorkspaceState? {
        if (projectId.isBlank()) return null

        return try {
            val json = loadJson(context, projectId)

            ARGWorkspaceState(
                projectId = projectId,
                openTabs = readTabs(json),
                selectedFilePath = json.optString(
                    "selectedFilePath",
                    null
                ),
                recentFiles = readRecentFiles(json)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun openFile(
        context: Context,
        projectId: String,
        filePath: String
    ): ARGWorkspaceResult {
        if (projectId.isBlank() || filePath.isBlank()) {
            return ARGWorkspaceResult(
                false,
                "El proyecto o la ruta del archivo están vacíos."
            )
        }

        return try {
            val project = ProjectManager.getProject(context, projectId)
                ?: return ARGWorkspaceResult(
                    false,
                    "No se encontró el proyecto."
                )

            val fileExists = ProjectManager.readFile(
                context,
                projectId,
                filePath
            ).success

            if (!fileExists) {
                return ARGWorkspaceResult(
                    false,
                    "El archivo no existe o no se pudo leer."
                )
            }

            val json = loadJson(context, projectId)
            val tabs = readTabs(json).toMutableList()

            if (tabs.none { it.filePath == filePath }) {
                if (tabs.size >= MAX_TABS) {
                    return ARGWorkspaceResult(
                        false,
                        "Se alcanzó el límite de $MAX_TABS pestañas abiertas."
                    )
                }

                tabs.add(
                    ARGWorkspaceTab(
                        projectId = projectId,
                        filePath = filePath
                    )
                )
            }

            val recent = readRecentFiles(json)
                .filterNot { it == filePath }
                .toMutableList()

            recent.add(0, filePath)

            writeTabs(json, tabs)
            writeRecentFiles(
                json,
                recent.take(MAX_RECENT_FILES)
            )
            json.put("selectedFilePath", filePath)

            saveJson(context, projectId, json)

            ARGWorkspaceResult(
                true,
                "Archivo abierto en el espacio de trabajo.",
                getWorkspace(context, projectId)
            )

        } catch (e: Exception) {
            ARGWorkspaceResult(
                false,
                "Error al abrir el archivo: ${e.message}"
            )
        }
    }

    fun closeFile(
        context: Context,
        projectId: String,
        filePath: String
    ): ARGWorkspaceResult {
        if (projectId.isBlank() || filePath.isBlank()) {
            return ARGWorkspaceResult(
                false,
                "Datos del archivo inválidos."
            )
        }

        return try {
            val json = loadJson(context, projectId)
            val tabs = readTabs(json).toMutableList()

            val index = tabs.indexOfFirst {
                it.filePath == filePath
            }

            if (index == -1) {
                return ARGWorkspaceResult(
                    false,
                    "El archivo no está abierto."
                )
            }

            if (tabs[index].isDirty) {
                return ARGWorkspaceResult(
                    false,
                    "El archivo tiene cambios sin guardar."
                )
            }

            tabs.removeAt(index)

            val selected = json.optString(
                "selectedFilePath",
                null
            )

            if (selected == filePath) {
                val next = tabs.getOrNull(
                    (index - 1).coerceAtLeast(0)
                )?.filePath

                if (next == null) {
                    json.remove("selectedFilePath")
                } else {
                    json.put("selectedFilePath", next)
                }
            }

            writeTabs(json, tabs)
            saveJson(context, projectId, json)

            ARGWorkspaceResult(
                true,
                "Pestaña cerrada.",
                getWorkspace(context, projectId)
            )

        } catch (e: Exception) {
            ARGWorkspaceResult(
                false,
                "Error al cerrar la pestaña: ${e.message}"
            )
        }
    }

    fun selectFile(
        context: Context,
        projectId: String,
        filePath: String
    ): ARGWorkspaceResult {
        val json = loadJson(context, projectId)
        val tabs = readTabs(json)

        if (tabs.none { it.filePath == filePath }) {
            return ARGWorkspaceResult(
                false,
                "El archivo no está abierto."
            )
        }

        json.put("selectedFilePath", filePath)
        saveJson(context, projectId, json)

        return ARGWorkspaceResult(
            true,
            "Archivo seleccionado.",
            getWorkspace(context, projectId)
        )
    }

    fun setPinned(
        context: Context,
        projectId: String,
        filePath: String,
        pinned: Boolean
    ): ARGWorkspaceResult {
        val json = loadJson(context, projectId)
        val tabs = readTabs(json).map { tab ->
            if (tab.filePath == filePath) {
                tab.copy(isPinned = pinned)
            } else {
                tab
            }
        }

        if (tabs.none { it.filePath == filePath }) {
            return ARGWorkspaceResult(
                false,
                "No se encontró la pestaña."
            )
        }

        writeTabs(json, tabs)
        saveJson(context, projectId, json)

        return ARGWorkspaceResult(
            true,
            if (pinned) "Pestaña fijada." else "Pestaña liberada.",
            getWorkspace(context, projectId)
        )
    }

    fun setDirty(
        context: Context,
        projectId: String,
        filePath: String,
        dirty: Boolean
    ): ARGWorkspaceResult {
        val json = loadJson(context, projectId)
        val tabs = readTabs(json).map { tab ->
            if (tab.filePath == filePath) {
                tab.copy(isDirty = dirty)
            } else {
                tab
            }
        }

        if (tabs.none { it.filePath == filePath }) {
            return ARGWorkspaceResult(
                false,
                "No se encontró la pestaña."
            )
        }

        writeTabs(json, tabs)
        saveJson(context, projectId, json)

        return ARGWorkspaceResult(
            true,
            "Estado de cambios actualizado.",
            getWorkspace(context, projectId)
        )
    }

    fun getRecentFiles(
        context: Context,
        projectId: String
    ): List<String> {
        if (projectId.isBlank()) return emptyList()

        return readRecentFiles(
            loadJson(context, projectId)
        )
    }

    fun closeAllFiles(
        context: Context,
        projectId: String,
        force: Boolean = false
    ): ARGWorkspaceResult {
        if (projectId.isBlank()) {
            return ARGWorkspaceResult(
                false,
                "Proyecto inválido."
            )
        }

        val json = loadJson(context, projectId)
        val tabs = readTabs(json)

        if (!force && tabs.any { it.isDirty }) {
            return ARGWorkspaceResult(
                false,
                "Hay archivos con cambios sin guardar."
            )
        }

        json.put("tabs", JSONArray())
        json.remove("selectedFilePath")
        saveJson(context, projectId, json)

        return ARGWorkspaceResult(
            true,
            "Todas las pestañas fueron cerradas.",
            getWorkspace(context, projectId)
        )
    }

    fun clearWorkspace(
        context: Context,
        projectId: String
    ): Boolean {
        if (projectId.isBlank()) return false

        return try {
            preferences(context).edit()
                .remove(workspaceKey(projectId))
                .commit()
        } catch (_: Exception) {
            false
        }
    }
}
