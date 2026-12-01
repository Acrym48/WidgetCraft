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

enum class WidgetRefreshInterval(
    val seconds: Int,
    val label: String,
    val shortLabel: String
) {
    OFF(0, "Выключено", ""),
    EVERY_1_SECOND(1, "1 сек", "1 с"),
    EVERY_5_SECONDS(5, "5 сек", "5 с"),
    EVERY_10_SECONDS(10, "10 сек", "10 с"),
    EVERY_30_SECONDS(30, "30 сек", "30 с"),
    EVERY_MINUTE(60, "1 мин", "1 мин"),
    EVERY_15_MINUTES(15 * 60, "15 мин", "15 мин"),
    EVERY_30_MINUTES(30 * 60, "30 мин", "30 мин"),
    EVERY_HOUR(60 * 60, "1 час", "1 ч");

    val minutes: Int
        get() = seconds / 60

    companion object {
        const val MAX_CUSTOM_SECONDS = 3600

        fun fromSeconds(seconds: Int?): WidgetRefreshInterval {
            val safe = seconds ?: 0
            if (safe <= 0) return OFF
            return entries.firstOrNull { it.seconds == safe } ?: OFF
        }

        fun findPresetOrNull(seconds: Int): WidgetRefreshInterval? {
            if (seconds <= 0) return OFF
            return entries.firstOrNull { it.seconds == seconds }
        }

        fun fromMinutes(minutes: Int?): WidgetRefreshInterval {
            val safe = minutes ?: 0
            if (safe <= 0) return OFF
            return entries.firstOrNull { it.seconds == safe * 60 } ?: OFF
        }

        fun resolveSeconds(seconds: Int?, legacyMinutes: Int?): Int {
            val sec = seconds ?: 0
            if (sec > 0) return sec.coerceAtMost(MAX_CUSTOM_SECONDS)
            val min = legacyMinutes ?: 0
            return if (min > 0) (min * 60).coerceAtMost(MAX_CUSTOM_SECONDS) else 0
        }

        fun formatLabel(seconds: Int): String {
            if (seconds <= 0) return OFF.label
            findPresetOrNull(seconds)?.let { return it.label }
            return when {
                seconds < 60 -> "$seconds сек"
                seconds % 3600 == 0 -> "${seconds / 3600} ч"
                seconds % 60 == 0 -> "${seconds / 60} мин"
                else -> "${seconds / 60} мин ${seconds % 60} с"
            }
        }

        fun formatShortLabel(seconds: Int): String {
            if (seconds <= 0) return ""
            findPresetOrNull(seconds)?.let { return it.shortLabel }
            return when {
                seconds < 60 -> "$seconds с"
                seconds % 3600 == 0 -> "${seconds / 3600} ч"
                seconds % 60 == 0 -> "${seconds / 60} мин"
                else -> "$seconds с"
            }
        }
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
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun resolvedSizePreset(): WidgetSizePreset = WidgetSizePreset.fromRaw(sizePreset)
    fun resolvedRefreshIntervalSeconds(): Int =
        WidgetRefreshInterval.resolveSeconds(refreshIntervalSeconds, refreshIntervalMinutes)
    fun resolvedRefreshInterval(): WidgetRefreshInterval =
        WidgetRefreshInterval.fromSeconds(resolvedRefreshIntervalSeconds())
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
    val jsCode: String,
    val refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF
)
