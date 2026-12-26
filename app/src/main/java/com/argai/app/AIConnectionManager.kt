
package com.argai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AIConnectionManager {

    enum class ConnectionState {
        CONNECTED,
        DISCONNECTED,
        CHECKING,
        ERROR
    }

    data class ConnectionInfo(
        val provider: AIProviderType,
        val state: ConnectionState,
        val message: String
    )

    private val states =
        mutableMapOf<AIProviderType, ConnectionInfo>()

    @Synchronized
    fun getStatus(type: AIProviderType): ConnectionInfo {
        return states[type] ?: ConnectionInfo(
            provider = type,
            state = if (AISettings.getProviderStatus(type) ==
                AISettings.ProviderStatus.AVAILABLE
            ) ConnectionState.CONNECTED
            else ConnectionState.DISCONNECTED,
            message = if (AISettings.getProviderStatus(type) ==
                AISettings.ProviderStatus.AVAILABLE
            ) "Proveedor configurado"
            else "Proveedor sin configurar"
        )
    }

    @Synchronized
    fun getAllStatuses(): List<ConnectionInfo> {
        return AIProviderType.values().map { getStatus(it) }
    }

    @Synchronized
    fun updateStatus(
        type: AIProviderType,
        state: ConnectionState,
        message: String
    ) {
        states[type] = ConnectionInfo(
            provider = type,
            state = state,
            message = message
        )
    }

    suspend fun testConnection(
        type: AIProviderType
    ): ConnectionInfo = withContext(Dispatchers.IO) {

        if (!AISettings.getAvailableProviders().contains(type)) {
            val result = ConnectionInfo(
                type,
                ConnectionState.DISCONNECTED,
                "Este proveedor no está configurado."
            )

            updateStatus(type, result.state, result.message)
            return@withContext result
        }

        updateStatus(
            type,
            ConnectionState.CHECKING,
            "Comprobando conexión..."
        )

        try {
            val response = AIEngine.sendMessage(
                message = "Respondé solamente: conexión correcta."
            )

            // Evita confundir la respuesta de otra IA
            // con una prueba del proveedor solicitado.
            if (AISettings.getSelectedProvider() != type) {
                val result = ConnectionInfo(
                    type,
                    ConnectionState.ERROR,
                    "Seleccioná este proveedor antes de probarlo."
                )

                updateStatus(type, result.state, result.message)
                return@withContext result
            }

            val result = if (response.success) {
                ConnectionInfo(
                    type,
                    ConnectionState.CONNECTED,
                    "Conexión comprobada correctamente."
                )
            } else {
                ConnectionInfo(
                    type,
                    ConnectionState.ERROR,
                    response.error ?: "No se pudo conectar."
                )
            }

            updateStatus(type, result.state, result.message)
            result

        } catch (e: Exception) {
            val result = ConnectionInfo(
                type,
                ConnectionState.ERROR,
                e.message ?: "Error de conexión."
            )

            updateStatus(type, result.state, result.message)
            result
        }
    }

    @Synchronized
    fun clearStatus(type: AIProviderType) {
        states.remove(type)
    }

    @Synchronized
    fun clearAllStatuses() {
        states.clear()
    }
}
