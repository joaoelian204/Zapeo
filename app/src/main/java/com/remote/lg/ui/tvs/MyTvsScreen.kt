package com.remote.lg.ui.tvs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.remote.lg.data.TvProfile
import com.remote.lg.domain.normalize
import com.remote.lg.ui.components.IconBadge
import com.remote.lg.ui.components.PrimaryButton
import com.remote.lg.ui.components.ScreenHeader
import com.remote.lg.ui.components.SectionLabel
import com.remote.lg.viewmodel.ConnState

/** Desde cuántos televisores aparece el buscador. */
private const val SEARCH_THRESHOLD = 5

/**
 * Todos los televisores guardados. El que está en uso va aparte, arriba;
 * el resto se lista debajo y se puede filtrar cuando son muchos.
 */
@Composable
fun MyTvsScreen(
    savedTvs: List<TvProfile>,
    selectedTvId: String?,
    connection: ConnState,
    busy: Boolean,
    onConnect: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onForget: (String) -> Unit,
    onSync: () -> Unit,
    onBack: () -> Unit,
) {
    val editing = rememberTvEditing(onRename = onRename, onForget = onForget)
    var query by remember { mutableStateOf("") }
    val current = savedTvs.firstOrNull { it.id == selectedTvId }
    val others = remember(savedTvs, selectedTvId, query) {
        val q = normalize(query)
        savedTvs
            .filter { it.id != selectedTvId }
            .filter { q.isEmpty() || normalize(it.label).contains(q) || it.ip.contains(q) }
            .sortedBy { normalize(it.label) }
    }

    @Composable
    fun Card(profile: TvProfile) {
        val status = tvStatusOf(profile, selectedTvId, connection)
        TvCard(
            name = profile.label,
            platform = profile.platform,
            ip = profile.ip,
            status = status,
            enabled = !busy,
            onClick = { if (status != TvStatus.CONNECTED) onConnect(profile.id) },
            onRename = { editing.rename(profile) },
            onForget = { editing.forget(profile) }
        )
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Mis televisores",
            subtitle = when (savedTvs.size) {
                0 -> "Ninguno guardado"
                1 -> "1 televisor guardado"
                else -> "${savedTvs.size} televisores guardados"
            },
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        if (savedTvs.isEmpty()) {
            EmptyTvs(onSync, Modifier.weight(1f))
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (current != null) {
                item { SectionLabel("En uso") }
                item(key = current.id) { Card(current) }
                item { Spacer(Modifier.height(12.dp)) }
            }
            if (savedTvs.size >= SEARCH_THRESHOLD) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Buscar por nombre o IP") },
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Borrar búsqueda") }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            }
            if (others.isNotEmpty() || query.isNotEmpty()) {
                item { SectionLabel(if (current != null) "Otros televisores" else "Guardados") }
            }
            items(others, key = { it.id }) { Card(it) }
            if (others.isEmpty() && query.isNotEmpty()) {
                item {
                    Text(
                        "Ningún televisor coincide con «$query».",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        PrimaryButton(
            "Sincronizar otro televisor",
            onClick = onSync,
            icon = Icons.Filled.Add,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun EmptyTvs(onSync: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(Icons.Filled.Tv, size = 72.dp)
            Spacer(Modifier.height(16.dp))
            Text("Todavía no guardaste televisores", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                "Sincroniza uno y va a aparecer aquí.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Sincronizar televisor", onClick = onSync, icon = Icons.Filled.Add)
        }
    }
}
