package com.remote.lg.ui.tvs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.remote.lg.data.TvProfile
import com.remote.lg.ui.theme.ZapeoTheme

private val NAME_SUGGESTIONS = listOf("Living", "Dormitorio", "Cocina", "Oficina", "Cuarto de juegos")

/** Pedir el nombre de un televisor (al guardarlo o al renombrarlo). */
@Composable
fun TvNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    detail: String? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Tv, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(title) },
        text = {
            Column {
                Text(
                    "Así lo vas a reconocer si tienes más de un televisor.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Nombre") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onConfirm(name) }),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NAME_SUGGESTIONS.forEach { suggestion ->
                        FilterChip(selected = name == suggestion, onClick = { name = suggestion }, label = { Text(suggestion) })
                    }
                }
                if (detail != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Confirmación antes de borrar un televisor guardado. */
@Composable
fun ForgetTvDialog(profile: TvProfile, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Delete, null, tint = ZapeoTheme.colors.danger) },
        title = { Text("¿Olvidar «${profile.label}»?") },
        text = {
            Text(
                "Se borra del teléfono junto con su permiso. Para volver a usarlo, buscalo de nuevo y acepta en la TV.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Olvidar", color = ZapeoTheme.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Agrega a cualquier pantalla los diálogos de renombrar y olvidar. Devuelve
 * las funciones para abrirlos.
 */
class TvEditing(
    val rename: (TvProfile) -> Unit,
    val forget: (TvProfile) -> Unit,
)

@Composable
fun rememberTvEditing(onRename: (String, String) -> Unit, onForget: (String) -> Unit): TvEditing {
    var renaming by remember { mutableStateOf<TvProfile?>(null) }
    var forgetting by remember { mutableStateOf<TvProfile?>(null) }

    renaming?.let { profile ->
        TvNameDialog(
            title = "Renombrar televisor",
            initialName = profile.label,
            confirmLabel = "Guardar",
            onConfirm = { onRename(profile.id, it); renaming = null },
            onDismiss = { renaming = null }
        )
    }
    forgetting?.let { profile ->
        ForgetTvDialog(
            profile = profile,
            onConfirm = { onForget(profile.id); forgetting = null },
            onDismiss = { forgetting = null }
        )
    }
    return remember { TvEditing(rename = { renaming = it }, forget = { forgetting = it }) }
}
