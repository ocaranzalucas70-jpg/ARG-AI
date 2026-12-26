
package com.argai.app

/**
 * Configuración central de proveedores de ARG AI.
 *
 * Las claves API no se guardan aquí.
 * Los proveedores se registran en memoria y pueden conectarse
 * mediante claves obtenidas de un backend seguro.
 */
object AISettings {

    enum class ProviderStatus {
        AVAILABLE,
        NOT_CONFIGURED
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
