package com.remote.lg.ui.tvs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.YoutubeSearchedFor
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.remote.lg.data.TvProfile
import com.remote.lg.ui.components.ListRow
import com.remote.lg.ui.components.SecondaryButton
import com.remote.lg.ui.components.SectionCard
import com.remote.lg.ui.components.SectionLabel
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.ConnState

/** Estado del televisor `profile` según la sesión actual. */
fun tvStatusOf(profile: TvProfile, selectedTvId: String?, connection: ConnState): TvStatus = when {
    profile.id != selectedTvId -> TvStatus.SAVED
    connection == ConnState.CONNECTED -> TvStatus.CONNECTED
    connection.isBusy -> TvStatus.CONNECTING
    else -> TvStatus.OFFLINE
}

/** Acciones del panel "Mis televisores" que se abre desde el mando. */
data class MyTvsActions(
    val onSelectTv: (String) -> Unit,
    val onRenameTv: (String, String) -> Unit,
    val onForgetTv: (String) -> Unit,
    val onAddTv: () -> Unit,
    val onOpenKeyboard: () -> Unit,
    val onSearchTv: () -> Unit,
    val onToggleLock: () -> Unit,
    val onSleepTimer: (Int) -> Unit,
    val onDisconnect: () -> Unit,
)

/** Hoja inferior con los televisores guardados y opciones del mando. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTvsSheet(
    savedTvs: List<TvProfile>,
    selectedTvId: String?,
    connection: ConnState,
    locked: Boolean,
    sleepEndsAt: Long,
    actions: MyTvsActions,
    onDismiss: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        MyTvsPanel(
            savedTvs = savedTvs,
            selectedTvId = selectedTvId,
            connection = connection,
            locked = locked,
            sleepEndsAt = sleepEndsAt,
            actions = actions.copy(
                onSelectTv = { onDismiss(); actions.onSelectTv(it) },
                onAddTv = { onDismiss(); actions.onAddTv() },
                onOpenKeyboard = { onDismiss(); actions.onOpenKeyboard() },
                onSearchTv = { onDismiss(); actions.onSearchTv() },
                onToggleLock = { onDismiss(); actions.onToggleLock() },
                onDisconnect = { onDismiss(); actions.onDisconnect() },
            )
        )
    }
}

/** Contenido del panel (separado de la hoja para poder mostrarlo en capturas). */
@Composable
fun MyTvsPanel(
    savedTvs: List<TvProfile>,
    selectedTvId: String?,
    connection: ConnState,
    locked: Boolean,
    sleepEndsAt: Long,
    actions: MyTvsActions,
    modifier: Modifier = Modifier,
) {
    val editing = rememberTvEditing(onRename = actions.onRenameTv, onForget = actions.onForgetTv)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Mis televisores", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    when (savedTvs.size) {
                        0 -> "Todavía no guardaste ninguno"
                        1 -> "1 televisor guardado"
                        else -> "${savedTvs.size} televisores guardados"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            savedTvs.forEach { profile ->
                val status = tvStatusOf(profile, selectedTvId, connection)
                TvCard(
                    name = profile.label,
                    platform = profile.platform,
                    ip = profile.ip,
                    status = status,
                    onClick = { if (status != TvStatus.CONNECTED) actions.onSelectTv(profile.id) },
                    onRename = { editing.rename(profile) },
                    onForget = { editing.forget(profile) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            "Agregar otro televisor",
            onClick = actions.onAddTv,
            icon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(24.dp))
        SectionLabel("Más opciones")
        SectionCard(contentPadding = 6.dp) {
            ListRow("Teclado en la TV", icon = Icons.Filled.Keyboard, onClick = actions.onOpenKeyboard)
            ListRow("Buscar en la TV", icon = Icons.Filled.YoutubeSearchedFor, onClick = actions.onSearchTv)
            ListRow(
                if (locked) "Desbloquear mando" else "Bloquear mando",
                icon = if (locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                subtitle = "Evita tocar botones sin querer",
                onClick = actions.onToggleLock
            )
            ListRow(
                "Apagar la TV en…",
                icon = if (sleepEndsAt > 0) Icons.Filled.TimerOff else Icons.Filled.Timer,
                trailing = {}
            )
            Row(
                Modifier.padding(start = 54.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15, 30, 60).forEach { minutes ->
                    FilterChip(selected = false, onClick = { actions.onSleepTimer(minutes) }, label = { Text("$minutes min") })
                }
                if (sleepEndsAt > 0) {
                    FilterChip(
                        selected = true,
                        onClick = { actions.onSleepTimer(0) },
                        label = { Text("Cancelar") },
                        leadingIcon = { Icon(Icons.Filled.TimerOff, null) }
                    )
                }
            }
            ListRow(
                "Desconectar",
                icon = Icons.Filled.LinkOff,
                iconTint = ZapeoTheme.colors.danger,
                titleColor = ZapeoTheme.colors.danger,
                onClick = actions.onDisconnect,
                trailing = {}
            )
        }
    }
}
