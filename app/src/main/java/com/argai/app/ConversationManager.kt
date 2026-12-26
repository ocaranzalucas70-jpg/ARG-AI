
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ConversationManager {

    private const val PREFS = "arg_ai_conversations"
    private const val KEY_CONVERSATIONS = "conversations"

    data class Message(
        val id: String = UUID.randomUUID().toString(),
        val text: String,
        val isUser: Boolean,
        val timestamp: Long = System.currentTimeMillis(),
        val provider: String? = null
    )

    data class Conversation(
        val id: String,
        val title: String,
        val createdAt: Long,
        val updatedAt: Long,
        val messages: List<Message>
    )

    private val conversations =
        linkedMapOf<String, Conversation>()

    private var loaded = false

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return

        val prefs = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

        val raw = prefs.getString(KEY_CONVERSATIONS, "[]")

        try {
            val array = JSONArray(raw)

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val messagesArray = item.optJSONArray("messages")
                    ?: JSONArray()

                val messages = mutableListOf<Message>()

                for (j in 0 until messagesArray.length()) {
                    val msg = messagesArray.getJSONObject(j)

                    messages.add(
                        Message(
                            id = msg.optString("id"),
                            text = msg.optString("text"),
                            isUser = msg.optBoolean("isUser"),
                            timestamp = msg.optLong("timestamp"),
                            provider = msg.optString("provider")
                                .takeIf { it.isNotBlank() }
                        )
                    )
                }

                val id = item.optString("id")

                if (id.isNotBlank()) {
                    conversations[id] = Conversation(
                        id = id,
                        title = item.optString("title", "Nueva conversación"),
                        createdAt = item.optLong("createdAt"),
                        updatedAt = item.optLong("updatedAt"),
                        messages = messages
                    )
                }
            }
        } catch (_: Exception) {
            conversations.clear()
        }

        loaded = true
    }

    @Synchronized
    private fun save(context: Context) {
        val array = JSONArray()

        conversations.values.forEach { conversation ->
            val item = JSONObject()

            item.put("id", conversation.id)
            item.put("title", conversation.title)
            item.put("createdAt", conversation.createdAt)
            item.put("updatedAt", conversation.updatedAt)

            val messages = JSONArray()

            conversation.messages.forEach { message ->
                val msg = JSONObject()

                msg.put("id", message.id)
                msg.put("text", message.text)
                msg.put("isUser", message.isUser)
                msg.put("timestamp", message.timestamp)
                msg.put("provider", message.provider ?: "")

                messages.put(msg)
            }

            item.put("messages", messages)
            array.put(item)
        }

        context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).edit()
            .putString(KEY_CONVERSATIONS, array.toString())
            .apply()
    }

    @Synchronized
    fun createConversation(
        context: Context,
        title: String = "Nueva conversación"
    ): Conversation {
        load(context)

        val now = System.currentTimeMillis()

        val conversation = Conversation(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            messages = emptyList()
        )

        conversations[conversation.id] = conversation
        save(context)

        return conversation
    }

    @Synchronized
    fun addMessage(
        context: Context,
        conversationId: String,
        text: String,
        isUser: Boolean,
        provider: String? = null
    ): Boolean {
        load(context)

        val conversation = conversations[conversationId]
            ?: return false

        val message = Message(
            text = text,
            isUser = isUser,
            provider = provider
        )

        val updatedMessages =
            conversation.messages + message

        val updatedTitle =
            if (conversation.messages.isEmpty() && isUser) {
                text.take(40).ifBlank { "Nueva conversación" }
            } else {
                conversation.title
            }

        conversations[conversationId] = conversation.copy(
            title = updatedTitle,
            updatedAt = message.timestamp,
            messages = updatedMessages
        )

        save(context)
        return true
    }

    @Synchronized
    fun getConversation(
        context: Context,
        conversationId: String
    ): Conversation? {
        load(context)
        return conversations[conversationId]
    }

    @Synchronized
    fun getAllConversations(
        context: Context
    ): List<Conversation> {
        load(context)
        return conversations.values.sortedByDescending {
            it.updatedAt
        }
    }

    @Synchronized
    fun deleteConversation(
        context: Context,
        conversationId: String
    ): Boolean {
        load(context)

        val removed = conversations.remove(conversationId) != null

        if (removed) save(context)

        return removed
    }

    @Synchronized
    fun clearHistory(context: Context) {
        load(context)
        conversations.clear()
        save(context)
    }
}
