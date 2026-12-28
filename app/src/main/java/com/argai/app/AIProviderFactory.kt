
package com.argai.app

import android.content.Context
import com.argai.app.ai.OpenAIProvider
import com.argai.app.ai.GeminiProvider
import com.argai.app.ai.DeepSeekProvider
import com.argai.app.ai.GrokProvider
import com.argai.app.ai.MistralProvider

/**
 * Fábrica central de proveedores de inteligencia artificial.
 *
 * Las claves se leen desde AISettings y se registran en memoria.
 */
object AIProviderFactory {

    data class APIKeys(
        val openAI: String? = null,
        val gemini: String? = null,
        val deepSeek: String? = null,
        val grok: String? = null,
        val mistral: String? = null
    )

    data class SetupResult(
        val connected: List<AIProviderType>,
        val missing: List<AIProviderType>,
        val errors: List<String>
    )

    /**
     * Carga las claves cifradas guardadas y registra los proveedores.
     */
    fun configure(context: Context): SetupResult {
        val errors = mutableListOf<String>()

        fun readKey(type: AIProviderType): String? {
            return try {
                AISettings.getApiKey(context, type)
            } catch (_: Exception) {
                errors.add(
                    "No se pudo descifrar la API Key guardada de ${type.displayName}. Volvé a ingresarla."
                )
                null
            }
        }

        val result = configure(
            APIKeys(
                openAI = readKey(AIProviderType.OPENAI),
                gemini = readKey(AIProviderType.GEMINI),
                deepSeek = readKey(AIProviderType.DEEPSEEK),
                grok = readKey(AIProviderType.GROK),
                mistral = readKey(AIProviderType.MISTRAL)
            )
        )

        return result.copy(errors = errors + result.errors)
    }

    fun configure(keys: APIKeys): SetupResult {

        val connected = mutableListOf<AIProviderType>()
        val missing = mutableListOf<AIProviderType>()
        val errors = mutableListOf<String>()

        val keysByProvider = listOf(
            AIProviderType.OPENAI to keys.openAI,
            AIProviderType.GEMINI to keys.gemini,
            AIProviderType.DEEPSEEK to keys.deepSeek,
            AIProviderType.GROK to keys.grok,
            AIProviderType.MISTRAL to keys.mistral
        )

        keysByProvider.forEach { (type, key) ->
            AISettings.disconnectProvider(type)

            if (key.isNullOrBlank()) {
                missing.add(type)
                return@forEach
            }

            try {
                val provider = when (type) {
                    AIProviderType.OPENAI -> OpenAIProvider(key)
                    AIProviderType.GEMINI -> GeminiProvider(key)
                    AIProviderType.DEEPSEEK -> DeepSeekProvider(key)
                    AIProviderType.GROK -> GrokProvider(key)
                    AIProviderType.MISTRAL -> MistralProvider(key)
                }

                require(provider.type == type) {
                    "El tipo del proveedor no coincide."
                }

                AISettings.registerProvider(provider)
                connected.add(type)

            } catch (e: Exception) {
                errors.add(
                    "${type.displayName}: " +
                        (e.message ?: "Error de configuración.")
                )
            }
        }

        return SetupResult(
            connected = connected,
            missing = missing,
            errors = errors
        )
    }

    fun disconnect(type: AIProviderType) {
        AISettings.disconnectProvider(type)
    }

    fun disconnectAll() {
        AISettings.disconnectAll()
    }
}
