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
    val sizePreset: String,
    val favorite: Boolean,
    val useMaterialTokens: Boolean,
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun resolvedRefreshIntervalSeconds(): Int =
        com.example.model.WidgetRefreshInterval.resolveSeconds(
            seconds = refreshIntervalSeconds,
            legacyMinutes = refreshIntervalMinutes
        )
}
