
package com.argai.app

data class ARGProjectTemplate(
    val id: String,
    val name: String,
    val description: String,
    val language: String,
    val files: Map<String, String>
)

object ProjectTemplateManager {

    private val templates = listOf(

        ARGProjectTemplate(
            id = "kotlin",
            name = "Proyecto Kotlin",
            description = "Proyecto inicial para desarrollar con Kotlin.",
            language = "Kotlin",
            files = mapOf(
                "Main.kt" to """
                    fun main() {
                        println("Hola desde ARG AI")
                    }
                """.trimIndent(),
                "README.md" to """
                    # Proyecto Kotlin

                    Creado con ARG AI.
                """.trimIndent()
            )
        ),

        ARGProjectTemplate(
            id = "python",
            name = "Proyecto Python",
            description = "Proyecto inicial para desarrollar con Python.",
            language = "Python",
            files = mapOf(
                "main.py" to """
                    def main():
                        print("Hola desde ARG AI")

                    if __name__ == "__main__":
                        main()
                """.trimIndent(),
                "README.md" to """
                    # Proyecto Python

                    Creado con ARG AI.
                """.trimIndent()
            )
        ),

        ARGProjectTemplate(
            id = "web",
            name = "Proyecto Web",
            description = "Proyecto HTML, CSS y JavaScript.",
            language = "HTML/CSS/JS",
            files = mapOf(
                "index.html" to """
                    <!DOCTYPE html>
                    <html lang="es">
                    <head>
                        <meta charset="UTF-8">
                        <meta name="viewport"
                              content="width=device-width, initial-scale=1.0">
                        <title>Mi proyecto</title>
                        <link rel="stylesheet" href="style.css">
                    </head>
                    <body>
                        <h1>Hola desde ARG AI</h1>
                        <script src="script.js"></script>
                    </body>
                    </html>
                """.trimIndent(),

                "style.css" to """
                    body {
                        margin: 0;
                        padding: 30px;
                        font-family: Arial, sans-serif;
                        background: #07111f;
                        color: white;
                    }

                    h1 {
                        color: #43c8ff;
                    }
                """.trimIndent(),

                "script.js" to """
                    console.log("Proyecto creado con ARG AI");
                """.trimIndent()
            )
        ),

        ARGProjectTemplate(
            id = "empty",
            name = "Proyecto vacío",
            description = "Proyecto sin archivos iniciales.",
            language = "General",
            files = emptyMap()
        )
    )

    fun getTemplates(): List<ARGProjectTemplate> {
        return templates
    }

    fun getTemplate(id: String): ARGProjectTemplate? {
        return templates.find { it.id == id }
    }

    fun createFromTemplate(
        context: android.content.Context,
        templateId: String,
        projectName: String,
        description: String = ""
    ): ARGProjectResult {

        val template = getTemplate(templateId)
            ?: return ARGProjectResult(
                success = false,
                message = "La plantilla no existe."
            )

        if (projectName.isBlank()) {
            return ARGProjectResult(
                success = false,
                message = "El nombre del proyecto es obligatorio."
            )
        }

        return try {
            val result = ProjectManager.createProject(
                context = context,
                name = projectName.trim(),
                description = description.ifBlank {
                    template.description
                },
                language = template.language
            )

            if (!result.success || result.project == null) {
                return result
            }

            val projectId = result.project.id

            for ((fileName, content) in template.files) {
                val fileResult = ProjectManager.createFile(
                    context,
                    projectId,
                    fileName,
                    content
                )

                if (!fileResult.success) {
                    ProjectManager.deleteProject(context, projectId)

                    return ARGProjectResult(
                        success = false,
                        message = "No se pudo crear $fileName: ${fileResult.message}"
                    )
                }
            }

            ProjectManager.getProject(context, projectId)

            ARGProjectResult(
                success = true,
                message = "Proyecto creado usando la plantilla ${template.name}.",
                project = ProjectManager.getProject(context, projectId)
            )

        } catch (e: Exception) {
            ARGProjectResult(
                success = false,
                message = e.message ?: "Error al crear el proyecto."
            )
        }
    }
}
