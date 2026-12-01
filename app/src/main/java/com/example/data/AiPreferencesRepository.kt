package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiApiFormat
import com.example.model.AiPreset
import com.example.model.AiProviderConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aiDataStore: DataStore<Preferences> by preferencesDataStore(name = "widgetcraft_ai_prefs")

class AiPreferencesRepository(context: Context) {
    private val appContext = context.applicationContext

    val configFlow: Flow<AiProviderConfig> = appContext.aiDataStore.data.map { prefs ->
        val preset = AiPreset.fromRaw(prefs[KEY_PRESET])
        AiProviderConfig(
            preset = preset,
            apiFormat = AiApiFormat.fromRaw(prefs[KEY_API_FORMAT] ?: preset.apiFormat.name),
            baseUrl = prefs[KEY_BASE_URL] ?: preset.defaultBaseUrl,
            model = prefs[KEY_MODEL] ?: preset.defaultModel,
            apiKey = prefs[KEY_API_KEY] ?: ""
        )
    }

    suspend fun saveConfig(config: AiProviderConfig) {
        appContext.aiDataStore.edit { prefs ->
            prefs[KEY_PRESET] = config.preset.name
            prefs[KEY_API_FORMAT] = config.apiFormat.name
            prefs[KEY_BASE_URL] = config.baseUrl.trim()
            prefs[KEY_MODEL] = config.model.trim()
            prefs[KEY_API_KEY] = config.apiKey.trim()
        }
    }

    private companion object {
        val KEY_PRESET = stringPreferencesKey("ai_preset")
        val KEY_API_FORMAT = stringPreferencesKey("ai_api_format")
        val KEY_BASE_URL = stringPreferencesKey("ai_base_url")
        val KEY_MODEL = stringPreferencesKey("ai_model")
        val KEY_API_KEY = stringPreferencesKey("ai_api_key")
    }
}
