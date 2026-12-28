
package com.argai.app.ai

import com.argai.app.AIProviderType
import com.argai.app.AIRequest
import com.argai.app.AIResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiProvider(
    private val apiKey: String,
    override val modelName: String = "gemini-2.5-flash"
) : BaseAIProvider() {

    override val type = AIProviderType.GEMINI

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
                error = "Falta configurar la API Key de Gemini."
            )
        }

        try {
            val json = JSONObject().apply {
                put(
                    "contents",
                    org.json.JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                org.json.JSONArray().put(
                                    JSONObject().put(
                                        "text",
                                        request.message
                                    )
                                )
                            )
                        }
                    )
                )
            }

            val body = json.toString().toRequestBody(
                "application/json".toMediaType()
            )

            val httpRequest = Request.Builder()
                .url(
                    "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
                )
                .addHeader("Content-Type", "application/json")
                .addHeader("x-goog-api-key", apiKey)
                .post(body)
                .build()

            client.newCall(httpRequest).execute().use { response ->

                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "Gemini HTTP ${response.code}: " +
                            responseBody.ifBlank { "respuesta vacía" }
                    )
                }

                if (responseBody.isBlank()) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "Gemini devolvió un cuerpo HTTP vacío."
                    )
                }

                val result = JSONObject(responseBody)
                val candidates = result.optJSONArray("candidates")

                val answer = StringBuilder()

                if (candidates != null && candidates.length() > 0) {
                    val content = candidates
                        .optJSONObject(0)
                        ?.optJSONObject("content")

                    val parts = content?.optJSONArray("parts")

                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.optJSONObject(i)
                            answer.append(
                                part?.optString("text", "").orEmpty()
                            )
                        }
                    }
                }

                AIResponse(
                    text = answer.toString(),
                    provider = type,
                    success = answer.isNotBlank(),
                    error = if (answer.isBlank()) {
                        "Gemini no devolvió una respuesta."
                    } else null
                )
            }

        } catch (e: Exception) {
            AIResponse(
                text = "",
                provider = type,
                success = false,
                error = e.message ?: "Error de conexión con Gemini."
            )
        }
    }
}
