
package com.argai.app.ai

import com.argai.app.AIProviderType
import com.argai.app.AIRequest
import com.argai.app.AIResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MistralProvider(
    private val apiKey: String,
    override val modelName: String = "mistral-small-latest"
) : BaseAIProvider() {

    override val type = AIProviderType.MISTRAL

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun executeRequest(
        request: AIRequest
    ): AIResponse = withContext(Dispatchers.IO) {

        if (apiKey.isBlank()) {
            return@withContext AIResponse(
                text = "",
                provider = type,
                success = false,
                error = "Falta configurar la API Key de Mistral."
            )
        }

        try {
            val json = JSONObject().apply {
                put("model", modelName)
                put(
                    "messages",
                    org.json.JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", request.message)
                        }
                    )
                )
                put("stream", false)
            }

            val body = json.toString().toRequestBody(
                "application/json".toMediaType()
            )

            val httpRequest = Request.Builder()
                .url("https://api.mistral.ai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            client.newCall(httpRequest).execute().use { response ->

                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "Mistral HTTP ${response.code}: " +
                            responseBody.ifBlank { "respuesta vacía" }
                    )
                }

                if (responseBody.isBlank()) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "Mistral devolvió un cuerpo HTTP vacío."
                    )
                }

                val result = JSONObject(responseBody)
                val choices = result.optJSONArray("choices")

                val answer = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()

                AIResponse(
                    text = answer,
                    provider = type,
                    success = answer.isNotBlank(),
                    error = if (answer.isBlank()) {
                        "Mistral no devolvió una respuesta."
                    } else null
                )
            }

        } catch (e: Exception) {
            AIResponse(
                text = "",
                provider = type,
                success = false,
                error = e.message ?: "Error de conexión con Mistral."
            )
        }
    }
}
