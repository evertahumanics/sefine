package com.evertahumanics.sefine.core.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Light / Dark / System — the web's appearance picker has the same three. */
enum class ThemeMode { Light, Dark, System }

/**
 * Theme choice, persisted so it survives restarts. Kept deliberately small: a
 * single SharedPreferences int, no DataStore dependency (not in the local Gradle
 * cache) and nothing else needs persisting yet.
 *
 * `themeMode` is observable so the Compose theme recomposes when it changes.
 */
class ThemePreference(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var themeMode: ThemeMode by mutableStateOf(
        ThemeMode.entries.getOrElse(prefs.getInt(KEY_MODE, ThemeMode.System.ordinal)) {
            ThemeMode.System
        },
    )
        private set

    var hideAmounts: Boolean by mutableStateOf(prefs.getBoolean(KEY_HIDE, false))
        private set

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs.edit { putInt(KEY_MODE, mode.ordinal) }
    }

    fun updateHideAmounts(hide: Boolean) {
        hideAmounts = hide
        prefs.edit { putBoolean(KEY_HIDE, hide) }
    }

    /** Flips between light and dark; "system" simply follows the OS again. */
    fun toggleDark(currentlyDark: Boolean) {
        updateThemeMode(if (currentlyDark) ThemeMode.Light else ThemeMode.Dark)
    }

    private companion object {
        const val PREFS = "sefine_prefs"
        const val KEY_MODE = "theme_mode"
        const val KEY_HIDE = "hide_amounts"
    }
}
