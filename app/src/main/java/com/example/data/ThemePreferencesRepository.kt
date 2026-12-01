package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.MaterialYouPalette
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "widgetcraft_theme_prefs")

data class ThemePreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val palette: MaterialYouPalette = MaterialYouPalette.DYNAMIC
)

class ThemePreferencesRepository(private val context: Context) {
    private val appContext = context.applicationContext

    val preferencesFlow: Flow<ThemePreferences> = appContext.themeDataStore.data.map { prefs ->
        ThemePreferences(
            themeMode = ThemeMode.fromRaw(prefs[KEY_THEME_MODE]),
            palette = MaterialYouPalette.fromRaw(prefs[KEY_PALETTE])
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.themeDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setPalette(palette: MaterialYouPalette) {
        appContext.themeDataStore.edit { prefs ->
            prefs[KEY_PALETTE] = palette.name
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_PALETTE = stringPreferencesKey("material_you_palette")
    }
}
