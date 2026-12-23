package com.remote.lg.ui.connect

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remote.lg.data.TvProfile
import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.discovery.TvDiscovery
import com.remote.lg.data.matches
import com.remote.lg.ui.components.IconBadge
import com.remote.lg.ui.components.ZapeoLogo
import com.remote.lg.ui.tvs.TvCard
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.TextButton
import com.remote.lg.ui.tvs.TvNameDialog
import com.remote.lg.ui.tvs.TvStatus
import com.remote.lg.ui.tvs.rememberTvEditing
import com.remote.lg.ui.components.PrimaryButton
import com.remote.lg.ui.components.HeroMood
import com.remote.lg.ui.components.TvHero
import com.remote.lg.ui.components.raised
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.remote.lg.ui.components.SecondaryButton
import com.remote.lg.ui.components.SectionCard
import com.remote.lg.ui.components.SectionLabel
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.ConnState

/** Lo que muestra la parte central de la pantalla. */
private enum class ScanStage { IDLE, SCANNING, RESULTS, EMPTY }

/**
 * Buscar y elegir un televisor. Muestra los televisores guardados, la
 * búsqueda en curso, los resultados o, si no aparece nada, qué revisar.
 */
@Composable
fun ConnectScreen(
    state: ConnState,
    statusMsg: String,
    discovering: Boolean,
    scanFinished: Boolean,
    foundTvs: List<TvDiscovery.FoundTv>,
    savedTvs: List<TvProfile>,
    selectedTvId: String?,
    connectingTvName: String,
    connectingPlatform: TvPlatform,
    pairingCodeRequired: Boolean,
    onScan: () -> Unit,
    onPickTv: (TvDiscovery.FoundTv, String) -> Unit,
    onConnectSaved: (String) -> Unit,
    onRenameTv: (String, String) -> Unit,
    onForgetTv: (String) -> Unit,
    onCancelConnection: () -> Unit,
    onOpenMyTvs: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var namingTv by remember { mutableStateOf<TvDiscovery.FoundTv?>(null) }
    val editing = rememberTvEditing(onRename = onRenameTv, onForget = onForgetTv)
    val busy = state.isBusy
    val stage = when {
        discovering -> ScanStage.SCANNING
        foundTvs.isNotEmpty() -> ScanStage.RESULTS
        scanFinished -> ScanStage.EMPTY
        else -> ScanStage.IDLE
    }
    val hasSaved = savedTvs.isNotEmpty()
    val connectionError = statusMsg.takeIf {
        !discovering && state == ConnState.DISCONNECTED && isConnectionError(it)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ---------- Encabezado ----------
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZapeoLogo(Modifier.weight(1f).padding(start = 4.dp))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, "Ajustes", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---------- Estado de la búsqueda ----------
        // Con televisores guardados, la cabecera es más chica para dejarles lugar.
        val heroSize by animateDpAsState(
            when {
                stage == ScanStage.RESULTS -> 170.dp
                hasSaved -> 190.dp
                else -> 240.dp
            },
            tween(500),
            label = "heroSize"
        )
        TvHero(
            mood = when (stage) {
                ScanStage.IDLE -> HeroMood.IDLE
                ScanStage.SCANNING -> HeroMood.SCANNING
                ScanStage.RESULTS -> HeroMood.FOUND
                ScanStage.EMPTY -> HeroMood.EMPTY
            },
            size = heroSize
        )
        Spacer(Modifier.height(8.dp))
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                (fadeIn(tween(320, delayMillis = 80)) + slideInVertically(tween(380)) { it / 3 }) togetherWith
                    (fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 4 })
            },
            label = "scanTitle"
        ) { current ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Titular en dos tonos: la palabra clave lleva el degradado de marca.
                val (lead, accent) = when (current) {
                    ScanStage.IDLE -> "Conecta tu" to "televisor"
                    ScanStage.SCANNING -> "Buscando" to "televisores"
                    ScanStage.RESULTS -> if (foundTvs.size == 1) "Encontramos tu" to "televisor" else "Elige tu" to "televisor"
                    ScanStage.EMPTY -> "No encontramos" to "televisores"
                }
                val brand = ZapeoTheme.colors.gradientBrush
                Text(
                    text = buildAnnotatedString {
                        append("$lead ")
                        if (current == ScanStage.EMPTY) {
                            append(accent)
                        } else {
                            withStyle(SpanStyle(brush = brand)) { append(accent) }
                        }
                    },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when (current) {
                        ScanStage.IDLE -> if (hasSaved) "Agrega otro televisor de tu red Wi-Fi."
                        else "Buscamos televisores LG webOS, Android TV y Google TV en tu red Wi-Fi."
                        ScanStage.SCANNING -> statusMsg.ifBlank { "Esto toma unos segundos." }
                        ScanStage.RESULTS -> "Toca el que quieras usar y ponle un nombre."
                        ScanStage.EMPTY -> "Revisa estos puntos y vuelve a buscar."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 340.dp)
                )
            }
        }
        Spacer(Modifier.height(24.dp))

        // ---------- Error de la última conexión ----------
        AnimatedVisibility(visible = connectionError != null) {
            ErrorBanner(connectionError.orEmpty(), Modifier.padding(bottom = 16.dp))
        }

        // ---------- Contenido según el estado ----------
        when (stage) {
            // Los requisitos se explican solo la primera vez.
            ScanStage.IDLE -> if (!hasSaved) RequirementsCard()
            ScanStage.SCANNING -> Unit
            ScanStage.RESULTS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                foundTvs.forEachIndexed { index, tv ->
                    val saved = savedTvs.firstOrNull { it.matches(tv) }
                    StaggeredEntrance(index) {
                    TvCard(
                        name = saved?.label ?: tv.name.ifBlank { "Televisor" },
                        platform = tv.platform,
                        ip = tv.ip,
                        status = if (saved != null) TvStatus.SAVED else TvStatus.FOUND,
                        enabled = !busy,
                        note = if (saved != null && saved.ip != tv.ip) "Cambió de dirección: se actualiza al conectar" else null,
                        // Si ya estaba guardado, se conecta directo (y se actualiza su IP).
                        onClick = { if (saved != null) onPickTv(tv, saved.label) else namingTv = tv }
                    )
                    }
                }
            }
            ScanStage.EMPTY -> TroubleshootingCard()
        }

        if (stage != ScanStage.IDLE || !hasSaved) Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = when (stage) {
                ScanStage.SCANNING -> "Buscando…"
                ScanStage.IDLE -> "Sincronizar televisor"
                else -> "Buscar de nuevo"
            },
            icon = if (stage == ScanStage.IDLE) Icons.Filled.Add else Icons.Filled.Refresh,
            loading = stage == ScanStage.SCANNING,
            enabled = !busy,
            onClick = onScan,
            modifier = Modifier.fillMaxWidth()
        )

        // ---------- Televisores guardados: vista previa ----------
        // Solo los dos más relevantes (el que está en uso primero); el resto, en "Ver todos".
        if (hasSaved && stage != ScanStage.SCANNING && stage != ScanStage.RESULTS) {
            val preview = savedTvs.sortedByDescending { it.id == selectedTvId }.take(PREVIEW_COUNT)
            Spacer(Modifier.height(32.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Mis televisores", Modifier.weight(1f).padding(bottom = 0.dp))
                TextButton(onClick = onOpenMyTvs) {
                    Text(if (savedTvs.size > PREVIEW_COUNT) "Ver todos (${savedTvs.size})" else "Administrar")
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                preview.forEach { profile ->
                    TvCard(
                        name = profile.label,
                        platform = profile.platform,
                        ip = profile.ip,
                        status = TvStatus.SAVED,
                        enabled = !busy,
                        onClick = { onConnectSaved(profile.id) },
                        onRename = { editing.rename(profile) },
                        onForget = { editing.forget(profile) }
                    )
                }
                if (savedTvs.size > PREVIEW_COUNT) {
                    MoreTvsTile(extra = savedTvs.size - PREVIEW_COUNT, onClick = onOpenMyTvs)
                }
            }
        }
    }

    // ---------- Diálogos ----------
    namingTv?.let { tv ->
        TvNameDialog(
            title = "Ponle un nombre",
            initialName = tv.name.ifBlank { "Televisor" },
            confirmLabel = "Guardar y conectar",
            detail = "${platformName(tv.platform)} · ${tv.ip}",
            onConfirm = { name ->
                namingTv = null
                onPickTv(tv, name)
            },
            onDismiss = { namingTv = null }
        )
    }

    // El código de Android TV se pide desde AppRoot, en cualquier pantalla.
    if (busy && !pairingCodeRequired) {
        ConnectingDialog(
            state = state,
            tvName = connectingTvName,
            platform = connectingPlatform,
            onCancel = onCancelConnection
        )
    }
}

private const val PREVIEW_COUNT = 2

private fun isConnectionError(message: String): Boolean {
    val m = message.lowercase()
    if (m.contains("encontré") || m.contains("encontre")) return false
    return m.startsWith("no se pudo") || m.startsWith("no pude") || m.startsWith("error") ||
        m.startsWith("código") || m.startsWith("se cortó") || m.startsWith("emparejamiento")
}

/** Fila al final de la vista previa: "+3 televisores más". */
@Composable
private fun MoreTvsTile(extra: Int, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClickLabel = "Ver todos los televisores", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text("+$extra", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (extra == 1) "1 televisor más" else "$extra televisores más",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text("Ver todos", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RequirementsCard() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        StaggeredEntrance(0, Modifier.weight(1f)) {
            Requirement(Icons.Filled.Wifi, "Misma red Wi-Fi", "Teléfono y TV en la misma red")
        }
        StaggeredEntrance(1, Modifier.weight(1f)) {
            Requirement(Icons.Filled.Tv, "TV encendida", "Para que responda a la búsqueda")
        }
    }
}

@Composable
private fun Requirement(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .raised(MaterialTheme.shapes.medium, elevation = 8.dp)
            .padding(16.dp)
    ) {
        IconBadge(icon, size = 40.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(2.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Aparece deslizándose desde abajo, un poco después que el elemento anterior. */
@Composable
private fun StaggeredEntrance(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        modifier = modifier,
        enter = fadeIn(tween(380, delayMillis = 70 * index)) +
            slideInVertically(tween(420, delayMillis = 70 * index, easing = FastOutSlowInEasing)) { it / 2 }
    ) { content() }
}

@Composable
private fun TroubleshootingCard() {
    val tips = listOf(
        "Confirma que el teléfono no esté en una red de invitados ni usando datos móviles.",
        "Enciende la TV y espera a que termine de arrancar.",
        "LG: activa «LG Connect Apps» o «Mobile TV On» en la configuración de red de la TV.",
        "Android TV / Google TV: verifica que la TV esté en la misma red Wi-Fi o por cable al mismo router.",
        "Algunos routers aíslan los dispositivos (aislamiento AP). Si está activo, desactívalo."
    )
    SectionCard(title = "Qué revisar", icon = Icons.Filled.ErrorOutline) {
        tips.forEachIndexed { index, tip ->
            Row {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(22.dp)
                )
                Text(tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (index < tips.lastIndex) Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    val danger = ZapeoTheme.colors.danger
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(danger.copy(alpha = 0.12f))
            .border(1.dp, danger.copy(alpha = 0.3f), MaterialTheme.shapes.small)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.ErrorOutline, null, tint = danger, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

internal fun platformName(platform: TvPlatform): String = when (platform) {
    TvPlatform.LG -> "LG webOS"
    TvPlatform.ANDROID_TV -> "Android TV / Google TV"
    TvPlatform.UNKNOWN -> "Televisor"
}
