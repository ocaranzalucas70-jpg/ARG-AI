
package com.argai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String = "",
    val source: String = ""
)

data class WebSearchResponse(
    val query: String,
    val results: List<WebSearchResult>,
    val success: Boolean,
    val error: String? = null
)

object WebSearchManager {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var endpoint: String? = null

    @Volatile
    private var apiToken: String? = null

    fun configure(
        searchEndpoint: String,
        token: String? = null
    ) {
        endpoint = searchEndpoint.trim()
        apiToken = token?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun isConfigured(): Boolean {
        return !endpoint.isNullOrBlank()
    }

    suspend fun search(
        query: String,
        limit: Int = 10
    ): WebSearchResponse = withContext(Dispatchers.IO) {

        val cleanQuery = query.trim()

        if (cleanQuery.isEmpty()) {
            return@withContext WebSearchResponse(
                query,
                emptyList(),
                false,
                "La búsqueda está vacía."
            )
        }

        val configuredEndpoint = endpoint

        if (configuredEndpoint.isNullOrBlank()) {
            return@withContext WebSearchResponse(
                cleanQuery,
                emptyList(),
                false,
                "Primero debes configurar un proveedor de búsqueda."
            )
        }

        try {
            val url = Uri.parse(configuredEndpoint)
                .buildUpon()
                .appendQueryParameter("q", cleanQuery)
                .appendQueryParameter(
                    "limit",
                    limit.coerceIn(1, 20).toString()
                )
                .build()
                .toString()

            val requestBuilder = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")

            apiToken?.let {
                requestBuilder.header("Authorization", "Bearer $it")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->

                if (!response.isSuccessful) {
                    return@withContext WebSearchResponse(
                        cleanQuery,
                        emptyList(),
                        false,
                        "Error HTTP: ${response.code}"
                    )
                }

                val body = response.body?.string()

                    ?: return@withContext WebSearchResponse(
                        cleanQuery,
                        emptyList(),
                        false,
                        "El servidor no devolvió contenido."
                    )

                val json = JSONObject(body)

                val array = json.optJSONArray("results")
                    ?: json.optJSONArray("items")
                    ?: JSONArray()

                val results = mutableListOf<WebSearchResult>()

                for (i in 0 until minOf(array.length(), 20)) {
                    val item = array.optJSONObject(i) ?: continue

                    val title = item.optString("title")
                    val link = item.optString("url")
                        .ifBlank { item.optString("link") }

                    if (title.isBlank() || !isValidHttpUrl(link)) {
                        continue
                    }

                    results.add(
                        WebSearchResult(
                            title = title,
                            url = link,
                            snippet = item.optString("snippet")
                                .ifBlank {
                                    item.optString("description")
                                },
                            source = item.optString("source")
                        )
                    )
                }

                WebSearchResponse(
                    query = cleanQuery,
                    results = results,
                    success = true
                )
            }

        } catch (e: IOException) {
            WebSearchResponse(
                cleanQuery,
                emptyList(),
                false,
                "Error de conexión: ${e.message}"
            )
        } catch (e: Exception) {
            WebSearchResponse(
                cleanQuery,
                emptyList(),
                false,
                "Error de búsqueda: ${e.message}"
            )
        }
    }

    fun openResult(
        context: Context,
        result: WebSearchResult
    ): Boolean {
        if (!isValidHttpUrl(result.url)) return false

        return try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(result.url)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearConfiguration() {
        endpoint = null
        apiToken = null
    }

    private fun isValidHttpUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value)
            uri.scheme in listOf("http", "https") &&
                !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
