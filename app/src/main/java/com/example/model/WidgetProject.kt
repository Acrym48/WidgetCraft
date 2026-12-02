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
    val millis: Long,
    val label: String,
    val shortLabel: String
) {
    OFF(0L, "Выключено", ""),
    EVERY_HALF_SECOND(500L, "0.5 сек", "0.5 с"),
    EVERY_1_SECOND(1_000L, "1 сек", "1 с"),
    EVERY_5_SECONDS(5_000L, "5 сек", "5 с"),
    EVERY_10_SECONDS(10_000L, "10 сек", "10 с"),
    EVERY_30_SECONDS(30_000L, "30 сек", "30 с"),
    EVERY_MINUTE(60_000L, "1 мин", "1 мин"),
    EVERY_15_MINUTES(15 * 60_000L, "15 мин", "15 мин"),
    EVERY_30_MINUTES(30 * 60_000L, "30 мин", "30 мин"),
    EVERY_HOUR(60 * 60_000L, "1 час", "1 ч");

    val seconds: Int
        get() = (millis / 1000L).toInt()

    val minutes: Int
        get() = (millis / 60_000L).toInt()

    companion object {
        const val MIN_CUSTOM_MILLIS = 500L
        const val MAX_CUSTOM_SECONDS = 3600
        const val MAX_CUSTOM_MILLIS = MAX_CUSTOM_SECONDS * 1000L

        fun fromMillis(millis: Long?): WidgetRefreshInterval {
            val safe = millis ?: 0L
            if (safe <= 0L) return OFF
            return entries.firstOrNull { it.millis == safe } ?: OFF
        }

        fun findPresetOrNull(millis: Long): WidgetRefreshInterval? {
            if (millis <= 0L) return OFF
            return entries.firstOrNull { it.millis == millis }
        }

        fun findPresetOrNull(seconds: Int): WidgetRefreshInterval? {
            if (seconds <= 0) return OFF
            return findPresetOrNull(seconds * 1000L)
        }

        fun fromSeconds(seconds: Int?): WidgetRefreshInterval {
            val safe = seconds ?: 0
            if (safe <= 0) return OFF
            return fromMillis(safe * 1000L)
        }

        fun fromMinutes(minutes: Int?): WidgetRefreshInterval {
            val safe = minutes ?: 0
            if (safe <= 0) return OFF
            return fromMillis(safe * 60_000L)
        }

        fun resolveMillis(
            millis: Long?,
            legacySeconds: Int? = null,
            legacyMinutes: Int? = null
        ): Long {
            val ms = millis ?: 0L
            if (ms > 0L) return ms.coerceIn(MIN_CUSTOM_MILLIS, MAX_CUSTOM_MILLIS)
            val sec = legacySeconds ?: 0
            if (sec > 0) return (sec * 1000L).coerceIn(MIN_CUSTOM_MILLIS, MAX_CUSTOM_MILLIS)
            val min = legacyMinutes ?: 0
            return if (min > 0) (min * 60_000L).coerceIn(MIN_CUSTOM_MILLIS, MAX_CUSTOM_MILLIS) else 0L
        }

        fun resolveSeconds(seconds: Int?, legacyMinutes: Int?): Int =
            (resolveMillis(null, seconds, legacyMinutes) / 1000L).toInt()

        fun parseSecondsInputToMillis(raw: String): Long? {
            val normalized = raw.trim().replace(',', '.')
            if (normalized.isEmpty()) return null
            val parsed = normalized.toDoubleOrNull() ?: return null
            if (!parsed.isFinite() || parsed < 0.5) return null
            val roundedMs = kotlin.math.round(parsed * 1000.0).toLong()
            return roundedMs.coerceIn(MIN_CUSTOM_MILLIS, MAX_CUSTOM_MILLIS)
        }

        fun formatSecondsValue(millis: Long): String {
            if (millis <= 0L) return "0"
            if (millis % 1000L == 0L) return (millis / 1000L).toString()
            val whole = millis / 1000L
            val remainder = (millis % 1000L).toString().padStart(3, '0').trimEnd('0')
            return "$whole.$remainder"
        }

        fun formatLabel(millis: Long): String {
            if (millis <= 0L) return OFF.label
            findPresetOrNull(millis)?.let { return it.label }
            return when {
                millis < 60_000L -> "${formatSecondsValue(millis)} сек"
                millis % 3_600_000L == 0L -> "${millis / 3_600_000L} ч"
                millis % 60_000L == 0L -> "${millis / 60_000L} мин"
                millis % 1000L == 0L -> "${millis / 60_000L} мин ${(millis % 60_000L) / 1000L} с"
                else -> "${formatSecondsValue(millis)} сек"
            }
        }

        fun formatLabel(seconds: Int): String = formatLabel(seconds * 1000L)

        fun formatShortLabel(millis: Long): String {
            if (millis <= 0L) return ""
            findPresetOrNull(millis)?.let { return it.shortLabel }
            return when {
                millis < 60_000L -> "${formatSecondsValue(millis)} с"
                millis % 3_600_000L == 0L -> "${millis / 3_600_000L} ч"
                millis % 60_000L == 0L -> "${millis / 60_000L} мин"
                else -> "${formatSecondsValue(millis)} с"
            }
        }

        fun formatShortLabel(seconds: Int): String = formatShortLabel(seconds * 1000L)
    }
}

enum class WidgetGestureType(val rawValue: String) {
    TAP("tap"),
    DOUBLE_TAP("double_tap"),
    LONG_PRESS("long_press");

    val wireValue: String
        get() = rawValue

    companion object {
        fun fromRaw(raw: String?): WidgetGestureType =
            entries.firstOrNull { it.rawValue.equals(raw, ignoreCase = true) } ?: TAP

        fun fromWireValue(raw: String?): WidgetGestureType = fromRaw(raw)
    }
}

data class WidgetProject(
    val id: Long = 0L,
    val title: String = "",
    val description: String = "",
    val htmlCode: String = "",
    val cssCode: String = "",
    val jsCode: String = "",
    val phpCode: String = "",
    val sizePreset: String = WidgetSizePreset.TWO_BY_TWO.rawValue,
    val favorite: Boolean = false,
    val useMaterialTokens: Boolean = true,
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val refreshIntervalMillis: Long = 0L,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun resolvedSizePreset(): WidgetSizePreset = WidgetSizePreset.fromRaw(sizePreset)
    fun resolvedRefreshIntervalMillis(): Long =
        WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds,
            legacyMinutes = refreshIntervalMinutes
        )
    fun resolvedRefreshIntervalSeconds(): Int =
        (resolvedRefreshIntervalMillis() / 1000L).toInt()
    fun resolvedRefreshInterval(): WidgetRefreshInterval =
        WidgetRefreshInterval.fromMillis(resolvedRefreshIntervalMillis())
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
    val phpCode: String = "",
    val refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF
)
