package com.example.ui.theme

import android.content.SharedPreferences

/**
 * Centralized theme preference persistence supporting both guests and signed-in users.
 * Validates all stored IDs and falls back safely to [AppTheme.DEFAULT].
 */
class ThemePreferenceStore(
    private val prefs: SharedPreferences
) {
    fun loadTheme(userId: String? = null): AppTheme {
        val key = themeKeyFor(userId)
        val raw = prefs.getString(key, null)
            ?: if (!userId.isNullOrBlank()) prefs.getString(KEY_GUEST_THEME, null) else null
        return AppTheme.fromId(raw)
    }

    fun saveTheme(theme: AppTheme, userId: String? = null) {
        val editor = prefs.edit().putString(themeKeyFor(userId), theme.id)
        if (userId.isNullOrBlank()) {
            editor.putString(KEY_LAST_GUEST_THEME, theme.id)
        } else {
            // Also keep guest default mirrored so splash screen stays visually aligned on launch
            editor.putString(KEY_GUEST_THEME, theme.id)
        }
        editor.apply()
    }

    fun loadDarkMode(userId: String? = null, defaultDark: Boolean = true): Boolean {
        val key = darkKeyFor(userId)
        return if (prefs.contains(key)) {
            prefs.getBoolean(key, defaultDark)
        } else {
            prefs.getBoolean(KEY_GUEST_DARK, defaultDark)
        }
    }

    fun saveDarkMode(enabled: Boolean, userId: String? = null) {
        val editor = prefs.edit().putBoolean(darkKeyFor(userId), enabled)
        if (!userId.isNullOrBlank()) {
            editor.putBoolean(KEY_GUEST_DARK, enabled)
        }
        editor.apply()
    }

    fun loadPetalsEnabled(userId: String? = null, defaultEnabled: Boolean = true): Boolean {
        val key = petalsKeyFor(userId)
        return if (prefs.contains(key)) {
            prefs.getBoolean(key, defaultEnabled)
        } else {
            prefs.getBoolean(KEY_GUEST_PETALS, defaultEnabled)
        }
    }

    fun savePetalsEnabled(enabled: Boolean, userId: String? = null) {
        val editor = prefs.edit().putBoolean(petalsKeyFor(userId), enabled)
        if (!userId.isNullOrBlank()) {
            editor.putBoolean(KEY_GUEST_PETALS, enabled)
        }
        editor.apply()
    }

    fun resetTheme(userId: String? = null): AppTheme {
        val defaultTheme = AppTheme.DEFAULT
        saveTheme(defaultTheme, userId)
        return defaultTheme
    }

    companion object {
        const val PREFS_NAME = "picnic_ui_prefs"
        const val KEY_GUEST_THEME = "selected_app_theme"
        const val KEY_LAST_GUEST_THEME = "selected_app_theme_guest"
        const val KEY_GUEST_DARK = "dark_theme_enabled"
        const val KEY_GUEST_PETALS = "petal_rain_enabled"

        internal fun sanitizeUserId(userId: String): String =
            userId.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(80)

        fun themeKeyFor(userId: String?): String =
            if (userId.isNullOrBlank()) KEY_GUEST_THEME else "selected_app_theme_user_${sanitizeUserId(userId)}"

        fun darkKeyFor(userId: String?): String =
            if (userId.isNullOrBlank()) KEY_GUEST_DARK else "dark_theme_enabled_user_${sanitizeUserId(userId)}"

        fun petalsKeyFor(userId: String?): String =
            if (userId.isNullOrBlank()) KEY_GUEST_PETALS else "petal_rain_enabled_user_${sanitizeUserId(userId)}"
    }
}
