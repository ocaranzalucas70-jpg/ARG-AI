
package com.argai.app

object ChatMemory {

    data class MemoryEntry(
        val role: String,
        val content: String
    )

    private const val MAX_MESSAGES = 30
    private const val MAX_MESSAGE_LENGTH = 6000

    private val memories =
        mutableMapOf<String, MutableList<MemoryEntry>>()

    /**
     * Agrega un mensaje a la memoria de una conversación.
     */
    @Synchronized
    fun add(
        conversationId: String,
        role: String,
        content: String
    ) {
        if (conversationId.isBlank() || content.isBlank()) return

        val validRole = when (role.lowercase()) {
            "user", "assistant", "system" -> role.lowercase()
            else -> return
        }

        val safeContent = content.take(MAX_MESSAGE_LENGTH)

        val history = memories.getOrPut(conversationId) {
            mutableListOf()
        }

        history.add(
            MemoryEntry(
                role = validRole,
                content = safeContent
            )
        )

        while (history.size > MAX_MESSAGES) {
            history.removeAt(0)
        }
    }

    /**
     * Recupera el contexto de una conversación.
     */
    @Synchronized
    fun getHistory(
        conversationId: String
    ): List<MemoryEntry> {
        return memories[conversationId]?.toList() ?: emptyList()
    }

    /**
     * Devuelve los últimos mensajes.
     */
    @Synchronized
    fun getRecent(
        conversationId: String,
        limit: Int = 10
    ): List<MemoryEntry> {
        if (limit <= 0) return emptyList()

        return memories[conversationId]
            ?.takeLast(limit)
            ?: emptyList()
    }

    /**
     * Construye un contexto textual para la IA.
     */
    @Synchronized
    fun buildContext(
        conversationId: String,
        limit: Int = 15
    ): String {
        return getRecent(conversationId, limit)
            .joinToString("\n\n") { entry ->
                val speaker = when (entry.role) {
                    "user" -> "Usuario"
                    "assistant" -> "ARG AI"
                    else -> "Sistema"
                }

                "$speaker: ${entry.content}"
            }
    }

    /**
     * Recupera el contexto desde el historial persistente.
     */
    fun restoreFromHistory(
        context: android.content.Context,
        conversationId: String,
        limit: Int = MAX_MESSAGES
    ) {
        val conversation = ConversationManager.getConversation(
            context,
            conversationId
        ) ?: return

        synchronized(this) {
            memories[conversationId] = conversation.messages
                .takeLast(limit.coerceAtLeast(0))
                .map { message ->
                    MemoryEntry(
                        role = if (message.isUser) "user" else "assistant",
                        content = message.text
                    )
                }
                .toMutableList()
        }
    }

    /**
     * Elimina la memoria de una conversación.
     */
    @Synchronized
    fun clear(conversationId: String) {
        memories.remove(conversationId)
    }

    /**
     * Elimina toda la memoria temporal.
     */
    @Synchronized
    fun clearAll() {
        memories.clear()
    }

    @Synchronized
    fun hasMemory(conversationId: String): Boolean {
        return !memories[conversationId].isNullOrEmpty()
    }
}
