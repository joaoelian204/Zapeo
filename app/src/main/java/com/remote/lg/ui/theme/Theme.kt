package com.remote.lg.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.remote.lg.data.ThemeMode

/** Colores propios de Zapeo que Material no trae. */
@Immutable
data class ZapeoColors(
    val isDark: Boolean,
    val success: Color,
    val warning: Color,
    val danger: Color,
    /** Relleno de las teclas del mando. */
    val key: Color,
    /** Relleno de una tecla mientras se mantiene presionada. */
    val keyPressed: Color,
    /** Degradado de marca: acento y su pareja (botón principal, OK, logo). */
    val gradient: List<Color> = listOf(BrandColors.coral, BrandColors.rose),
) {
    val gradientBrush: Brush get() = Brush.linearGradient(gradient)
}

private val LocalZapeoColors = staticCompositionLocalOf {
    ZapeoColors(
        isDark = true,
        success = DarkTokens.success,
        warning = DarkTokens.warning,
        danger = DarkTokens.danger,
        key = DarkTokens.surfaceContainerHigh,
        keyPressed = DarkTokens.surfaceContainerHighest,
    )
}

/** Acceso a los colores propios: `ZapeoTheme.colors.success`. */
object ZapeoTheme {
    val colors: ZapeoColors
        @Composable @ReadOnlyComposable
        get() = LocalZapeoColors.current
}

private val ZapeoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

/** Forma de las teclas del mando: cuadrado de esquinas muy redondeadas. */
val KeyShape = RoundedCornerShape(32)

/**
 * Tema de la app. El índice de acento elige un color de [AccentPalette] y
 * `fontScale` agranda o achica el texto sobre la escala del sistema.
 */
@Composable
fun ZapeoTheme(
    mode: ThemeMode = ThemeMode.DARK,
    accentIndex: Int = 0,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
    }
    val accentSet = AccentPalette.getOrElse(accentIndex) { AccentPalette[0] }
    val accent = if (dark) accentSet.dark else accentSet.light
    val partner = if (dark) accentSet.darkPartner else accentSet.lightPartner

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = DarkTokens.onAccent,
            primaryContainer = accent.copy(alpha = 0.18f).compositeOver(DarkTokens.surface),
            onPrimaryContainer = DarkTokens.onSurface,
            secondary = partner,
            onSecondary = DarkTokens.onAccent,
            secondaryContainer = DarkTokens.surfaceContainerHighest,
            onSecondaryContainer = DarkTokens.onSurface,
            background = DarkTokens.background,
            onBackground = DarkTokens.onSurface,
            surface = DarkTokens.surface,
            onSurface = DarkTokens.onSurface,
            surfaceVariant = DarkTokens.surfaceContainerHigh,
            onSurfaceVariant = DarkTokens.onSurfaceVariant,
            surfaceContainerLowest = DarkTokens.background,
            surfaceContainerLow = DarkTokens.surface,
            surfaceContainer = DarkTokens.surfaceContainer,
            surfaceContainerHigh = DarkTokens.surfaceContainerHigh,
            surfaceContainerHighest = DarkTokens.surfaceContainerHighest,
            outline = DarkTokens.outline,
            outlineVariant = DarkTokens.outlineVariant,
            error = DarkTokens.danger,
            onError = DarkTokens.onAccent,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = LightTokens.onAccent,
            primaryContainer = accent.copy(alpha = 0.12f).compositeOver(LightTokens.surface),
            onPrimaryContainer = LightTokens.onSurface,
            secondary = partner,
            onSecondary = LightTokens.onAccent,
            secondaryContainer = LightTokens.surfaceContainerHighest,
            onSecondaryContainer = LightTokens.onSurface,
            background = LightTokens.background,
            onBackground = LightTokens.onSurface,
            surface = LightTokens.surface,
            onSurface = LightTokens.onSurface,
            surfaceVariant = LightTokens.surfaceContainerHigh,
            onSurfaceVariant = LightTokens.onSurfaceVariant,
            surfaceContainerLowest = LightTokens.surface,
            surfaceContainerLow = LightTokens.surface,
            surfaceContainer = LightTokens.surfaceContainer,
            surfaceContainerHigh = LightTokens.surfaceContainerHigh,
            surfaceContainerHighest = LightTokens.surfaceContainerHighest,
            outline = LightTokens.outline,
            outlineVariant = LightTokens.outlineVariant,
            error = LightTokens.danger,
            onError = LightTokens.onAccent,
        )
    }

    val extra = if (dark) {
        ZapeoColors(
            isDark = true,
            success = DarkTokens.success,
            warning = DarkTokens.warning,
            danger = DarkTokens.danger,
            key = DarkTokens.surfaceContainerHigh,
            keyPressed = DarkTokens.surfaceContainerHighest,
            gradient = listOf(accent, partner),
        )
    } else {
        ZapeoColors(
            isDark = false,
            success = LightTokens.success,
            warning = LightTokens.warning,
            danger = LightTokens.danger,
            key = LightTokens.surface,
            keyPressed = LightTokens.surfaceContainerHighest,
            gradient = listOf(accent, partner),
        )
    }

    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * fontScale)

    CompositionLocalProvider(LocalDensity provides scaled, LocalZapeoColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZapeoTypography,
            shapes = ZapeoShapes,
            content = content
        )
    }
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha
    return Color(
        red = red * a + background.red * (1 - a),
        green = green * a + background.green * (1 - a),
        blue = blue * a + background.blue * (1 - a),
        alpha = 1f
    )
}
