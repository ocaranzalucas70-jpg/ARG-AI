
package com.argai.app

import android.content.Context

object AppSettings {

    private const val PREFS_NAME = "arg_ai_app_settings"

    private const val KEY_LANGUAGE = "language"
    private const val KEY_VOICE_ENABLED = "voice_enabled"
    private const val KEY_NOTIFICATIONS = "notifications_enabled"
    private const val KEY_AUTO_SPEAK = "auto_speak"
    private const val KEY_VIBRATION = "vibration_enabled"
    private const val KEY_SAVE_HISTORY = "save_history"
    private const val KEY_STREAMING = "streaming_enabled"
    private const val KEY_CONFIRM_ACTIONS = "confirm_actions"

    data class Settings(
        val language: String = "es",
        val voiceEnabled: Boolean = true,
        val notificationsEnabled: Boolean = true,
        val autoSpeak: Boolean = false,
        val vibrationEnabled: Boolean = true,
        val saveHistory: Boolean = true,
        val streamingEnabled: Boolean = true,
        val confirmActions: Boolean = true
    )

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    /**
     * Recupera todas las preferencias.
     */
    fun getSettings(context: Context): Settings {
        val prefs = preferences(context)

        return Settings(
            language = prefs.getString(
                KEY_LANGUAGE, "es"
            ) ?: "es",

            voiceEnabled = prefs.getBoolean(
                KEY_VOICE_ENABLED, true
            ),

            notificationsEnabled = prefs.getBoolean(
                KEY_NOTIFICATIONS, true
            ),

            autoSpeak = prefs.getBoolean(
                KEY_AUTO_SPEAK, false
            ),

            vibrationEnabled = prefs.getBoolean(
                KEY_VIBRATION, true
            ),

            saveHistory = prefs.getBoolean(
                KEY_SAVE_HISTORY, true
            ),

            streamingEnabled = prefs.getBoolean(
                KEY_STREAMING, true
            ),

            confirmActions = prefs.getBoolean(
                KEY_CONFIRM_ACTIONS, true
            )
        )
    }

    /**
     * Guarda todas las preferencias.
     */
    fun saveSettings(
        context: Context,
        settings: Settings
    ) {
        preferences(context).edit()
            .putString(KEY_LANGUAGE, settings.language)
            .putBoolean(KEY_VOICE_ENABLED, settings.voiceEnabled)
            .putBoolean(KEY_NOTIFICATIONS, settings.notificationsEnabled)
            .putBoolean(KEY_AUTO_SPEAK, settings.autoSpeak)
            .putBoolean(KEY_VIBRATION, settings.vibrationEnabled)
            .putBoolean(KEY_SAVE_HISTORY, settings.saveHistory)
            .putBoolean(KEY_STREAMING, settings.streamingEnabled)
            .putBoolean(KEY_CONFIRM_ACTIONS, settings.confirmActions)
            .apply()
    }

    /**
     * Cambia una preferencia sin modificar las demás.
     */
    fun update(
        context: Context,
        transform: (Settings) -> Settings
    ) {
        val current = getSettings(context)
        val updated = transform(current)
        saveSettings(context, updated)
    }

    fun setLanguage(context: Context, language: String) {
        if (language !in listOf("es", "en", "pt")) return

        update(context) {
            it.copy(language = language)
        }
    }

    fun setVoiceEnabled(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(voiceEnabled = enabled)
        }
    }

    fun setNotificationsEnabled(
        context: Context,
        enabled: Boolean
    ) {
        update(context) {
            it.copy(notificationsEnabled = enabled)
        }
    }

    fun setAutoSpeak(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(autoSpeak = enabled)
        }
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(vibrationEnabled = enabled)
        }
    }

    fun setSaveHistory(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(saveHistory = enabled)
        }
    }

    fun setStreamingEnabled(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(streamingEnabled = enabled)
        }
    }

    fun setConfirmActions(context: Context, enabled: Boolean) {
        update(context) {
            it.copy(confirmActions = enabled)
        }
    }

    /**
     * Restaura las preferencias originales.
     */
    fun reset(context: Context) {
        preferences(context).edit().clear().apply()
    }
}
