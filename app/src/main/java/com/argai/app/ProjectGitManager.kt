
package com.argai.app

import android.content.Context
import java.io.File
import java.io.IOException
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.errors.GitAPIException
import org.eclipse.jgit.revwalk.RevCommit

data class ARGGitResult(
    val success: Boolean,
    val message: String,
    val branch: String? = null,
    val commitId: String? = null,
    val changes: List<String> = emptyList()
)

data class ARGGitCommit(
    val id: String,
    val shortId: String,
    val message: String,
    val author: String,
    val timestamp: Long
)

object ProjectGitManager {

    private fun getProjectDirectory(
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
            throw IOException("Ruta del proyecto no permitida.")
        }

        if (!project.isDirectory) {
            throw IOException("El proyecto no existe.")
        }

        return project
    }

    private fun openRepository(
        context: Context,
        projectId: String
    ): Git {

        val directory = getProjectDirectory(context, projectId)
        val gitDirectory = File(directory, ".git")

        if (!gitDirectory.isDirectory) {
            throw IOException("El repositorio Git no está inicializado.")
        }

        return Git.open(directory)
    }

    /**
     * Inicializa un repositorio Git local.
     */
    fun initialize(
        context: Context,
        projectId: String
    ): ARGGitResult {

        return try {
            val directory = getProjectDirectory(context, projectId)

            if (File(directory, ".git").exists()) {
                return ARGGitResult(
                    false,
                    "Este proyecto ya tiene un repositorio Git."
                )
            }

            Git.init()
                .setDirectory(directory)
                .call()
                .use { git ->

                    git.repository.config.apply {
                        setString(
                            "user",
                            null,
                            "name",
                            "ARG AI"
                        )

                        setString(
                            "user",
                            null,
                            "email",
                            "arg-ai@localhost"
                        )

                        save()
                    }
                }

            ARGGitResult(
                true,
                "Repositorio Git inicializado correctamente."
            )

        } catch (e: Exception) {
            ARGGitResult(
                false,
                e.message ?: "No se pudo inicializar Git."
            )
        }
    }

    /**
     * Obtiene el estado actual del repositorio.
     */
    fun getStatus(
        context: Context,
        projectId: String
    ): ARGGitResult {

        return try {
            openRepository(context, projectId).use { git ->

                val status = git.status().call()

                val changes = mutableListOf<String>()

                status.added.forEach {
                    changes.add("Agregado: $it")
                }

                status.changed.forEach {
                    changes.add("Modificado: $it")
                }

                status.modified.forEach {
                    changes.add("Modificado: $it")
                }

                status.removed.forEach {
                    changes.add("Eliminado: $it")
                }

                status.missing.forEach {
                    changes.add("Falta: $it")
                }

                status.untracked.forEach {
                    changes.add("Sin seguimiento: $it")
                }

                val branch = git.repository.branch

                ARGGitResult(
                    success = true,
                    message = if (changes.isEmpty()) {
                        "No hay cambios pendientes."
                    } else {
                        "Se encontraron ${changes.size} cambios."
                    },
                    branch = branch,
                    changes = changes.distinct()
                )
            }

        } catch (e: Exception) {
            ARGGitResult(
                false,
                e.message ?: "No se pudo consultar Git."
            )
        }
    }

    /**
     * Guarda los cambios actuales en un commit.
     */
    fun commit(
        context: Context,
        projectId: String,
        message: String
    ): ARGGitResult {

        if (message.isBlank()) {
            return ARGGitResult(
                false,
                "El mensaje del commit no puede estar vacío."
            )
        }

        return try {
            openRepository(context, projectId).use { git ->

                git.add()
                    .addFilepattern(".")
                    .call()

                git.add()
                    .setUpdate(true)
                    .addFilepattern(".")
                    .call()

                val status = git.status().call()

                if (status.isClean) {
                    return ARGGitResult(
                        false,
                        "No hay cambios para guardar."
                    )
                }

                val commit = git.commit()
                    .setMessage(message.trim())
                    .setAuthor(
                        "ARG AI",
                        "arg-ai@localhost"
                    )
                    .call()

                ARGGitResult(
                    success = true,
                    message = "Commit creado correctamente.",
                    branch = git.repository.branch,
                    commitId = commit.name
                )
            }

        } catch (e: Exception) {
            ARGGitResult(
                false,
                e.message ?: "No se pudo crear el commit."
            )
        }
    }

    /**
     * Obtiene el historial de commits.
     */
    fun getHistory(
        context: Context,
        projectId: String,
        limit: Int = 50
    ): List<ARGGitCommit> {

        if (limit <= 0) return emptyList()

        return try {
            openRepository(context, projectId).use { git ->

                git.log()
                    .setMaxCount(limit.coerceAtMost(500))
                    .call()
                    .map { commit ->

                        ARGGitCommit(
                            id = commit.name,
                            shortId = commit.name.take(8),
                            message = commit.fullMessage.trim(),
                            author = commit.authorIdent.name,
                            timestamp = commit.commitTime.toLong() * 1000L
                        )
                    }
            }

        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Recupera un commit anterior.
     * Los cambios locales pueden sobrescribirse.
     */
    fun restoreCommit(
        context: Context,
        projectId: String,
        commitId: String
    ): ARGGitResult {

        if (!commitId.matches(Regex("[a-fA-F0-9]{7,40}"))) {
            return ARGGitResult(
                false,
                "Identificador de commit inválido."
            )
        }

        return try {
            openRepository(context, projectId).use { git ->

                val commit = git.log()
                    .add(git.repository.resolve("HEAD"))
                    .call()
                    .firstOrNull {
                        it.name.startsWith(commitId, ignoreCase = true)
                    } ?: throw IOException("No se encontró ese commit.")

                git.checkout()
                    .setName(commit.name)
                    .setForced(true)
                    .call()

                ARGGitResult(
                    success = true,
                    message = "Commit recuperado. El repositorio quedó en modo detached HEAD.",
                    commitId = commit.name
                )
            }

        } catch (e: Exception) {
            ARGGitResult(
                false,
                e.message ?: "No se pudo recuperar el commit."
            )
        }
    }

    /**
     * Comprueba si el proyecto tiene Git inicializado.
     */
    fun isInitialized(
        context: Context,
        projectId: String
    ): Boolean {

        return try {
            val directory = getProjectDirectory(context, projectId)
            File(directory, ".git").isDirectory
        } catch (_: Exception) {
            false
        }
    }
}
