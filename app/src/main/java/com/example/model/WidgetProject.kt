package com.example.model

enum class WidgetSizePreset(
    val rawValue: String,
    val label: String,
    val aspectRatio: Float?
) {
    ONE_BY_ONE("1x1", "1×1", 1f),
    TWO_BY_TWO("2x2", "2×2", 1f),
    FOUR_BY_TWO("4x2", "4×2", 1.85f),
    FOUR_BY_FOUR("4x4", "4×4", 1f),
    FREE("free", "Свободный", null);

    companion object {
        fun fromRaw(raw: String?): WidgetSizePreset =
            entries.firstOrNull { it.rawValue == raw } ?: TWO_BY_TWO
    }
}

data class WidgetProject(
    val id: Long = 0L,
    val title: String = "",
    val description: String = "",
    val htmlCode: String = "",
    val cssCode: String = "",
    val jsCode: String = "",
    val sizePreset: String = WidgetSizePreset.TWO_BY_TWO.rawValue,
    val favorite: Boolean = false,
    val useMaterialTokens: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun resolvedSizePreset(): WidgetSizePreset = WidgetSizePreset.fromRaw(sizePreset)
}

enum class ConsoleLevel {
    LOG, INFO, WARN, ERROR
}

data class ConsoleEntry(
    val id: Long,
    val level: ConsoleLevel,
    val message: String,
    val line: Int
)

data class WidgetTemplate(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val sizePreset: WidgetSizePreset,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String
)
