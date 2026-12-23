package com.remote.lg.ui.remote

import com.remote.lg.ui.components.raised
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remote.lg.ui.components.IconKey
import com.remote.lg.ui.components.RemoteKey
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.ui.theme.RemoteKeyColors
import com.remote.lg.viewmodel.RemoteActions
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
//  Touchpad: un dedo mueve el puntero, dos dedos desplazan, mantener abre teclado
// ---------------------------------------------------------------------------
@Composable
internal fun TouchpadPage(actions: RemoteActions, onOpenKeyboard: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = MaterialTheme.shapes.large
    Box(
        modifier = Modifier
            .fillMaxSize()
            .raised(shape, elevation = 10.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        actions.tapPointer()
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenKeyboard()
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var twoFingerScroll = false
                    var pointersPressed = true
                    while (pointersPressed) {
                        val event = awaitPointerEvent()
                        val pointers = event.changes.filter { it.pressed }
                        pointersPressed = pointers.isNotEmpty()
                        if (pointers.size >= 2) {
                            twoFingerScroll = true
                            val dx = pointers.sumOf { it.positionChange().x.toDouble() }.toFloat() / pointers.size
                            val dy = pointers.sumOf { it.positionChange().y.toDouble() }.toFloat() / pointers.size
                            if (dx != 0f || dy != 0f) {
                                actions.scrollPointer(dx.roundToInt(), dy.roundToInt())
                                pointers.forEach { it.consume() }
                            }
                        } else if (!twoFingerScroll && pointers.size == 1) {
                            val delta = pointers.first().positionChange()
                            val dx = delta.x.roundToInt()
                            val dy = delta.y.roundToInt()
                            if (dx != 0 || dy != 0) {
                                actions.movePointer(dx, dy, false)
                                pointers.first().consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(
                Icons.Filled.TouchApp,
                null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Desliza un dedo para mover el puntero",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Toca para hacer clic · dos dedos para desplazar · mantén para escribir",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ---------------------------------------------------------------------------
//  Flechas y OK
// ---------------------------------------------------------------------------
@Composable
internal fun DpadPage(actions: RemoteActions) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth * 0.84f, (maxHeight - 72.dp) * 0.95f, 300.dp).coerceAtLeast(180.dp)
        val keySize = diameter * 0.28f
        val okSize = diameter * 0.38f
        // Aro con forma de cuadrado redondeado: distinto del clásico aro circular.
        val ringShape = RoundedCornerShape(30)

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(diameter)
                    .raised(ringShape, elevation = 18.dp, base = ZapeoTheme.colors.key)
            ) {
                DpadArrow(Icons.Filled.KeyboardArrowUp, "Arriba", Modifier.align(Alignment.TopCenter), keySize, actions::up)
                DpadArrow(Icons.Filled.KeyboardArrowDown, "Abajo", Modifier.align(Alignment.BottomCenter), keySize, actions::down)
                DpadArrow(Icons.Filled.ChevronLeft, "Izquierda", Modifier.align(Alignment.CenterStart), keySize, actions::left)
                DpadArrow(Icons.Filled.ChevronRight, "Derecha", Modifier.align(Alignment.CenterEnd), keySize, actions::right)
                RemoteKey(
                    onClick = actions::enter,
                    contentDescription = "OK",
                    modifier = Modifier.align(Alignment.Center),
                    size = okSize,
                    containerBrush = ZapeoTheme.colors.gradientBrush,
                    bordered = false
                ) {
                    Text(
                        "OK",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = (okSize.value * 0.24f).sp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                LabeledKey(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", actions::back)
                LabeledKey(Icons.Filled.Home, "Inicio", actions::home)
                LabeledKey(Icons.Filled.Menu, "Menú", actions::menu)
            }
        }
    }
}

@Composable
private fun DpadArrow(icon: ImageVector, description: String, modifier: Modifier, size: Dp, onClick: () -> Unit) {
    RemoteKey(
        onClick = onClick,
        contentDescription = description,
        modifier = modifier.padding(4.dp),
        size = size,
        container = Color.Transparent,
        pressedContainer = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        bordered = false,
        repeatOnHold = true
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun LabeledKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconKey(icon, label, onClick = onClick, size = 48.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------
//  Teclado numérico
// ---------------------------------------------------------------------------
@Composable
internal fun NumbersPage(onNum: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val gap = 12.dp
        val keySize = minOf((maxWidth - gap * 4) / 3, (maxHeight - gap * 5) / 4, 76.dp).coerceAtLeast(44.dp)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(null, 0, null)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { n ->
                        if (n == null) {
                            Spacer(Modifier.size(keySize))
                        } else {
                            RemoteKey(onClick = { onNum(n) }, contentDescription = "$n", size = keySize) {
                                Text(
                                    "$n",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = (keySize.value * 0.36f).sp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  Multimedia y teclas de colores
// ---------------------------------------------------------------------------
@Composable
internal fun MediaPage(actions: RemoteActions) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PageSectionTitle("Reproducción")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconKey(Icons.Filled.FastRewind, "Retroceder", onClick = actions::rewind, size = 56.dp, repeatOnHold = true)
            IconKey(Icons.Filled.Pause, "Pausa", onClick = actions::pause, size = 56.dp)
            IconKey(
                Icons.Filled.PlayArrow,
                "Reproducir",
                onClick = actions::play,
                size = 68.dp,
                tint = MaterialTheme.colorScheme.onPrimary,
                container = MaterialTheme.colorScheme.primary
            )
            IconKey(Icons.Filled.FastForward, "Avanzar", onClick = actions::fastForward, size = 56.dp, repeatOnHold = true)
        }
        Spacer(Modifier.height(36.dp))
        PageSectionTitle("Teclas de colores")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ColorKey(RemoteKeyColors.red, "Rojo", actions::red)
            ColorKey(RemoteKeyColors.green, "Verde", actions::green)
            ColorKey(RemoteKeyColors.yellow, "Amarillo", actions::yellow)
            ColorKey(RemoteKeyColors.blue, "Azul", actions::blue)
        }
    }
}

@Composable
private fun PageSectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun ColorKey(color: Color, description: String, onClick: () -> Unit) {
    RemoteKey(
        onClick = onClick,
        contentDescription = "Tecla $description",
        size = 54.dp,
        shape = MaterialTheme.shapes.small,
        container = color,
        pressedContainer = color.copy(alpha = 0.7f),
        bordered = false
    ) {}
}
