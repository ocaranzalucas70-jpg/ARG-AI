
package com.argai.app

data class ProjectSearchResult(
    val projectId: String,
    val projectName: String,
    val fileName: String?,
    val matchType: String,
    val preview: String
)

object ProjectSearchManager {

    /**
     * Busca proyectos por nombre, descripción o lenguaje.
     */
    fun searchProjects(
        context: android.content.Context,
        query: String
    ): List<ARGProject> {

        if (query.isBlank()) return emptyList()

        val search = query.trim().lowercase()

        return ProjectManager.listProjects(context).filter { project ->
            project.name.lowercase().contains(search) ||
            project.description.lowercase().contains(search) ||
            project.language.lowercase().contains(search)
        }
    }

    /**
     * Busca archivos por nombre dentro de todos los proyectos.
     */
    fun searchFilesByName(
        context: android.content.Context,
        query: String
    ): List<ProjectSearchResult> {

        if (query.isBlank()) return emptyList()

        val search = query.trim().lowercase()
        val results = mutableListOf<ProjectSearchResult>()

        for (project in ProjectManager.listProjects(context)) {

            val files = ProjectManager.listFiles(
                context,
                project.id
            )

            for (file in files) {
                if (file.name.lowercase().contains(search)) {
                    results.add(
                        ProjectSearchResult(
                            projectId = project.id,
                            projectName = project.name,
                            fileName = file.name,
                            matchType = "Nombre de archivo",
                            preview = file.path
                        )
                    )
                }
            }
        }

        return results
    }

    /**
     * Busca texto dentro del contenido de los archivos.
     */
    fun searchInsideFiles(
        context: android.content.Context,
        query: String,
        maxResults: Int = 100
    ): List<ProjectSearchResult> {

        if (query.isBlank() || maxResults <= 0) {
            return emptyList()
        }

        val search = query.trim()
        val results = mutableListOf<ProjectSearchResult>()

        for (project in ProjectManager.listProjects(context)) {

            val files = ProjectManager.listFiles(
                context,
                project.id
            )

            for (file in files) {

                if (results.size >= maxResults) {
                    return results
                }

                val contentResult = ProjectManager.readFile(
                    context,
                    project.id,
                    file.path
                )

                if (!contentResult.success) continue

                val content = contentResult.content ?: continue

                val index = content.indexOf(
                    search,
                    ignoreCase = true
                )

                if (index >= 0) {
                    val start = (index - 60).coerceAtLeast(0)
                    val end = (index + search.length + 100)
                        .coerceAtMost(content.length)

                    results.add(
                        ProjectSearchResult(
                            projectId = project.id,
                            projectName = project.name,
                            fileName = file.name,
                            matchType = "Contenido",
                            preview = content.substring(start, end)
                                .replace("\n", " ")
                        )
                    )
                }
            }
        }

        return results
    }

    /**
     * Busca tanto nombres como contenido.
     */
    fun searchAll(
        context: android.content.Context,
        query: String,
        maxResults: Int = 100
    ): List<ProjectSearchResult> {

        if (query.isBlank() || maxResults <= 0) {
            return emptyList()
        }

        val results = mutableListOf<ProjectSearchResult>()

        results.addAll(
            searchFilesByName(context, query)
                .take(maxResults)
        )

        if (results.size < maxResults) {
            results.addAll(
                searchInsideFiles(
                    context,
                    query,
                    maxResults - results.size
                )
            )
        }

        return results
    }
}
