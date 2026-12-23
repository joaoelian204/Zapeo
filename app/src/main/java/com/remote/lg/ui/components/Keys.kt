package com.remote.lg.ui.components

import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.remote.lg.ui.theme.KeyShape
import com.remote.lg.ui.theme.ZapeoTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tecla del mando: se achica al presionarla, vibra y, si `repeatOnHold` es
 * true, repite el comando mientras se mantiene (útil para volumen y flechas).
 * Los colores por defecto se leen del tema, por eso son parámetros @Composable.
 */
@Composable
fun RemoteKey(
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    shape: Shape = KeyShape,
    container: Color = ZapeoTheme.colors.key,
    pressedContainer: Color = ZapeoTheme.colors.keyPressed,
    bordered: Boolean = !ZapeoTheme.colors.isDark,
    repeatOnHold: Boolean = false,
    /** Si no es null, la tecla se rellena con este degradado en vez de `container`. */
    containerBrush: Brush? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val interaction = remember { MutableInteractionSource() }
    val clickPressed by interaction.collectIsPressedAsState()
    var holdPressed by remember { mutableStateOf(false) }
    val pressed = clickPressed || holdPressed

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "keyScale"
    )
    val fill by animateColorAsState(if (pressed) pressedContainer else container, label = "keyFill")

    fun fire() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentOnClick()
    }

    val input = if (repeatOnHold) {
        Modifier
            .semantics {
                role = Role.Button
                contentDescription?.let { this.contentDescription = it }
                onClick { fire(); true }
            }
            .pointerInput(Unit) {
                // Un toque se envía al soltar; mantener repite; deslizar (p. ej. para
                // cambiar de página) cancela el toque sin enviar nada.
                detectTapGestures(onPress = {
                    holdPressed = true
                    var repeated = false
                    val released = coroutineScope {
                        val repeater = launch {
                            delay(400)
                            while (true) {
                                repeated = true
                                fire()
                                delay(110)
                            }
                        }
                        val ok = tryAwaitRelease()
                        repeater.cancel()
                        ok
                    }
                    holdPressed = false
                    if (released && !repeated) fire()
                })
            }
    } else {
        Modifier
            .semantics { contentDescription?.let { this.contentDescription = it } }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { fire() }
    }

    // Las teclas sólidas tienen volumen (sombra, degradado y filo de luz);
    // las transparentes (flechas dentro del aro) siguen siendo planas.
    val solid = containerBrush != null || container.alpha > 0.5f
    val elevation by animateDpAsState(if (pressed) 1.dp else 6.dp, label = "keyElevation")
    val glow = if (containerBrush != null) ZapeoTheme.colors.gradient.first() else Color.Black
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (solid) Modifier.shadow(
                    elevation,
                    shape,
                    ambientColor = glow.copy(alpha = if (ZapeoTheme.colors.isDark) 0.55f else 0.2f),
                    spotColor = glow.copy(alpha = if (ZapeoTheme.colors.isDark) 0.65f else 0.25f)
                ) else Modifier
            )
            .clip(shape)
            .then(
                when {
                    containerBrush != null -> Modifier
                        .background(containerBrush)
                        .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.25f), 0.5f to Color.Transparent))
                    solid -> Modifier.background(keyBrush(fill))
                    else -> Modifier.background(fill)
                }
            )
            .then(
                when {
                    solid -> Modifier.border(1.dp, rimBrush(if (containerBrush != null) 2.5f else 1f), shape)
                    bordered -> Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    else -> Modifier
                }
            )
            .then(input),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Tecla redonda con un ícono. */
@Composable
fun IconKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    container: Color = ZapeoTheme.colors.key,
    repeatOnHold: Boolean = false,
) {
    RemoteKey(
        onClick = onClick,
        contentDescription = contentDescription,
        modifier = modifier,
        size = size,
        container = container,
        repeatOnHold = repeatOnHold
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.44f))
    }
}
