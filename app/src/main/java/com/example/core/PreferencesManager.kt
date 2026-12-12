package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "habitquest_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AccessibilityPrefs(
    val textScale: Float = 1.0f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

class PreferencesManager(private val context: Context) {
    private val keyTextScale = floatPreferencesKey("text_scale")
    private val keyThemeMode = stringPreferencesKey("theme_mode")

    val accessibilityPrefs: Flow<AccessibilityPrefs> = context.dataStore.data.map { prefs ->
        val scale = prefs[keyTextScale] ?: 1.0f
        val modeRaw = prefs[keyThemeMode] ?: ThemeMode.SYSTEM.name
        val mode = ThemeMode.entries.firstOrNull { it.name == modeRaw } ?: ThemeMode.SYSTEM
        AccessibilityPrefs(textScale = scale.coerceIn(0.85f, 1.35f), themeMode = mode)
    }

    suspend fun setTextScale(scale: Float) {
        context.dataStore.edit { it[keyTextScale] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[keyThemeMode] = mode.name }
    }
}
