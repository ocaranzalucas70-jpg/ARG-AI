
package com.argai.app

enum class AIProviderType(
    val displayName: String
) {
    OPENAI("OpenAI"),
    GEMINI("Google Gemini"),
    DEEPSEEK("DeepSeek"),
    GROK("Grok"),
    MISTRAL("Mistral")
}

data class AIRequest(
    val message: String,
    val conversationId: String? = null
)

data class AIResponse(
    val text: String,
    val provider: AIProviderType,
    val success: Boolean,
    val error: String? = null
)

interface AIModelProvider {

    val type: AIProviderType

    suspend fun generate(
        request: AIRequest
    ): AIResponse
}

object AIEngine {

    private val providers =
        mutableMapOf<AIProviderType, AIModelProvider>()

    @Volatile
    var selectedProvider: AIProviderType =
        AIProviderType.OPENAI
        private set

    /**
     * Registra un proveedor de IA.
     */
    @Synchronized
    fun registerProvider(
        provider: AIModelProvider
    ) {
        providers[provider.type] = provider
    }

    /**
     * Registra varios proveedores.
     */
    @Synchronized
    fun registerProviders(
        newProviders: List<AIModelProvider>
    ) {
        newProviders.forEach { provider ->
            providers[provider.type] = provider
        }
    }

    /**
     * Elimina un proveedor.
     */
    @Synchronized
    fun unregisterProvider(
        type: AIProviderType
    ) {
        providers.remove(type)
    }

    /**
     * Selecciona el proveedor activo.
     */
    @Synchronized
    fun selectProvider(
        type: AIProviderType
    ): Boolean {
        selectedProvider = type
        return true
    }

    /**
     * Comprueba si un proveedor está registrado.
     */
    @Synchronized
    fun isProviderAvailable(
        type: AIProviderType
    ): Boolean {
        return providers.containsKey(type)
    }

    /**
     * Obtiene todos los proveedores disponibles.
     */
    @Synchronized
    fun getAvailableProviders(): List<AIProviderType> {
        return providers.keys.toList()
    }

    /**
     * Envía un mensaje al proveedor seleccionado.
     */
    suspend fun sendMessage(
        message: String,
        conversationId: String? = null
    ): AIResponse {
        val selectedType = synchronized(this) {
            selectedProvider
        }

        if (message.isBlank()) {
            return AIResponse(
                text = "",
                provider = selectedType,
                success = false,
                error = "El mensaje está vacío."
            )
        }

        val provider = synchronized(this) {
            providers[selectedType]
        }

        if (provider == null) {
            return AIResponse(
                text = "",
                provider = selectedType,
                success = false,
                error = "Falta configurar la API Key de ${selectedType.displayName}."
            )
        }

        return try {
            val response = provider.generate(
                AIRequest(
                    message = message,
                    conversationId = conversationId
                )
            )

            when {
                response.provider != selectedType -> AIResponse(
                    text = "",
                    provider = selectedType,
                    success = false,
                    error = "El proveedor seleccionado (${selectedType.displayName}) recibió una respuesta de ${response.provider.displayName}."
                )

                response.success && response.text.isBlank() -> AIResponse(
                    text = "",
                    provider = selectedType,
                    success = false,
                    error = "${selectedType.displayName} devolvió una respuesta vacía."
                )

                !response.success && response.error.isNullOrBlank() -> response.copy(
                    error = "${selectedType.displayName} no pudo generar una respuesta."
                )

                else -> response
            }
        } catch (e: Exception) {
            AIResponse(
                text = "",
                provider = selectedType,
                success = false,
                error = e.message
                    ?: "Error desconocido al conectar con ${selectedType.displayName}."
            )
        }
    }
}
