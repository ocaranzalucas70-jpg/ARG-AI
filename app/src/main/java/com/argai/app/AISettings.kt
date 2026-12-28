
package com.argai.app

import android.content.Context
import java.util.Locale

/**
 * Configuración central de proveedores de ARG AI.
 *
 * Las claves API se cifran con Android Keystore y se guardan
 * en preferencias privadas del dispositivo.
 */
object AISettings {

    private const val PREFERENCES_NAME = "arg_ai_provider_settings"
    private const val SELECTED_PROVIDER_KEY = "selected_provider"
    private const val API_KEY_PREFIX = "api_key_"

    enum class ProviderStatus {
        AVAILABLE,
        NOT_CONFIGURED
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFERENCES_NAME,
            Context.MODE_PRIVATE
        )

    private fun apiKeyPreference(type: AIProviderType): String {
        return API_KEY_PREFIX + type.name.lowercase(Locale.ROOT)
    }

    /**
     * Guarda una API key cifrada localmente.
     */
    fun saveApiKey(
        context: Context,
        type: AIProviderType,
        apiKey: String
    ) {
        val normalizedKey = apiKey.trim()
        require(normalizedKey.isNotEmpty()) {
            "La API Key de ${type.displayName} está vacía."
        }

        val encryptedKey = SecurityManager.encrypt(normalizedKey)
        preferences(context).edit()
            .putString(apiKeyPreference(type), encryptedKey)
            .apply()
    }

    /**
     * Recupera y descifra la API key guardada para el proveedor.
     */
    fun getApiKey(
        context: Context,
        type: AIProviderType
    ): String? {
        val encryptedKey = preferences(context)
            .getString(apiKeyPreference(type), null)
            ?: return null

        return SecurityManager.decrypt(encryptedKey)
    }

    /**
     * Selecciona y persiste el proveedor activo.
     */
    @Synchronized
    fun selectProvider(
        context: Context,
        type: AIProviderType
    ): Boolean {
        val selected = AIEngine.selectProvider(type)

        if (selected) {
            preferences(context).edit()
                .putString(SELECTED_PROVIDER_KEY, type.name)
                .apply()
        }

        return selected
    }

    /**
     * Recupera el proveedor previamente seleccionado.
     */
    fun getSelectedProvider(context: Context): AIProviderType {
        val savedName = preferences(context)
            .getString(SELECTED_PROVIDER_KEY, null)

        return AIProviderType.values()
            .firstOrNull { it.name == savedName }
            ?: AIProviderType.OPENAI
    }

    /**
     * Registra un proveedor individual.
     */
    @Synchronized
    fun registerProvider(provider: AIModelProvider) {
        AIEngine.registerProvider(provider)
    }

    /**
     * Registra varios proveedores.
     */
    @Synchronized
    fun registerProviders(
        providers: List<AIModelProvider>
    ) {
        AIEngine.registerProviders(providers)
    }

    /**
     * Selecciona el proveedor activo.
     */
    @Synchronized
    fun selectProvider(type: AIProviderType): Boolean {
        return AIEngine.selectProvider(type)
    }

    /**
     * Comprueba si un proveedor está configurado.
     */
    fun getProviderStatus(
        type: AIProviderType
    ): ProviderStatus {
        return if (AIEngine.isProviderAvailable(type)) {
            ProviderStatus.AVAILABLE
        } else {
            ProviderStatus.NOT_CONFIGURED
        }
    }

    /**
     * Devuelve los proveedores disponibles.
     */
    fun getAvailableProviders(): List<AIProviderType> {
        return AIEngine.getAvailableProviders()
    }

    /**
     * Devuelve el proveedor actualmente seleccionado.
     */
    fun getSelectedProvider(): AIProviderType {
        return AIEngine.selectedProvider
    }

    /**
     * Desconecta un proveedor.
     */
    @Synchronized
    fun disconnectProvider(type: AIProviderType) {
        AIEngine.unregisterProvider(type)
    }

    /**
     * Comprueba si existe al menos un proveedor conectado.
     */
    fun hasConfiguredProviders(): Boolean {
        return AIEngine.getAvailableProviders().isNotEmpty()
    }

    /**
     * Desconecta todos los proveedores.
     */
    @Synchronized
    fun disconnectAll() {
        AIEngine.getAvailableProviders().forEach { type ->
            AIEngine.unregisterProvider(type)
        }
    }
}
