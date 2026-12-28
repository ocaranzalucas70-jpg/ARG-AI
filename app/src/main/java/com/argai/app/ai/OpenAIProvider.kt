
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

class OpenAIProvider(
    private val apiKey: String,
    override val modelName: String = "gpt-4o-mini"
) : BaseAIProvider() {

    override val type = AIProviderType.OPENAI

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
                error = "Falta configurar la API Key de OpenAI."
            )
        }

        try {
            val json = JSONObject().apply {
                put("model", modelName)
                put("input", request.message)
            }

            val body = json.toString().toRequestBody(
                "application/json".toMediaType()
            )

            val httpRequest = Request.Builder()
                .url("https://api.openai.com/v1/responses")
                .addHeader(
                    "Authorization",
                    "Bearer $apiKey"
                )
                .addHeader(
                    "Content-Type",
                    "application/json"
                )
                .post(body)
                .build()

            client.newCall(httpRequest).execute().use { response ->

                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "OpenAI HTTP ${response.code}: " +
                            responseBody.ifBlank { "respuesta vacía" }
                    )
                }

                if (responseBody.isBlank()) {
                    return@withContext AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "OpenAI devolvió un cuerpo HTTP vacío."
                    )
                }

                val result = JSONObject(responseBody)
                val output = result.optJSONArray("output")

                val textResult = StringBuilder()

                if (output != null) {
                    for (i in 0 until output.length()) {
                        val item = output.optJSONObject(i)
                            ?: continue

                        val content = item.optJSONArray("content")
                            ?: continue

                        for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j)
                                ?: continue

                            if (part.optString("type") == "output_text") {
                                textResult.append(
                                    part.optString("text")
                                )
                            }
                        }
                    }
                }

                val answer = textResult.toString()

                if (answer.isBlank()) {
                    AIResponse(
                        text = "",
                        provider = type,
                        success = false,
                        error = "OpenAI no devolvió texto en la respuesta."
                    )
                } else {
                    AIResponse(
                        text = answer,
                        provider = type,
                        success = true
                    )
                }
            }

        } catch (e: Exception) {
            AIResponse(
                text = "",
                provider = type,
                success = false,
                error = e.message ?: "Error de conexión con OpenAI."
            )
        }
    }
}
