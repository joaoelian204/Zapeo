package com.remote.lg.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remote.lg.domain.AppLibrary
import com.remote.lg.domain.normalize
import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.AppInfo
import com.remote.lg.ui.components.IconBadge
import com.remote.lg.ui.components.ScreenHeader
import com.remote.lg.ui.components.SecondaryButton
import com.remote.lg.ui.theme.ZapeoTheme

/** Todas las apps de la TV: abrir, buscar dentro, ordenar y ocultar. */
@Composable
fun AppsScreen(
    apps: List<AppInfo>,
    loading: Boolean,
    order: List<String>,
    hidden: Set<String>,
    onRefresh: () -> Unit,
    onLaunch: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onToggleHidden: (String) -> Unit,
    onSearch: (AppInfo, String) -> Unit,
    onBack: () -> Unit,
    /** Android TV no comparte su lista de apps: se muestra un catálogo. */
    catalogOnly: Boolean = false,
) {
    LaunchedEffect(Unit) { onRefresh() }

    var editing by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var searchTarget by remember { mutableStateOf<AppInfo?>(null) }

    val visibleApps = remember(apps, order, hidden, showHidden, filter) {
        val userApps = apps.filter(AppLibrary::isUserApp)
        val base = userApps.ifEmpty { apps }
        val position = order.withIndex().associate { (i, id) -> id to i }
        val query = normalize(filter)
        base
            .filter { showHidden || it.id !in hidden }
            .filter { query.isEmpty() || normalize(it.title).contains(query) }
            .sortedBy { position[it.id] ?: Int.MAX_VALUE }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        ScreenHeader(
            title = "Apps de la TV",
            subtitle = if (editing) "Flechas para ordenar · ojo para ocultar" else "Toca para abrir · lupa para buscar adentro",
            onBack = onBack
        ) {
            if (hidden.isNotEmpty()) {
                IconButton(onClick = { showHidden = !showHidden }) {
                    Icon(
                        if (showHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        if (showHidden) "Ocultar apps ocultas" else "Mostrar apps ocultas",
                        tint = if (showHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = { editing = !editing }) {
                Icon(
                    if (editing) Icons.Filled.Done else Icons.Filled.Edit,
                    if (editing) "Listo" else "Ordenar y ocultar",
                    tint = if (editing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRefresh, enabled = !loading) {
                Icon(Icons.Filled.Refresh, "Actualizar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (apps.size > 6) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Filtrar apps") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (filter.isNotEmpty()) {
                        IconButton(onClick = { filter = "" }) { Icon(Icons.Filled.Close, "Borrar filtro") }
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
        if (catalogOnly) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Android TV no comparte la lista de apps instaladas, así que mostramos las más populares. " +
                    "Si una no está instalada, la TV abrirá su página en Google Play.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))

        when {
            visibleApps.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(visibleApps, key = { it.id }) { app ->
                    AppTile(
                        app = app,
                        editing = editing,
                        isHidden = app.id in hidden,
                        onLaunch = { onLaunch(app.id) },
                        onSearch = { searchTarget = app },
                        onMoveUp = { onMove(app.id, -1) },
                        onMoveDown = { onMove(app.id, 1) },
                        onToggleHidden = { onToggleHidden(app.id) }
                    )
                }
            }
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Leyendo las apps de la TV…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            filter.isNotBlank() -> EmptyApps("Ninguna app coincide con «$filter».", null)
            else -> EmptyApps("No pudimos leer las apps. Verifica que la TV siga conectada.", onRefresh)
        }
    }

    searchTarget?.let { app ->
        SearchInAppDialog(
            app = app,
            onSearch = { query ->
                searchTarget = null
                onSearch(app, query)
            },
            onDismiss = { searchTarget = null }
        )
    }
}

@Composable
private fun EmptyApps(message: String, onRetry: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        IconBadge(Icons.Filled.Apps, size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            SecondaryButton("Reintentar", onClick = onRetry, icon = Icons.Filled.Refresh)
        }
    }
}

@Composable
private fun SearchInAppDialog(app: AppInfo, onSearch: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppLogo(type = AppCatalog.logoFor(app.id), name = app.title, size = 44.dp) },
        title = { Text("Buscar en ${app.title}") },
        text = {
            Column {
                Text(
                    "Abrimos la app y escribimos la búsqueda por ti.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("¿Qué quieres ver?") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) onSearch(text) }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSearch(text) }, enabled = text.isNotBlank()) { Text("Buscar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun AppTile(
    app: AppInfo,
    editing: Boolean,
    isHidden: Boolean,
    onLaunch: () -> Unit,
    onSearch: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleHidden: () -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .alpha(if (isHidden) 0.45f else 1f)
            .clickable(enabled = !editing, onClickLabel = "Abrir ${app.title}", onClick = onLaunch)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            AppLogo(type = AppCatalog.logoFor(app.id), name = app.title, size = 60.dp)
            if (!editing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClickLabel = "Buscar en ${app.title}", onClick = onSearch),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Search,
                        "Buscar en ${app.title}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            app.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (editing) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.KeyboardArrowUp, "Mover antes", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Mover después", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onToggleHidden, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (isHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        if (isHidden) "Mostrar" else "Ocultar",
                        tint = if (isHidden) MaterialTheme.colorScheme.primary else ZapeoTheme.colors.danger
                    )
                }
            }
        }
    }
}
