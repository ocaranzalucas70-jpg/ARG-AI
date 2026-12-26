
package com.argai.app

import com.argai.app.ai.OpenAIProvider
import com.argai.app.ai.GeminiProvider
import com.argai.app.ai.DeepSeekProvider
import com.argai.app.ai.GrokProvider
import com.argai.app.ai.MistralProvider

/**
 * Fábrica central de proveedores de inteligencia artificial.
 *
 * Las claves se reciben en memoria.
 * No se guardan en archivos ni preferencias.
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

    fun configure(keys: APIKeys): SetupResult {

        val connected = mutableListOf<AIProviderType>()
        val missing = mutableListOf<AIProviderType>()
        val errors = mutableListOf<String>()

        val providers = listOf(
            Triple(AIProviderType.OPENAI, keys.openAI) {
                OpenAIProvider(keys.openAI!!)
            },
            Triple(AIProviderType.GEMINI, keys.gemini) {
                GeminiProvider(keys.gemini!!)
            },
            Triple(AIProviderType.DEEPSEEK, keys.deepSeek) {
                DeepSeekProvider(keys.deepSeek!!)
            },
            Triple(AIProviderType.GROK, keys.grok) {
                GrokProvider(keys.grok!!)
            },
            Triple(AIProviderType.MISTRAL, keys.mistral) {
                MistralProvider(keys.mistral!!)
            }
        )

        providers.forEach { (type, key, createProvider) ->

            if (key.isNullOrBlank()) {
                missing.add(type)
                return@forEach
            }

            try {
                val provider = createProvider()

                require(provider.type == type) {
                    "El tipo del proveedor no coincide."
                }

                AISettings.registerProvider(provider)
                connected.add(type)

            } catch (e: Exception) {
                errors.add(
                    "${type.name}: ${e.message ?: "Error de configuración"}"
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
