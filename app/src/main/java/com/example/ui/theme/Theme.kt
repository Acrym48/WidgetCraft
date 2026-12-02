package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class MaterialYouPalette(val displayName: String) {
    DYNAMIC("Системная"),
    SAGE_TEAL("Шалфей"),
    TERRACOTTA("Терракота"),
    OCEAN_INDIGO("Океан"),
    PLUM_BERRY("Слива");

    companion object {
        fun fromRaw(raw: String?): MaterialYouPalette =
            entries.firstOrNull { it.name == raw } ?: DYNAMIC
    }
}

enum class ThemeMode(val displayName: String) {
    SYSTEM("Система"),
    LIGHT("Светлая"),
    DARK("Тёмная");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun resolveWidgetCraftColorScheme(
    context: android.content.Context,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: MaterialYouPalette = MaterialYouPalette.DYNAMIC
): ColorScheme {
    val nightMask = context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
    val systemDark = nightMask == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    return when (palette) {
        MaterialYouPalette.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (useDark) SageDarkColorScheme else SageLightColorScheme
            }
        }
        MaterialYouPalette.SAGE_TEAL -> if (useDark) SageDarkColorScheme else SageLightColorScheme
        MaterialYouPalette.TERRACOTTA -> if (useDark) TerracottaDarkColorScheme else TerracottaLightColorScheme
        MaterialYouPalette.OCEAN_INDIGO -> if (useDark) OceanDarkColorScheme else OceanLightColorScheme
        MaterialYouPalette.PLUM_BERRY -> if (useDark) PlumDarkColorScheme else PlumLightColorScheme
    }
}

@Composable
fun WidgetCraftTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: MaterialYouPalette = MaterialYouPalette.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when (palette) {
        MaterialYouPalette.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (useDark) SageDarkColorScheme else SageLightColorScheme
            }
        }
        MaterialYouPalette.SAGE_TEAL -> if (useDark) SageDarkColorScheme else SageLightColorScheme
        MaterialYouPalette.TERRACOTTA -> if (useDark) TerracottaDarkColorScheme else TerracottaLightColorScheme
        MaterialYouPalette.OCEAN_INDIGO -> if (useDark) OceanDarkColorScheme else OceanLightColorScheme
        MaterialYouPalette.PLUM_BERRY -> if (useDark) PlumDarkColorScheme else PlumLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

fun resolveEffectivePalette(
    appPalette: MaterialYouPalette,
    paletteOverride: String?
): MaterialYouPalette {
    val clean = paletteOverride?.trim().orEmpty()
    if (clean.isEmpty()) return appPalette
    return MaterialYouPalette.entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        ?: appPalette
}

fun Color.toCssHex(): String {
    val argb = toArgb()
    return String.format("#%06X", 0xFFFFFF and argb)
}

fun colorSchemeToCssTokens(
    colorScheme: ColorScheme,
    textScale: Float = 1.0f
): Map<String, String> {
    val safeScale = textScale.coerceIn(0.75f, 2.0f)
    val scaleFormatted = String.format(java.util.Locale.US, "%.2f", safeScale)
        .trimEnd('0')
        .trimEnd('.')
        .ifEmpty { "1" }

    return linkedMapOf(
        "--md-primary" to colorScheme.primary.toCssHex(),
        "--md-on-primary" to colorScheme.onPrimary.toCssHex(),
        "--md-primary-container" to colorScheme.primaryContainer.toCssHex(),
        "--md-on-primary-container" to colorScheme.onPrimaryContainer.toCssHex(),
        "--md-secondary" to colorScheme.secondary.toCssHex(),
        "--md-on-secondary" to colorScheme.onSecondary.toCssHex(),
        "--md-secondary-container" to colorScheme.secondaryContainer.toCssHex(),
        "--md-on-secondary-container" to colorScheme.onSecondaryContainer.toCssHex(),
        "--md-tertiary" to colorScheme.tertiary.toCssHex(),
        "--md-on-tertiary" to colorScheme.onTertiary.toCssHex(),
        "--md-tertiary-container" to colorScheme.tertiaryContainer.toCssHex(),
        "--md-on-tertiary-container" to colorScheme.onTertiaryContainer.toCssHex(),
        "--md-background" to colorScheme.background.toCssHex(),
        "--md-on-background" to colorScheme.onBackground.toCssHex(),
        "--md-surface" to colorScheme.surface.toCssHex(),
        "--md-surface-container-lowest" to colorScheme.surfaceContainerLowest.toCssHex(),
        "--md-surface-container-low" to colorScheme.surfaceContainerLow.toCssHex(),
        "--md-surface-container" to colorScheme.surfaceContainer.toCssHex(),
        "--md-surface-container-high" to colorScheme.surfaceContainerHigh.toCssHex(),
        "--md-surface-container-highest" to colorScheme.surfaceContainerHighest.toCssHex(),
        "--md-on-surface" to colorScheme.onSurface.toCssHex(),
        "--md-on-surface-variant" to colorScheme.onSurfaceVariant.toCssHex(),
        "--md-outline" to colorScheme.outline.toCssHex(),
        "--md-outline-variant" to colorScheme.outlineVariant.toCssHex(),
        "--md-error" to colorScheme.error.toCssHex(),
        "--md-on-error" to colorScheme.onError.toCssHex(),
        "--md-error-container" to colorScheme.errorContainer.toCssHex(),
        "--md-text-scale" to scaleFormatted
    )
}
