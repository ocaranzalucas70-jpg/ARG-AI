
package com.argai.app

enum class AIProviderType {
    OPENAI,
    GEMINI,
    DEEPSEEK,
    GROK,
    MISTRAL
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

        if (!providers.containsKey(type)) {
            return false
        }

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

        if (message.isBlank()) {
            return AIResponse(
                text = "",
                provider = selectedProvider,
                success = false,
                error = "El mensaje está vacío."
            )
        }

        val provider = synchronized(this) {
            providers[selectedProvider]
        }

        if (provider == null) {
            return AIResponse(
                text = "",
                provider = selectedProvider,
                success = false,
                error = "El proveedor ${selectedProvider.name} todavía no está configurado."
            )
        }

        return try {

            val response = provider.generate(
                AIRequest(
                    message = message,
                    conversationId = conversationId
                )
            )

            if (response.success) {
                response
            } else {
                response
            }

        } catch (e: Exception) {

            AIResponse(
                text = "",
                provider = selectedProvider,
                success = false,
                error = e.message
                    ?: "Error desconocido al conectar con la IA."
            )
        }
    }
}
