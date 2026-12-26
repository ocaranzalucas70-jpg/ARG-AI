
package com.argai.app

import android.content.Context

object ChatSearch {

    data class SearchResult(
        val conversationId: String,
        val conversationTitle: String,
        val messageId: String,
        val messageText: String,
        val isUser: Boolean,
        val timestamp: Long,
        val provider: String?
    )

    /**
     * Busca mensajes en todas las conversaciones.
     */
    fun searchMessages(
        context: Context,
        query: String,
        limit: Int = 100
    ): List<SearchResult> {

        if (query.isBlank() || limit <= 0) {
            return emptyList()
        }

        val normalizedQuery = query.trim()

        val conversations =
            ConversationManager.getAllConversations(context)

        return conversations
            .asSequence()
            .flatMap { conversation ->

                conversation.messages
                    .asSequence()
                    .filter { message ->
                        message.text.contains(
                            normalizedQuery,
                            ignoreCase = true
                        )
                    }
                    .map { message ->
                        SearchResult(
                            conversationId = conversation.id,
                            conversationTitle = conversation.title,
                            messageId = message.id,
                            messageText = message.text,
                            isUser = message.isUser,
                            timestamp = message.timestamp,
                            provider = message.provider
                        )
                    }
            }
            .sortedByDescending { it.timestamp }
            .take(limit)
            .toList()
    }

    /**
     * Busca conversaciones por título.
     */
    fun searchConversations(
        context: Context,
        query: String
    ): List<ConversationManager.Conversation> {

        if (query.isBlank()) return emptyList()

        return ConversationManager
            .getAllConversations(context)
            .filter { conversation ->
                conversation.title.contains(
                    query.trim(),
                    ignoreCase = true
                )
            }
    }

    /**
     * Busca mensajes enviados por el usuario.
     */
    fun searchUserMessages(
        context: Context,
        query: String,
        limit: Int = 100
    ): List<SearchResult> {

        return searchMessages(context, query, limit)
            .filter { it.isUser }
            .take(limit.coerceAtLeast(0))
    }

    /**
     * Busca respuestas de ARG AI.
     */
    fun searchAssistantMessages(
        context: Context,
        query: String,
        limit: Int = 100
    ): List<SearchResult> {

        return searchMessages(context, query, limit)
            .filter { !it.isUser }
            .take(limit.coerceAtLeast(0))
    }

    /**
     * Obtiene todos los mensajes de una conversación
     * que coinciden con una búsqueda.
     */
    fun searchInConversation(
        context: Context,
        conversationId: String,
        query: String
    ): List<SearchResult> {

        if (query.isBlank()) return emptyList()

        val conversation = ConversationManager
            .getConversation(context, conversationId)
            ?: return emptyList()

        return conversation.messages
            .filter { message ->
                message.text.contains(
                    query.trim(),
                    ignoreCase = true
                )
            }
            .map { message ->
                SearchResult(
                    conversationId = conversation.id,
                    conversationTitle = conversation.title,
                    messageId = message.id,
                    messageText = message.text,
                    isUser = message.isUser,
                    timestamp = message.timestamp,
                    provider = message.provider
                )
            }
    }
}
