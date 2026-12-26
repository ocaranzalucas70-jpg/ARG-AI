
package com.argai.app

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object ThemeManager {

    const val DARK = "dark"
    const val LIGHT = "light"

    private const val PREFS_NAME = "arg_ai_settings"
    private const val THEME_KEY = "selected_theme"

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    /**
     * Obtiene el tema guardado.
     */
    fun getSavedTheme(context: Context): String {

        return preferences(context).getString(
            THEME_KEY,
            DARK
        ) ?: DARK
    }

    /**
     * Aplica el tema guardado al iniciar ARG AI.
     */
    fun applySavedTheme(context: Context) {

        val theme = getSavedTheme(context)

        applyTheme(theme)
    }

    /**
     * Guarda y aplica un tema.
     */
    fun setTheme(
        context: Context,
        theme: String
    ) {

        val selectedTheme = when (theme) {
            LIGHT -> LIGHT
            else -> DARK
        }

        preferences(context)
            .edit()
            .putString(THEME_KEY, selectedTheme)
            .apply()

        applyTheme(selectedTheme)
    }

    /**
     * Alterna entre oscuro y claro.
     */
    fun toggleTheme(context: Context) {

        val currentTheme = getSavedTheme(context)

        val newTheme = if (currentTheme == DARK) {
            LIGHT
        } else {
            DARK
        }

        setTheme(context, newTheme)
    }

    /**
     * Configura AppCompat.
     */
    private fun applyTheme(theme: String) {

        val nightMode = if (theme == DARK) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }

        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    fun isDark(context: Context): Boolean {
        return getSavedTheme(context) == DARK
    }
}
