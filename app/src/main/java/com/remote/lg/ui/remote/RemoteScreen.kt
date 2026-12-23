package com.remote.lg.ui.remote

import com.remote.lg.ui.components.raised
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.remote.lg.data.TvProfile
import com.remote.lg.tv.CatalogApp
import com.remote.lg.ui.components.PrimaryButton
import com.remote.lg.ui.tvs.MyTvsActions
import com.remote.lg.ui.tvs.MyTvsSheet
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.ConnState
import com.remote.lg.viewmodel.RemoteActions
import kotlinx.coroutines.launch

/** Todo lo que el mando necesita mostrar. */
data class RemoteUiState(
    val tvName: String,
    val connection: ConnState,
    val volume: Int,
    val muted: Boolean,
    val savedTvs: List<TvProfile>,
    val selectedTvId: String?,
    val quickApps: List<CatalogApp>,
    val foregroundApp: String,
    val sleepEndsAt: Long,
    /** Android TV avisa si la pantalla está en espera; null si no se sabe. */
    val screenOn: Boolean? = null,
)

/** Navegación y acciones que salen del mando. */
data class RemoteNavigation(
    val onOpenApps: () -> Unit,
    val onOpenKeyboard: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onSelectTv: (String) -> Unit,
    val onRenameTv: (String, String) -> Unit,
    val onForgetTv: (String) -> Unit,
    val onFindAnotherTv: () -> Unit,
    val onDisconnect: () -> Unit,
    val onReconnect: () -> Unit,
    val onSleepTimer: (Int) -> Unit,
    /** Apaga si hay conexión; si no, intenta encender la TV. */
    val onPower: () -> Unit,
)

private data class RemotePage(val label: String, val icon: ImageVector)

private val PAGES = listOf(
    RemotePage("Touchpad", Icons.Filled.TouchApp),
    RemotePage("Flechas", Icons.Filled.Gamepad),
    RemotePage("Números", Icons.Filled.Dialpad),
    RemotePage("Multimedia", Icons.Filled.PlayCircle),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RemoteScreen(
    ui: RemoteUiState,
    actions: RemoteActions,
    nav: RemoteNavigation,
    isListening: Boolean,
    onVoice: () -> Unit,
    initialPage: Int = 1,
    initiallyShowTvs: Boolean = false,
) {
    // La página elegida se recuerda al ir a Ajustes o Apps y volver.
    var savedPage by rememberSaveable { mutableIntStateOf(initialPage) }
    var showTvs by remember { mutableStateOf(initiallyShowTvs) }
    val pager = rememberPagerState(initialPage = savedPage, pageCount = { PAGES.size })
    val scope = rememberCoroutineScope()
    var locked by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pager.currentPage) { savedPage = pager.currentPage }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            RemoteTopBar(
                ui = ui,
                onOpenSettings = nav.onOpenSettings,
                onOpenTvs = { showTvs = true },
                onCancelSleep = { nav.onSleepTimer(0) },
                onPower = nav.onPower,
            )

            AnimatedVisibility(visible = ui.connection != ConnState.CONNECTED) {
                ConnectionBanner(ui.connection, nav.onReconnect, Modifier.padding(top = 10.dp))
            }

            Spacer(Modifier.height(14.dp))
            QuickAppsRow(
                apps = ui.quickApps,
                foregroundApp = ui.foregroundApp,
                onLaunch = actions::launch,
                onMore = nav.onOpenApps
            )
            Spacer(Modifier.height(14.dp))

            PageTabs(
                current = pager.currentPage,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } }
            )
            Spacer(Modifier.height(10.dp))

            HorizontalPager(
                state = pager,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                pageSpacing = 16.dp
            ) { page ->
                when (page) {
                    0 -> TouchpadPage(actions = actions, onOpenKeyboard = nav.onOpenKeyboard)
                    1 -> DpadPage(actions = actions)
                    2 -> NumbersPage(onNum = actions::num)
                    else -> MediaPage(actions = actions)
                }
            }

            Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                if (isListening) {
                    Text("Escuchando…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            RemoteBottomBar(
                volume = ui.volume,
                muted = ui.muted,
                isListening = isListening,
                actions = actions,
                onVoice = onVoice,
                onOpenApps = nav.onOpenApps,
                onOpenKeyboard = nav.onOpenKeyboard
            )
            Spacer(Modifier.height(4.dp))
        }

        if (locked) LockOverlay(onUnlock = { locked = false })

        if (showTvs) {
            MyTvsSheet(
                savedTvs = ui.savedTvs,
                selectedTvId = ui.selectedTvId,
                connection = ui.connection,
                locked = locked,
                sleepEndsAt = ui.sleepEndsAt,
                actions = MyTvsActions(
                    onSelectTv = nav.onSelectTv,
                    onRenameTv = nav.onRenameTv,
                    onForgetTv = nav.onForgetTv,
                    onAddTv = nav.onFindAnotherTv,
                    onOpenKeyboard = nav.onOpenKeyboard,
                    onSearchTv = actions::openTvSearch,
                    onToggleLock = { locked = !locked },
                    onSleepTimer = nav.onSleepTimer,
                    onDisconnect = nav.onDisconnect,
                ),
                onDismiss = { showTvs = false }
            )
        }
    }
}

/** Pestañas con nombre: dejan claro qué hay en cada página del mando. */
@Composable
private fun PageTabs(current: Int, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PAGES.forEachIndexed { index, page ->
            val selected = index == current
            val bg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                label = "tabBg"
            )
            val fg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "tabFg"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) Modifier.raised(MaterialTheme.shapes.extraSmall, elevation = 6.dp)
                        else Modifier.clip(MaterialTheme.shapes.extraSmall).background(bg)
                    )
                    .clickable(role = Role.Tab) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                    }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(page.icon, null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.height(2.dp))
                Text(page.label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing), color = fg, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ConnectionBanner(state: ConnState, onReconnect: () -> Unit, modifier: Modifier = Modifier) {
    val busy = state.isBusy
    val color = if (busy) ZapeoTheme.colors.warning else ZapeoTheme.colors.danger
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(color.copy(alpha = 0.13f))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = color)
        } else {
            Icon(Icons.Filled.WifiOff, null, tint = color, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            when (state) {
                ConnState.RECONNECTING -> "Reconectando con la TV…"
                ConnState.CONNECTING -> "Conectando…"
                ConnState.PAIRING -> "Esperando confirmación en la TV…"
                else -> "Sin conexión con la TV"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (!busy) TextButton(onClick = onReconnect) { Text("Reconectar") }
    }
}

@Composable
private fun LockOverlay(onUnlock: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Mando bloqueado", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "Así evitas tocar botones sin querer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Desbloquear", onClick = onUnlock, icon = Icons.Filled.LockOpen)
        }
    }
}
