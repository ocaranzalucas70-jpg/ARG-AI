
package com.argai.app

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ARGRepositoryHealth(
    val repositoryId: String,
    val repositoryName: String,
    val url: String,
    val reachable: Boolean,
    val httpStatus: Int?,
    val responseTimeMs: Long,
    val message: String
)

data class ARGRepositoryHealthResult(
    val success: Boolean,
    val message: String,
    val checkedCount: Int,
    val healthyCount: Int,
    val unhealthyCount: Int,
    val results: List<ARGRepositoryHealth>
)

object ProjectDependencyRepositoryHealthManager {

    private const val TIMEOUT_MS = 8000

    private suspend fun checkRepository(
        repository: ARGDependencyRepository
    ): ARGRepositoryHealth = withContext(Dispatchers.IO) {

        val start = System.currentTimeMillis()
        var connection: HttpURLConnection? = null

        try {
            val url = URL(repository.url)

            require(url.protocol.equals("https", true)) {
                "Solo se permiten conexiones HTTPS."
            }

            connection = url.openConnection() as HttpURLConnection

            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "HEAD"
            connection.instanceFollowRedirects = false
            connection.setRequestProperty(
                "User-Agent",
                "ARG-AI-Repository-Health/1.0"
            )

            val status = connection.responseCode
            val elapsed = System.currentTimeMillis() - start

            val reachable = status in 200..399 ||
                status == HttpURLConnection.HTTP_BAD_METHOD ||
                status == HttpURLConnection.HTTP_NOT_IMPLEMENTED

            ARGRepositoryHealth(
                repositoryId = repository.id,
                repositoryName = repository.name,
                url = repository.url,
                reachable = reachable,
                httpStatus = status,
                responseTimeMs = elapsed,
                message = when {
                    status in 200..299 -> "Servidor disponible."
                    status in 300..399 -> "El servidor respondió con redirección."
                    status == 401 || status == 403 ->
                        "El servidor requiere autorización o denegó el acceso."
                    status == 404 -> "No se encontró la dirección."
                    status >= 500 -> "Error interno del servidor."
                    else -> "Respuesta HTTP: $status"
                }
            )

        } catch (e: Exception) {

            ARGRepositoryHealth(
                repositoryId = repository.id,
                repositoryName = repository.name,
                url = repository.url,
                reachable = false,
                httpStatus = null,
                responseTimeMs = System.currentTimeMillis() - start,
                message = e.message ?: "No se pudo conectar."
            )

        } finally {
            connection?.disconnect()
        }
    }

    suspend fun checkAll(
        context: Context,
        projectId: String
    ): ARGRepositoryHealthResult {

        val repositoryResult =
            ProjectDependencyRepositoryManager.getRepositories(
                context,
                projectId
            )

        if (!repositoryResult.success) {
            return ARGRepositoryHealthResult(
                false,
                repositoryResult.message,
                0,
                0,
                0,
                emptyList()
            )
        }

        val repositories = repositoryResult.repositories

        val validation =
            ProjectDependencyRepositoryValidator.validateRepositories(
                repositories
            )

        if (validation.hasErrors) {
            return ARGRepositoryHealthResult(
                false,
                "Hay repositorios con errores de configuración. Corregilos antes de comprobarlos.",
                repositories.size,
                0,
                repositories.size,
                emptyList()
            )
        }

        val results = repositories.map { repository ->
            checkRepository(repository)
        }

        val healthy = results.count { it.reachable }
        val unhealthy = results.size - healthy

        return ARGRepositoryHealthResult(
            success = true,
            message = when {
                results.isEmpty() ->
                    "No hay repositorios para comprobar."
                unhealthy == 0 ->
                    "Todos los servidores respondieron correctamente."
                else ->
                    "$healthy repositorios disponibles y $unhealthy con problemas."
            },
            checkedCount = results.size,
            healthyCount = healthy,
            unhealthyCount = unhealthy,
            results = results
        )
    }

    fun generateReport(
        result: ARGRepositoryHealthResult
    ): String {
        return buildString {
            appendLine("SALUD DE REPOSITORIOS - ARG AI")
            appendLine("==============================")
            appendLine("Comprobados: ${result.checkedCount}")
            appendLine("Disponibles: ${result.healthyCount}")
            appendLine("Con problemas: ${result.unhealthyCount}")
            appendLine()

            result.results.forEachIndexed { index, item ->
                appendLine("${index + 1}. ${item.repositoryName}")
                appendLine("   URL: ${item.url}")
                appendLine("   Estado: ${if (item.reachable) "Disponible" else "Problemas"}")
                appendLine("   HTTP: ${item.httpStatus ?: "Sin respuesta"}")
                appendLine("   Tiempo: ${item.responseTimeMs} ms")
                appendLine("   ${item.message}")
                appendLine()
            }

            appendLine(result.message)
        }
    }
}
