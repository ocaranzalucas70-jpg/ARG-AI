
package com.argai.app

import android.content.Context
import org.json.JSONArray

data class ARGProjectActivityResult(
    val success: Boolean,
    val message: String,
    val project: ARGProject? = null
)

object ProjectActivityManager {

    private const val PREFS_NAME = "arg_project_activity"
    private const val KEY_ACTIVE_PROJECT = "active_project_id"
    private const val KEY_RECENT_PROJECTS = "recent_projects"
    private const val MAX_RECENT_PROJECTS = 20

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    /**
     * Abre un proyecto y lo establece como proyecto activo.
     */
    fun openProject(
        context: Context,
        projectId: String
    ): ARGProjectActivityResult {
        if (projectId.isBlank()) {
            return ARGProjectActivityResult(
                false,
                "El ID del proyecto está vacío."
            )
        }

        return try {
            val project = ProjectManager.getProject(
                context,
                projectId
            )

            if (project == null) {
                return ARGProjectActivityResult(
                    false,
                    "No se encontró el proyecto."
                )
            }

            preferences(context).edit()
                .putString(KEY_ACTIVE_PROJECT, projectId)
                .apply()

            addToRecentProjects(context, projectId)

            ARGProjectActivityResult(
                true,
                "Proyecto abierto correctamente.",
                project
            )

        } catch (e: Exception) {
            ARGProjectActivityResult(
                false,
                "No se pudo abrir el proyecto: ${e.message}"
            )
        }
    }

    /**
     * Devuelve el proyecto actualmente activo.
     */
    fun getActiveProject(
        context: Context
    ): ARGProject? {
        val projectId = getActiveProjectId(context)
            ?: return null

        return try {
            ProjectManager.getProject(context, projectId)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Devuelve el ID del proyecto activo.
     */
    fun getActiveProjectId(
        context: Context
    ): String? {
        return preferences(context)
            .getString(KEY_ACTIVE_PROJECT, null)
    }

    /**
     * Cierra el proyecto activo.
     */
    fun closeProject(context: Context): ARGProjectActivityResult {
        val project = getActiveProject(context)

        preferences(context).edit()
            .remove(KEY_ACTIVE_PROJECT)
            .apply()

        return ARGProjectActivityResult(
            true,
            if (project != null) {
                "Proyecto cerrado correctamente."
            } else {
                "No había ningún proyecto abierto."
            },
            project
        )
    }

    /**
     * Cambia del proyecto actual a otro.
     */
    fun switchProject(
        context: Context,
        newProjectId: String
    ): ARGProjectActivityResult {
        return openProject(context, newProjectId)
    }

    /**
     * Devuelve los IDs de los proyectos abiertos recientemente.
     */
    fun getRecentProjectIds(
        context: Context
    ): List<String> {
        return try {
            val json = preferences(context)
                .getString(KEY_RECENT_PROJECTS, "[]")
                ?: "[]"

            val array = JSONArray(json)
            val result = mutableListOf<String>()

            for (i in 0 until array.length()) {
                val id = array.optString(i)
                if (id.isNotBlank()) {
                    result.add(id)
                }
            }

            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Devuelve los proyectos recientes que todavía existen.
     */
    fun getRecentProjects(
        context: Context,
        limit: Int = 10
    ): List<ARGProject> {
        if (limit <= 0) return emptyList()

        return getRecentProjectIds(context)
            .take(limit)
            .mapNotNull { id ->
                try {
                    ProjectManager.getProject(context, id)
                } catch (_: Exception) {
                    null
                }
            }
    }

    /**
     * Elimina un proyecto de la lista de recientes.
     */
    fun removeFromRecentProjects(
        context: Context,
        projectId: String
    ): Boolean {
        if (projectId.isBlank()) return false

        return try {
            val updated = getRecentProjectIds(context)
                .filterNot { it == projectId }

            saveRecentProjects(context, updated)

            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Limpia el historial de proyectos recientes.
     */
    fun clearRecentProjects(context: Context) {
        preferences(context).edit()
            .remove(KEY_RECENT_PROJECTS)
            .apply()
    }

    /**
     * Registra un proyecto como recientemente utilizado.
     */
    private fun addToRecentProjects(
        context: Context,
        projectId: String
    ) {
        val updated = getRecentProjectIds(context)
            .filterNot { it == projectId }
            .toMutableList()

        updated.add(0, projectId)

        saveRecentProjects(
            context,
            updated.take(MAX_RECENT_PROJECTS)
        )
    }

    private fun saveRecentProjects(
        context: Context,
        projectIds: List<String>
    ) {
        val array = JSONArray()

        projectIds.forEach { id ->
            array.put(id)
        }

        preferences(context).edit()
            .putString(KEY_RECENT_PROJECTS, array.toString())
            .apply()
    }

    /**
     * Comprueba si hay un proyecto activo.
     */
    fun hasActiveProject(context: Context): Boolean {
        return getActiveProject(context) != null
    }

    /**
     * Comprueba si un proyecto específico está activo.
     */
    fun isProjectActive(
        context: Context,
        projectId: String
    ): Boolean {
        return projectId.isNotBlank() &&
            getActiveProjectId(context) == projectId
    }
}
