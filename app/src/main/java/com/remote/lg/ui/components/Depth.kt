package com.remote.lg.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.remote.lg.ui.theme.ZapeoTheme

/*
 * Materiales con volumen. En lugar de superficies planas con un borde gris,
 * cada pieza lleva tres capas:
 *  1. una sombra suave (teñida del acento cuando la pieza es importante),
 *  2. un relleno con degradado vertical, más claro arriba, como si la luz
 *     viniera desde el techo,
 *  3. un filo de luz en el borde superior que se apaga hacia abajo.
 */

/** Filo de luz: brillante arriba y transparente abajo. */
@Composable
fun rimBrush(strength: Float = 1f): Brush {
    val dark = ZapeoTheme.colors.isDark
    val top = if (dark) Color.White.copy(alpha = (0.14f * strength).coerceIn(0f, 1f))
    else Color.White.copy(alpha = (0.9f * strength).coerceIn(0f, 1f))
    val bottom = if (dark) Color.White.copy(alpha = 0.02f)
    else MaterialTheme.colorScheme.outlineVariant
    return Brush.verticalGradient(listOf(top, bottom))
}

/** Relleno de superficie: parte de `base` y la aclara un poco arriba. */
@Composable
fun surfaceBrush(base: Color = MaterialTheme.colorScheme.surface): Brush {
    val dark = ZapeoTheme.colors.isDark
    val top = if (dark) lerp(base, Color.White, 0.045f) else base
    val bottom = if (dark) base else lerp(base, MaterialTheme.colorScheme.surfaceContainer, 0.6f)
    return Brush.verticalGradient(listOf(top, bottom))
}

/**
 * Tarjeta elevada. `glow` tiñe la sombra (p. ej. con el acento) para piezas
 * activas; sin él la sombra es neutra.
 */
@Composable
fun Modifier.raised(
    shape: Shape = MaterialTheme.shapes.medium,
    elevation: Dp = 10.dp,
    base: Color = MaterialTheme.colorScheme.surface,
    glow: Color? = null,
): Modifier {
    val dark = ZapeoTheme.colors.isDark
    val shadowColor = glow ?: if (dark) Color.Black else Color(0xFF2A1A3A)
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = shadowColor.copy(alpha = if (dark) 0.5f else 0.12f),
            spotColor = shadowColor.copy(alpha = if (dark) 0.6f else 0.18f),
        )
        .clip(shape)
        .background(surfaceBrush(base))
        .border(1.dp, rimBrush(), shape)
}

/** Relleno de tecla: degradado del color dado, más claro arriba y más oscuro abajo. */
@Composable
fun keyBrush(fill: Color): Brush {
    val dark = ZapeoTheme.colors.isDark
    val top = lerp(fill, Color.White, if (dark) 0.07f else 0.35f)
    val bottom = lerp(fill, Color.Black, if (dark) 0.12f else 0.03f)
    return Brush.verticalGradient(listOf(top, bottom))
}
