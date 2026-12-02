package com.example.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * SharedPreferences-backed per-widget key-value store shared between
 * PHP `$_WIDGET_STATE`, JS `window.WidgetCraft.postMessage(key, value)`,
 * and `localStorage['wc_widget_state']`.
 */
object WidgetStateStore {

    private const val PREFS_NAME = "widgetcraft_widget_state"
    private const val KEY_PREFIX = "state_"
    private const val MAX_ENTRIES = 64
    private const val MAX_KEY_LEN = 128
    private const val MAX_VALUE_LEN = 4096

    private val lock = Any()

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(
            Map::class.java,
            String::class.java,
            String::class.java
        )
        moshi.adapter<Map<String, String>>(type)
    }

    fun resolveStateKey(localWidgetId: Long = 0L, appWidgetId: Int = 0): String = when {
        localWidgetId > 0L -> "widget_$localWidgetId"
        appWidgetId > 0 -> "appwidget_$appWidgetId"
        else -> "studio_draft"
    }

    fun serializeStateJson(state: Map<String, String>): String {
        val sanitized = sanitizeStateMap(state)
        return runCatching { mapAdapter.toJson(sanitized) }.getOrDefault("{}")
    }

    fun deserializeStateJson(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        val parsed = runCatching { mapAdapter.fromJson(json) }.getOrNull() ?: return emptyMap()
        return sanitizeStateMap(parsed)
    }

    fun sanitizeStateMap(state: Map<String, String>): Map<String, String> {
        if (state.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>(minOf(state.size, MAX_ENTRIES))
        for ((rawK, rawV) in state) {
            if (result.size >= MAX_ENTRIES) break
            val cleanKey = rawK.trim().take(MAX_KEY_LEN)
            if (cleanKey.isEmpty() || cleanKey.startsWith("__widgetcraft_")) continue
            result[cleanKey] = rawV.take(MAX_VALUE_LEN)
        }
        return result
    }

    fun loadState(context: Context, localWidgetId: Long = 0L, appWidgetId: Int = 0): Map<String, String> {
        val key = resolveStateKey(localWidgetId, appWidgetId)
        synchronized(lock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return deserializeStateJson(prefs.getString("$KEY_PREFIX$key", null))
        }
    }

    fun saveState(
        context: Context,
        state: Map<String, String>,
        localWidgetId: Long = 0L,
        appWidgetId: Int = 0
    ): Map<String, String> {
        val key = resolveStateKey(localWidgetId, appWidgetId)
        val sanitized = sanitizeStateMap(state)
        val json = serializeStateJson(sanitized)
        synchronized(lock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString("$KEY_PREFIX$key", json).apply()
        }
        return sanitized
    }

    fun putEntry(
        context: Context,
        entryKey: String,
        entryValue: String,
        localWidgetId: Long = 0L,
        appWidgetId: Int = 0
    ): Map<String, String> {
        val cleanKey = entryKey.trim().take(MAX_KEY_LEN)
        if (cleanKey.isEmpty() || cleanKey.startsWith("__widgetcraft_")) {
            return loadState(context, localWidgetId, appWidgetId)
        }
        val stateKey = resolveStateKey(localWidgetId, appWidgetId)
        synchronized(lock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val current = deserializeStateJson(prefs.getString("$KEY_PREFIX$stateKey", null)).toMutableMap()
            current[cleanKey] = entryValue.take(MAX_VALUE_LEN)
            val sanitized = sanitizeStateMap(current)
            prefs.edit().putString("$KEY_PREFIX$stateKey", serializeStateJson(sanitized)).apply()
            return sanitized
        }
    }

    fun clearState(context: Context, localWidgetId: Long = 0L, appWidgetId: Int = 0) {
        val key = resolveStateKey(localWidgetId, appWidgetId)
        synchronized(lock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().remove("$KEY_PREFIX$key").apply()
        }
    }
}
