
package com.argai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object NetworkManager {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    data class NetworkResponse(
        val success: Boolean,
        val statusCode: Int,
        val body: String,
        val error: String? = null
    )

    /**
     * Realiza una petición GET.
     */
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): NetworkResponse = withContext(Dispatchers.IO) {

        executeRequest(
            Request.Builder()
                .url(url)
                .apply {
                    headers.forEach { (key, value) ->
                        header(key, value)
                    }
                }
                .get()
                .build()
        )
    }

    /**
     * Realiza una petición POST con JSON.
     */
    suspend fun postJson(
        url: String,
        json: JSONObject,
        headers: Map<String, String> = emptyMap()
    ): NetworkResponse = withContext(Dispatchers.IO) {

        val body = json.toString().toRequestBody(
            "application/json; charset=utf-8".toMediaType()
        )

        val request = Request.Builder()
            .url(url)
            .apply {
                headers.forEach { (key, value) ->
                    header(key, value)
                }
            }
            .post(body)
            .build()

        executeRequest(request)
    }

    /**
     * Ejecuta una petición HTTP y controla sus errores.
     */
    private fun executeRequest(
        request: Request
    ): NetworkResponse {

        return try {
            client.newCall(request).execute().use { response ->

                val responseBody = response.body?.string().orEmpty()

                NetworkResponse(
                    success = response.isSuccessful,
                    statusCode = response.code,
                    body = responseBody,
                    error = if (response.isSuccessful) {
                        null
                    } else {
                        "Error HTTP ${response.code}"
                    }
                )
            }

        } catch (e: IOException) {
            NetworkResponse(
                success = false,
                statusCode = 0,
                body = "",
                error = e.message ?: "Error de conexión."
            )

        } catch (e: Exception) {
            NetworkResponse(
                success = false,
                statusCode = 0,
                body = "",
                error = e.message ?: "Error inesperado."
            )
        }
    }

    /**
     * Cancela las conexiones pendientes.
     */
    fun cancelAll() {
        client.dispatcher.cancelAll()
    }

    /**
     * Libera los recursos del cliente HTTP.
     */
    fun shutdown() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }
}
