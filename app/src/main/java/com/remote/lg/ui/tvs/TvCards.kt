package com.remote.lg.ui.tvs

import com.remote.lg.ui.components.raised
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.remote.lg.tv.TvPlatform
import com.remote.lg.ui.components.StatusDot
import com.remote.lg.ui.theme.ZapeoTheme

/** Cómo está un televisor en relación con la sesión actual. */
enum class TvStatus { CONNECTED, CONNECTING, OFFLINE, SAVED, FOUND }

/**
 * Dibujo de un televisor. Cuando está activo, la pantalla se enciende con el
 * degradado de marca; si no, queda apagada en gris.
 */
@Composable
fun TvGlyph(active: Boolean, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val colors = MaterialTheme.colorScheme
    val screenOn = ZapeoTheme.colors.gradient
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val frameTop = w * 0.16f
        val frameH = w * 0.56f
        val stroke = w * 0.05f
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(0f, frameTop),
            size = Size(w, frameH),
            cornerRadius = CornerRadius(w * 0.14f)
        )
        val inset = w * 0.07f
        val screenTopLeft = Offset(inset, frameTop + inset)
        val screenSize = Size(w - inset * 2, frameH - inset * 2)
        if (active) {
            drawRoundRect(
                brush = Brush.linearGradient(screenOn, start = screenTopLeft, end = Offset(w, frameTop + frameH)),
                topLeft = screenTopLeft,
                size = screenSize,
                cornerRadius = CornerRadius(w * 0.09f)
            )
        } else {
            drawRoundRect(
                color = colors.background,
                topLeft = screenTopLeft,
                size = screenSize,
                cornerRadius = CornerRadius(w * 0.09f)
            )
            drawRoundRect(
                color = colors.outlineVariant,
                topLeft = screenTopLeft,
                size = screenSize,
                cornerRadius = CornerRadius(w * 0.09f),
                style = Stroke(stroke * 0.4f)
            )
        }
        drawRoundRect(
            color = colors.outline,
            topLeft = Offset(w * 0.34f, frameTop + frameH + w * 0.07f),
            size = Size(w * 0.32f, stroke),
            cornerRadius = CornerRadius(stroke)
        )
    }
}

/** Etiqueta de plataforma con un color propio para distinguirlas de un vistazo. */
@Composable
fun PlatformChip(platform: TvPlatform, modifier: Modifier = Modifier) {
    val (label, tint) = when (platform) {
        TvPlatform.LG -> "LG webOS" to if (ZapeoTheme.colors.isDark) Color(0xFFF9A8D4) else Color(0xFFA21D5C)
        TvPlatform.ANDROID_TV -> "Android TV" to if (ZapeoTheme.colors.isDark) Color(0xFF86EFAC) else Color(0xFF15703A)
        TvPlatform.UNKNOWN -> "Televisor" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        maxLines = 1,
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun StatusLabel(status: TvStatus) {
    val (text, color, pulsing) = when (status) {
        TvStatus.CONNECTED -> Triple("Conectado", ZapeoTheme.colors.success, false)
        TvStatus.CONNECTING -> Triple("Conectando", ZapeoTheme.colors.warning, true)
        TvStatus.OFFLINE -> Triple("Sin conexión", ZapeoTheme.colors.danger, false)
        TvStatus.SAVED -> Triple("Conectar", MaterialTheme.colorScheme.primary, false)
        TvStatus.FOUND -> Triple("Agregar", MaterialTheme.colorScheme.primary, false)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (status == TvStatus.CONNECTED || status == TvStatus.CONNECTING || status == TvStatus.OFFLINE) {
            StatusDot(color, pulsing = pulsing)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/**
 * Tarjeta de un televisor (guardado o encontrado en la red). Si se pasan
 * `onRename`/`onForget`, aparece un menú con esas opciones.
 */
@Composable
fun TvCard(
    name: String,
    platform: TvPlatform,
    ip: String,
    status: TvStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    note: String? = null,
    onRename: (() -> Unit)? = null,
    onForget: (() -> Unit)? = null,
) {
    val highlighted = status == TvStatus.CONNECTED || status == TvStatus.CONNECTING
    val shape = MaterialTheme.shapes.medium
    val borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .raised(
                shape,
                elevation = if (highlighted) 14.dp else 8.dp,
                base = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                glow = if (highlighted) MaterialTheme.colorScheme.primary else null
            )
            .then(if (highlighted) Modifier.border(1.5.dp, borderColor, shape) else Modifier)
            .clickable(enabled = enabled, onClickLabel = "Conectar con $name", onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvGlyph(active = highlighted, size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusLabel(status)
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformChip(platform)
                Spacer(Modifier.width(8.dp))
                Text(ip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = ZapeoTheme.colors.warning)
            }
        }
        if (onRename != null || onForget != null) {
            TvCardMenu(name, onRename, onForget)
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
private fun TvCardMenu(name: String, onRename: (() -> Unit)?, onForget: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, "Opciones de $name", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onRename != null) {
                DropdownMenuItem(
                    text = { Text("Renombrar") },
                    leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                    onClick = { open = false; onRename() }
                )
            }
            if (onForget != null) {
                DropdownMenuItem(
                    text = { Text("Olvidar", color = ZapeoTheme.colors.danger) },
                    leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = ZapeoTheme.colors.danger) },
                    onClick = { open = false; onForget() }
                )
            }
        }
    }
}
