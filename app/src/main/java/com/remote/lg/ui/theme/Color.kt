package com.remote.lg.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Un color de acento con su pareja para el degradado de marca, en versión
 * para tema oscuro y para tema claro.
 */
@Immutable
data class Accent(
    val name: String,
    val dark: Color,
    val darkPartner: Color,
    val light: Color,
    val lightPartner: Color,
)

/** Colores de acento disponibles en Ajustes (el índice se guarda en preferencias). */
val AccentPalette = listOf(
    Accent("Coral", dark = Color(0xFFFF8A65), darkPartner = Color(0xFFF0548A), light = Color(0xFFD2462A), lightPartner = Color(0xFFB8306E)),
    Accent("Magenta", dark = Color(0xFFF472B6), darkPartner = Color(0xFFA78BFA), light = Color(0xFFB0246B), lightPartner = Color(0xFF6D4FD1)),
    Accent("Turquesa", dark = Color(0xFF5EEAD4), darkPartner = Color(0xFF60A5FA), light = Color(0xFF0F766E), lightPartner = Color(0xFF1D5FC0)),
    Accent("Lima", dark = Color(0xFFBEF264), darkPartner = Color(0xFF34D399), light = Color(0xFF4D7C0F), lightPartner = Color(0xFF047857)),
)

// ---- Neutros: tinta violeta en oscuro, blanco cálido en claro ----
internal object DarkTokens {
    val background = Color(0xFF100D17)
    val surface = Color(0xFF19151F)
    val surfaceContainer = Color(0xFF201B28)
    val surfaceContainerHigh = Color(0xFF282231)
    val surfaceContainerHighest = Color(0xFF332C3E)
    val onSurface = Color(0xFFF6F1FA)
    val onSurfaceVariant = Color(0xFFB4AAC2)
    val outline = Color(0xFF4A4158)
    val outlineVariant = Color(0xFF2D2738)
    val success = Color(0xFF5EDB9A)
    val warning = Color(0xFFFFC266)
    val danger = Color(0xFFFF8A8A)
    val onAccent = Color(0xFF1A0E14)
}

internal object LightTokens {
    val background = Color(0xFFFAF7FB)
    val surface = Color(0xFFFFFFFF)
    val surfaceContainer = Color(0xFFF3EEF6)
    val surfaceContainerHigh = Color(0xFFEDE7F1)
    val surfaceContainerHighest = Color(0xFFE4DDEA)
    val onSurface = Color(0xFF1B1622)
    val onSurfaceVariant = Color(0xFF5F5669)
    val outline = Color(0xFF8E8499)
    val outlineVariant = Color(0xFFE6DFEB)
    val success = Color(0xFF13804F)
    val warning = Color(0xFF995A00)
    val danger = Color(0xFFC42F3A)
    val onAccent = Color(0xFFFFFFFF)
}

/** Colores de la marca Zapeo (ícono y logo), iguales en ambos temas. */
object BrandColors {
    val coral = Color(0xFFFF8A5B)
    val rose = Color(0xFFF0546E)
    val plum = Color(0xFFB5307E)
}

/** Colores de las teclas de color del mando (iguales en ambos temas). */
object RemoteKeyColors {
    val red = Color(0xFFE5484D)
    val green = Color(0xFF30A46C)
    val yellow = Color(0xFFF5D90A)
    val blue = Color(0xFF3E63DD)
}
