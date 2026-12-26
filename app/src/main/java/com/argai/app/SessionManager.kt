
package com.argai.app

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

data class AISession(
    val sessionId: String,
    val createdAt: Long,
    val lastActivityAt: Long,
    val expiresAt: Long,
    val active: Boolean
)

object SessionManager {

    private const val PREFS_NAME = "arg_ai_sessions"

    private const val KEY_SESSION_ID = "session_id"
    private const val KEY_CREATED_AT = "created_at"
    private const val KEY_LAST_ACTIVITY = "last_activity"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_ACTIVE = "active"

    private const val DEFAULT_SESSION_DURATION =
        30L * 60L * 1000L

    private lateinit var preferences: SharedPreferences

    @Volatile
    private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return

        preferences = context.applicationContext
            .getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )

        initialized = true
    }

    private fun requireInitialized() {
        check(initialized) {
            "SessionManager debe inicializarse primero."
        }
    }

    /**
     * Inicia una nueva sesión.
     */
    @Synchronized
    fun startSession(
        durationMillis: Long = DEFAULT_SESSION_DURATION
    ): AISession {
        requireInitialized()

        require(durationMillis > 0) {
            "La duración debe ser mayor que cero."
        }

        val now = System.currentTimeMillis()

        val session = AISession(
            sessionId = UUID.randomUUID().toString(),
            createdAt = now,
            lastActivityAt = now,
            expiresAt = now + durationMillis,
            active = true
        )

        saveSession(session)

        return session
    }

    /**
     * Recupera la sesión activa si todavía es válida.
     */
    @Synchronized
    fun getCurrentSession(): AISession? {
        requireInitialized()

        val sessionId = preferences.getString(
            KEY_SESSION_ID,
            null
        ) ?: return null

        val session = AISession(
            sessionId = sessionId,
            createdAt = preferences.getLong(KEY_CREATED_AT, 0L),
            lastActivityAt = preferences.getLong(KEY_LAST_ACTIVITY, 0L),
            expiresAt = preferences.getLong(KEY_EXPIRES_AT, 0L),
            active = preferences.getBoolean(KEY_ACTIVE, false)
        )

        if (!session.active ||
            System.currentTimeMillis() >= session.expiresAt
        ) {
            endSession()
            return null
        }

        return session
    }

    /**
     * Actualiza la actividad y renueva la expiración.
     */
    @Synchronized
    fun refreshSession(
        durationMillis: Long = DEFAULT_SESSION_DURATION
    ): AISession? {
        requireInitialized()

        require(durationMillis > 0) {
            "La duración debe ser mayor que cero."
        }

        val current = getCurrentSession() ?: return null
        val now = System.currentTimeMillis()

        val updated = current.copy(
            lastActivityAt = now,
            expiresAt = now + durationMillis
        )

        saveSession(updated)

        return updated
    }

    /**
     * Finaliza la sesión actual.
     */
    @Synchronized
    fun endSession() {
        requireInitialized()

        preferences.edit()
            .putBoolean(KEY_ACTIVE, false)
            .remove(KEY_SESSION_ID)
            .remove(KEY_CREATED_AT)
            .remove(KEY_LAST_ACTIVITY)
            .remove(KEY_EXPIRES_AT)
            .apply()
    }

    /**
     * Comprueba si existe una sesión válida.
     */
    fun isSessionActive(): Boolean {
        return getCurrentSession() != null
    }

    /**
     * Devuelve el tiempo restante en milisegundos.
     */
    fun getRemainingTime(): Long {
        val session = getCurrentSession() ?: return 0L

        return (session.expiresAt - System.currentTimeMillis())
            .coerceAtLeast(0L)
    }

    /**
     * Guarda la sesión en almacenamiento privado.
     */
    private fun saveSession(session: AISession) {
        preferences.edit()
            .putString(KEY_SESSION_ID, session.sessionId)
            .putLong(KEY_CREATED_AT, session.createdAt)
            .putLong(KEY_LAST_ACTIVITY, session.lastActivityAt)
            .putLong(KEY_EXPIRES_AT, session.expiresAt)
            .putBoolean(KEY_ACTIVE, session.active)
            .apply()
    }
}
