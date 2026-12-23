package com.remote.lg.ui.remote

import androidx.compose.ui.graphics.Brush
import com.remote.lg.ui.components.raised
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remote.lg.domain.AppLibrary
import com.remote.lg.tv.CatalogApp
import com.remote.lg.ui.apps.AppLogo
import com.remote.lg.ui.components.IconKey
import com.remote.lg.ui.components.RemoteKey
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.RemoteActions

// ---------------------------------------------------------------------------
//  Apps rápidas con lo que se está viendo ahora
// ---------------------------------------------------------------------------
@Composable
internal fun QuickAppsRow(
    apps: List<CatalogApp>,
    foregroundApp: String,
    onLaunch: (String) -> Unit,
    onMore: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val nowName = foregroundApp.takeIf { it.isNotBlank() }?.let(AppLibrary::friendlyName)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        apps.take(8).forEach { app ->
            val playing = foregroundApp.isNotBlank() && foregroundApp == app.id
            AppShortcut(
                label = app.name,
                highlighted = playing,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLaunch(app.id)
                }
            ) { AppLogo(type = app.logo, name = app.name, size = 52.dp) }
        }
        AppShortcut(label = "Más", onClick = onMore) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Add, "Más apps", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (nowName != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            "Ahora en la TV: $nowName",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun AppShortcut(
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .then(
                    if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                    else Modifier
                )
        ) { icon() }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing),
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------
//  Barra inferior: VOL · 6 botones · CH
// ---------------------------------------------------------------------------
@Composable
internal fun RemoteBottomBar(
    volume: Int,
    muted: Boolean,
    isListening: Boolean,
    actions: RemoteActions,
    onVoice: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenKeyboard: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Rocker(
            label = "VOL",
            value = when {
                muted -> "—"
                volume >= 0 -> "$volume"
                else -> "·"
            },
            level = if (volume < 0 || muted) 0f else volume.coerceIn(0, 100) / 100f,
            upIcon = Icons.Filled.Add,
            upDescription = "Subir volumen",
            downIcon = Icons.Filled.Remove,
            downDescription = "Bajar volumen",
            onUp = actions::volumeUp,
            onDown = actions::volumeDown
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconKey(Icons.Filled.Keyboard, "Teclado", onClick = onOpenKeyboard)
                IconKey(Icons.Filled.Home, "Inicio", onClick = actions::home)
                IconKey(Icons.Filled.Apps, "Apps", onClick = onOpenApps)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconKey(
                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (muted) "Quitar silencio" else "Silenciar",
                    onClick = actions::toggleMute,
                    tint = if (muted) ZapeoTheme.colors.warning else MaterialTheme.colorScheme.onSurface
                )
                IconKey(
                    Icons.Filled.Mic,
                    "Hablar",
                    onClick = onVoice,
                    tint = if (isListening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    container = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                )
                IconKey(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", onClick = actions::back)
            }
        }

        Rocker(
            label = "CH",
            value = null,
            level = null,
            upIcon = Icons.Filled.KeyboardArrowUp,
            upDescription = "Canal siguiente",
            downIcon = Icons.Filled.KeyboardArrowDown,
            downDescription = "Canal anterior",
            onUp = actions::channelUp,
            onDown = actions::channelDown
        )
    }
}

/** Botón doble vertical (volumen o canal). Con `level` muestra el nivel relleno. */
@Composable
private fun Rocker(
    label: String,
    value: String?,
    level: Float?,
    upIcon: ImageVector,
    upDescription: String,
    downIcon: ImageVector,
    downDescription: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val shape = RoundedCornerShape(34.dp)
    val fill by animateFloatAsState(level ?: 0f, label = "rockerLevel")
    Box(
        modifier = Modifier
            .width(66.dp)
            .fillMaxHeight()
            .raised(shape, elevation = 8.dp, base = ZapeoTheme.colors.key)
    ) {
        if (level != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fill.coerceAtLeast(0.03f))
                    .background(
                        Brush.verticalGradient(
                            listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        )
                    )
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            RockerButton(upIcon, upDescription, onUp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (value != null) {
                    Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            RockerButton(downIcon, downDescription, onDown)
        }
    }
}

@Composable
private fun RockerButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    RemoteKey(
        onClick = onClick,
        contentDescription = description,
        size = 52.dp,
        container = Color.Transparent,
        pressedContainer = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        bordered = false,
        repeatOnHold = true
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
    }
}
