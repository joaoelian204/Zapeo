package com.remote.lg.ui.remote

import com.remote.lg.ui.components.raised
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remote.lg.ui.components.IconKey
import com.remote.lg.ui.components.StatusDot
import com.remote.lg.ui.components.label
import com.remote.lg.ui.components.statusColor
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.ui.tvs.TvGlyph
import com.remote.lg.viewmodel.ConnState
import kotlinx.coroutines.delay

/** Barra superior: Ajustes · televisor activo (abre "Mis televisores") · temporizador · apagar. */
@Composable
internal fun RemoteTopBar(
    ui: RemoteUiState,
    onOpenSettings: () -> Unit,
    onOpenTvs: () -> Unit,
    onCancelSleep: () -> Unit,
    onPower: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconKey(
            Icons.Filled.Settings,
            "Ajustes",
            onClick = onOpenSettings,
            size = 46.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        TvSelector(ui = ui, onClick = onOpenTvs, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        if (ui.sleepEndsAt > 0) {
            SleepChip(ui.sleepEndsAt, onCancelSleep)
            Spacer(Modifier.width(8.dp))
        }
        // Conectado apaga; sin conexión intenta encender (red, IR o Android TV en espera).
        val connected = ui.connection == ConnState.CONNECTED && ui.screenOn != false
        IconKey(
            Icons.Filled.PowerSettingsNew,
            if (connected) "Apagar TV" else "Encender TV",
            onClick = onPower,
            size = 46.dp,
            tint = if (connected) ZapeoTheme.colors.danger else ZapeoTheme.colors.success
        )
    }
}

/** Televisor activo con su estado; al tocarlo se abre la lista de televisores. */
@Composable
private fun TvSelector(ui: RemoteUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.medium
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .raised(shape, elevation = 8.dp)
            .clickable(onClickLabel = "Mis televisores", onClick = onClick)
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    ) {
        TvGlyph(active = ui.connection == ConnState.CONNECTED && ui.screenOn != false, size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ui.tvName.ifEmpty { "TV" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(ui.connection.statusColor(), pulsing = ui.connection.isBusy, size = 6.dp)
                Spacer(Modifier.width(5.dp))
                Text(
                    if (ui.connection == ConnState.CONNECTED && ui.screenOn == false) "En espera"
                    else ui.connection.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Icon(
            Icons.Filled.UnfoldMore,
            "Cambiar de televisor",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SleepChip(endsAt: Long, onCancel: () -> Unit) {
    var remaining by remember(endsAt) { mutableIntStateOf(minutesLeft(endsAt)) }
    LaunchedEffect(endsAt) {
        while (remaining > 0) {
            delay(15_000)
            remaining = minutesLeft(endsAt)
        }
    }
    val warning = ZapeoTheme.colors.warning
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(warning.copy(alpha = 0.15f))
            .clickable(onClickLabel = "Cancelar temporizador", onClick = onCancel)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Icon(Icons.Filled.Timer, null, tint = warning, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text("$remaining min", style = MaterialTheme.typography.labelMedium, color = warning)
    }
}

private fun minutesLeft(endsAt: Long): Int {
    val left = endsAt - System.currentTimeMillis()
    return if (left <= 0) 0 else ((left + 59_999) / 60_000).toInt()
}
