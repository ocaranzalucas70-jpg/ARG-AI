
package com.argai.app

import android.content.Context
import java.io.File
import java.io.IOException
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.RefSpec
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.lib.StoredConfig

data class GitHubResult(
    val success: Boolean,
    val message: String,
    val repositoryUrl: String? = null,
    val branch: String? = null,
    val commitId: String? = null
)

object ProjectGitHubManager {

    private const val REMOTE_NAME = "origin"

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

        if (!File(project, ".git").isDirectory) {
            throw IOException("Primero debes inicializar Git.")
        }

        return project
    }

    private fun validateGitHubUrl(url: String): String {

        val cleanUrl = url.trim()

        val uri = try {
            java.net.URI(cleanUrl)
        } catch (_: Exception) {
            throw IOException("URL de GitHub inválida.")
        }

        if (uri.scheme != "https" ||
            !uri.host.equals("github.com", ignoreCase = true) ||
            uri.userInfo != null ||
            uri.query != null ||
            uri.fragment != null ||
            uri.port != -1
        ) {
            throw IOException(
                "Usa una URL HTTPS válida de github.com sin credenciales."
            )
        }

        if (!uri.path.matches(
                Regex("^/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/?(?:\\.git)?$")
            )
        ) {
            throw IOException("La ruta del repositorio no es válida.")
        }

        return cleanUrl.removeSuffix("/")
    }

    private fun credentials(
        username: String,
        token: String
    ): UsernamePasswordCredentialsProvider {

        if (username.isBlank() || token.isBlank()) {
            throw IOException(
                "Debes proporcionar tu usuario y un Personal Access Token."
            )
        }

        return UsernamePasswordCredentialsProvider(
            username.trim(),
            token
        )
    }

    /**
     * Configura el repositorio remoto de GitHub.
     */
    fun configureRemote(
        context: Context,
        projectId: String,
        repositoryUrl: String
    ): GitHubResult {

        return try {
            val directory = getProjectDirectory(context, projectId)
            val safeUrl = validateGitHubUrl(repositoryUrl)

            Git.open(directory).use { git ->

                val config = git.repository.config

                config.setString(
                    "remote",
                    REMOTE_NAME,
                    "url",
                    safeUrl
                )

                config.setString(
                    "remote",
                    REMOTE_NAME,
                    "fetch",
                    "+refs/heads/*:refs/remotes/origin/*"
                )

                config.save()
            }

            GitHubResult(
                true,
                "Repositorio remoto configurado correctamente.",
                repositoryUrl = safeUrl
            )

        } catch (e: Exception) {
            GitHubResult(
                false,
                e.message ?: "No se pudo configurar GitHub."
            )
        }
    }

    /**
     * Obtiene la URL remota configurada.
     */
    fun getRemoteUrl(
        context: Context,
        projectId: String
    ): String? {

        return try {
            val directory = getProjectDirectory(context, projectId)

            Git.open(directory).use { git ->
                git.repository.config.getString(
                    "remote",
                    REMOTE_NAME,
                    "url"
                )
            }

        } catch (_: Exception) {
            null
        }
    }

    /**
     * Sube la rama actual a GitHub.
     */
    fun push(
        context: Context,
        projectId: String,
        username: String,
        token: String
    ): GitHubResult {

        return try {
            val directory = getProjectDirectory(context, projectId)
            val auth = credentials(username, token)

            Git.open(directory).use { git ->

                val branch = git.repository.branch
                    ?: throw IOException("No hay una rama seleccionada.")

                val remoteUrl = git.repository.config.getString(
                    "remote",
                    REMOTE_NAME,
                    "url"
                ) ?: throw IOException("No hay un repositorio remoto configurado.")

                val status = git.status().call()

                if (!status.isClean) {
                    throw IOException(
                        "Hay cambios locales sin guardar. Crea un commit antes de subir."
                    )
                }

                val result = git.push()
                    .setRemote(REMOTE_NAME)
                    .setCredentialsProvider(auth)
                    .setRefSpecs(
                        RefSpec("HEAD:refs/heads/$branch")
                    )
                    .call()
                    .toList()

                val rejected = result.any {
                    it.remoteUpdates.any { update ->
                        update.status.name.contains("REJECTED") ||
                        update.status.name.contains("NON_EXISTING")
                    }
                }

                if (rejected) {
                    throw IOException(
                        "GitHub rechazó la subida. Comprueba los permisos y el historial remoto."
                    )
                }

                GitHubResult(
                    true,
                    "Cambios enviados a GitHub correctamente.",
                    repositoryUrl = remoteUrl,
                    branch = branch,
                    commitId = git.repository.resolve("HEAD")?.name
                )
            }

        } catch (e: Exception) {
            GitHubResult(
                false,
                e.message ?: "No se pudieron subir los cambios."
            )
        }
    }

    /**
     * Descarga los cambios del repositorio remoto.
     */
    fun fetch(
        context: Context,
        projectId: String,
        username: String,
        token: String
    ): GitHubResult {

        return try {
            val directory = getProjectDirectory(context, projectId)
            val auth = credentials(username, token)

            Git.open(directory).use { git ->

                val remoteUrl = git.repository.config.getString(
                    "remote",
                    REMOTE_NAME,
                    "url"
                ) ?: throw IOException("No hay un repositorio remoto configurado.")

                git.fetch()
                    .setRemote(REMOTE_NAME)
                    .setCredentialsProvider(auth)
                    .call()

                GitHubResult(
                    true,
                    "Información remota descargada correctamente.",
                    repositoryUrl = remoteUrl,
                    branch = git.repository.branch
                )
            }

        } catch (e: Exception) {
            GitHubResult(
                false,
                e.message ?: "No se pudo consultar GitHub."
            )
        }
    }

    /**
     * Descarga e integra los cambios remotos.
     *
     * No permite sobrescribir cambios locales pendientes.
     */
    fun pull(
        context: Context,
        projectId: String,
        username: String,
        token: String
    ): GitHubResult {

        return try {
            val directory = getProjectDirectory(context, projectId)
            val auth = credentials(username, token)

            Git.open(directory).use { git ->

                val status = git.status().call()

                if (!status.isClean) {
                    throw IOException(
                        "Guarda o confirma tus cambios locales antes de sincronizar."
                    )
                }

                val remoteUrl = git.repository.config.getString(
                    "remote",
                    REMOTE_NAME,
                    "url"
                ) ?: throw IOException("No hay un repositorio remoto configurado.")

                val branch = git.repository.branch
                    ?: throw IOException("No hay una rama seleccionada.")

                val result = git.pull()
                    .setRemote(REMOTE_NAME)
                    .setRemoteBranchName(branch)
                    .setCredentialsProvider(auth)
                    .setRebase(false)
                    .call()

                if (!result.isSuccessful) {
                    throw IOException(
                        "No se pudo integrar el historial remoto. Puede existir un conflicto."
                    )
                }

                GitHubResult(
                    true,
                    "Proyecto sincronizado correctamente.",
                    repositoryUrl = remoteUrl,
                    branch = branch,
                    commitId = git.repository.resolve("HEAD")?.name
                )
            }

        } catch (e: Exception) {
            GitHubResult(
                false,
                e.message ?: "No se pudo sincronizar el proyecto."
            )
        }
    }

    /**
     * Elimina la configuración del repositorio remoto.
     * No elimina el repositorio de GitHub.
     */
    fun removeRemote(
        context: Context,
        projectId: String
    ): GitHubResult {

        return try {
            val directory = getProjectDirectory(context, projectId)

            Git.open(directory).use { git ->

                val config = git.repository.config

                config.unsetSection(
                    "remote",
                    REMOTE_NAME
                )

                config.save()
            }

            GitHubResult(
                true,
                "Repositorio remoto desconectado."
            )

        } catch (e: Exception) {
            GitHubResult(
                false,
                e.message ?: "No se pudo desconectar GitHub."
            )
        }
    }
}
