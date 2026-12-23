package com.remote.lg.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remote.lg.data.ThemeMode
import com.remote.lg.power.IrBrand
import com.remote.lg.tv.TvPlatform
import com.remote.lg.ui.components.ListRow
import com.remote.lg.ui.components.ScreenHeader
import com.remote.lg.ui.components.SecondaryButton
import com.remote.lg.ui.components.SectionCard
import com.remote.lg.ui.components.SectionLabel
import com.remote.lg.ui.components.StatusDot
import com.remote.lg.ui.components.ZapeoMark
import com.remote.lg.ui.components.label
import com.remote.lg.ui.components.raised
import com.remote.lg.ui.components.statusColor
import com.remote.lg.ui.theme.AccentPalette
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.ui.tvs.PlatformChip
import com.remote.lg.ui.tvs.TvGlyph
import com.remote.lg.viewmodel.ConnState

/** Lo que muestra Ajustes. Solo lo esencial: el resto vive en el mando. */
data class SettingsUiState(
    val state: ConnState,
    val platform: TvPlatform,
    val tvName: String,
    val ip: String,
    val savedCount: Int,
    val hasSelectedTv: Boolean,
    val irAvailable: Boolean,
    val irEnabled: Boolean,
    val irBrand: IrBrand,
    val themeMode: ThemeMode,
    val accentIndex: Int,
    val appVersion: String,
)

data class SettingsActions(
    val onBack: () -> Unit,
    val onReconnect: () -> Unit,
    val onDisconnect: () -> Unit,
    val onFindTv: () -> Unit,
    val onOpenMyTvs: () -> Unit,
    val onOpenApps: () -> Unit,
    val onIrEnabled: (Boolean) -> Unit,
    val onIrBrand: (IrBrand) -> Unit,
    val onIrProbe: () -> Unit,
    val onThemeMode: (ThemeMode) -> Unit,
    val onAccentIndex: (Int) -> Unit,
    val onClearHistory: () -> Unit,
    val onDiagnostics: () -> Unit,
)

@Composable
fun SettingsScreen(ui: SettingsUiState, actions: SettingsActions) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ajustes", onBack = actions.onBack, modifier = Modifier.padding(horizontal = 8.dp))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            CurrentTvCard(ui, actions)

            Section("Apariencia") { AppearanceSection(ui, actions) }

            Section("Control") {
                SectionCard(contentPadding = 6.dp) {
                    ListRow(
                        "Mis televisores",
                        icon = Icons.Filled.Tv,
                        subtitle = when (ui.savedCount) {
                            0 -> "Todavía no guardaste ninguno"
                            1 -> "1 televisor guardado"
                            else -> "${ui.savedCount} televisores guardados"
                        },
                        onClick = actions.onOpenMyTvs
                    )
                    ListRow(
                        "Apps del mando",
                        icon = Icons.Filled.Apps,
                        subtitle = "Ordena u oculta los accesos rápidos",
                        onClick = actions.onOpenApps
                    )
                }
                // El infrarrojo solo existe en algunos teléfonos: sin emisor, ni se muestra.
                if (ui.irAvailable) {
                    Spacer(Modifier.height(12.dp))
                    IrSection(ui, actions)
                }
            }

            Section("Ayuda y privacidad") {
                SectionCard(contentPadding = 6.dp) {
                    ListRow(
                        "Diagnóstico de red",
                        icon = Icons.Filled.NetworkCheck,
                        subtitle = "Comprueba si el teléfono llega a la TV",
                        onClick = actions.onDiagnostics
                    )
                    ListRow(
                        "Borrar textos recientes",
                        icon = Icons.Filled.DeleteOutline,
                        subtitle = "Las búsquedas que escribiste con el teclado",
                        onClick = actions.onClearHistory,
                        trailing = {}
                    )
                }
            }

            AboutFooter(ui.appVersion)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(26.dp))
    SectionLabel(title)
    content()
}

// ---------------------------------------------------------------------------
//  Televisor en uso
// ---------------------------------------------------------------------------
@Composable
private fun CurrentTvCard(ui: SettingsUiState, actions: SettingsActions) {
    val connected = ui.state == ConnState.CONNECTED
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier
            .fillMaxWidth()
            .raised(
                shape,
                elevation = 16.dp,
                base = if (connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                glow = if (connected) MaterialTheme.colorScheme.primary else null
            )
            .padding(18.dp)
    ) {
        if (!ui.hasSelectedTv) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvGlyph(active = false, size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sin televisor", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Agrega uno de tu red Wi-Fi para empezar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            SecondaryButton("Agregar televisor", onClick = actions.onFindTv, icon = Icons.Filled.Add, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TvGlyph(active = connected, size = 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ui.tvName.ifBlank { "Televisor" },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(ui.state.statusColor(), pulsing = ui.state.isBusy)
                    Spacer(Modifier.width(6.dp))
                    Text(ui.state.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlatformChip(ui.platform)
            Spacer(Modifier.width(8.dp))
            Text(ui.ip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ui.state == ConnState.DISCONNECTED) {
                SecondaryButton("Reconectar", onClick = actions.onReconnect, icon = Icons.Filled.Refresh, modifier = Modifier.weight(1f))
            } else {
                SecondaryButton(
                    "Desconectar",
                    onClick = actions.onDisconnect,
                    icon = Icons.Filled.LinkOff,
                    contentColor = ZapeoTheme.colors.danger,
                    modifier = Modifier.weight(1f)
                )
            }
            SecondaryButton("Agregar", onClick = actions.onFindTv, icon = Icons.Filled.Add, modifier = Modifier.weight(1f))
        }
    }
}

// ---------------------------------------------------------------------------
//  Apariencia: tema y color de acento
// ---------------------------------------------------------------------------
@Composable
private fun AppearanceSection(ui: SettingsUiState, actions: SettingsActions) {
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemeTile(Icons.Filled.DarkMode, "Oscuro", ui.themeMode == ThemeMode.DARK, Modifier.weight(1f)) { actions.onThemeMode(ThemeMode.DARK) }
            ThemeTile(Icons.Filled.LightMode, "Claro", ui.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) { actions.onThemeMode(ThemeMode.LIGHT) }
            ThemeTile(Icons.Filled.PhoneAndroid, "Sistema", ui.themeMode == ThemeMode.SYSTEM, Modifier.weight(1f)) { actions.onThemeMode(ThemeMode.SYSTEM) }
        }
        Spacer(Modifier.height(18.dp))
        Text("Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        val dark = ZapeoTheme.colors.isDark
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            AccentPalette.forEachIndexed { index, accent ->
                val selected = ui.accentIndex == index
                val scale by animateFloatAsState(if (selected) 1f else 0.86f, label = "accentScale")
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CircleShape)
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    if (dark) listOf(accent.dark, accent.darkPartner) else listOf(accent.light, accent.lightPartner)
                                )
                            )
                            .then(
                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable(onClickLabel = "Color ${accent.name}", role = Role.RadioButton) { actions.onAccentIndex(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        accent.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeTile(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val fg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "themeFg"
    )
    Column(
        modifier = modifier
            .then(
                if (selected) {
                    Modifier
                        .raised(shape, elevation = 8.dp, base = MaterialTheme.colorScheme.primaryContainer, glow = MaterialTheme.colorScheme.primary)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), shape)
                } else {
                    Modifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                }
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

// ---------------------------------------------------------------------------
//  Infrarrojo (solo teléfonos con emisor)
// ---------------------------------------------------------------------------
@Composable
private fun IrSection(ui: SettingsUiState, actions: SettingsActions) {
    SectionCard(title = "Control infrarrojo", icon = Icons.Filled.SettingsRemote) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable { actions.onIrEnabled(!ui.irEnabled) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Encender con infrarrojo", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "El botón de encendido lo usa cuando la TV está apagada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = ui.irEnabled, onCheckedChange = actions.onIrEnabled)
        }
        if (!ui.irEnabled) return@SectionCard
        Spacer(Modifier.height(12.dp))
        var brandMenu by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                SecondaryButton(
                    ui.irBrand.label,
                    onClick = { brandMenu = true },
                    icon = Icons.Filled.KeyboardArrowDown,
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(expanded = brandMenu, onDismissRequest = { brandMenu = false }) {
                    IrBrand.values().forEach { brand ->
                        DropdownMenuItem(
                            text = { Text(brand.label) },
                            trailingIcon = if (brand == ui.irBrand) {
                                { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = { brandMenu = false; actions.onIrBrand(brand) }
                        )
                    }
                }
            }
            SecondaryButton("Probar código", onClick = actions.onIrProbe, icon = Icons.Filled.Tune, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Apunta el teléfono a la TV. Si no responde, prueba otro código o cambia la marca.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------------------
//  Acerca de
// ---------------------------------------------------------------------------
@Composable
private fun AboutFooter(version: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ZapeoMark(40.dp)
        Spacer(Modifier.height(10.dp))
        Text("Zapeo $version".trim(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            "Funciona solo en tu red local. Sin cuentas, sin anuncios.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
