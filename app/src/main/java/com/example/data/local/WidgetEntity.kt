package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "widgets")
data class WidgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String = "",
    val sizePreset: String,
    val favorite: Boolean,
    val useMaterialTokens: Boolean,
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val refreshIntervalMillis: Long = 0L,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun resolvedRefreshIntervalMillis(): Long =
        com.example.model.WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds,
            legacyMinutes = refreshIntervalMinutes
        )

    fun resolvedRefreshIntervalSeconds(): Int =
        (resolvedRefreshIntervalMillis() / 1000L).toInt()
}
