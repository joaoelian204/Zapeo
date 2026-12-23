package com.remote.lg.ui.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.discovery.TvDiscovery
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.ConnState

/** Conexión en curso: explica qué hacer en la TV mientras esperamos. */
@Composable
internal fun ConnectingDialog(state: ConnState, tvName: String, platform: TvPlatform, onCancel: () -> Unit) {
    // En LG hay que aceptar un aviso; en Android TV la TV mostrará un código.
    val lgPrompt = state == ConnState.PAIRING && platform != TvPlatform.ANDROID_TV
    val tv = tvName.ifBlank { "la TV" }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        icon = {
            if (lgPrompt) {
                Icon(Icons.Filled.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary)
            } else {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        },
        title = {
            Text(
                when {
                    lgPrompt -> "Acepta en tu televisor"
                    state == ConnState.PAIRING -> "Preparando el emparejamiento"
                    state == ConnState.RECONNECTING -> "Reconectando…"
                    else -> "Conectando…"
                },
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                when {
                    lgPrompt -> "En la pantalla de $tv apareció un aviso. Usa el control de la TV " +
                        "para elegir «Aceptar». Solo se pide la primera vez."
                    state == ConnState.PAIRING -> "En unos segundos $tv mostrará un código de 6 caracteres."
                    else -> "Estamos conectando con ${tvName.ifBlank { "tu televisor" }}. Mantén la TV encendida."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } }
    )
}

/** Código de 6 caracteres que muestra Android TV / Google TV al emparejar. */
@Composable
fun PairingCodeDialog(
    tvName: String,
    error: String,
    onSubmit: (String) -> Unit,
    onNewCode: () -> Unit,
    onCancel: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // El error se refiere al último código enviado: al editarlo, desaparece.
    val showError = error.isNotEmpty() && code.length == 6

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(Icons.Filled.Pin, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Código de la TV", textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Escribe el código que aparece en ${tvName.ifBlank { "el televisor" }}. " +
                        "Solo se pide la primera vez.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                BasicTextField(
                    value = code,
                    // El código es hexadecimal: puede tener letras de la A a la F.
                    onValueChange = { value ->
                        code = value.uppercase().filter { it in HEX_CHARS }.take(6)
                        if (code.length == 6) onSubmit(code)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrect = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (code.length == 6) onSubmit(code) }),
                    modifier = Modifier.focusRequester(focus),
                    decorationBox = { CodeBoxes(code, isError = showError) }
                )
                if (showError) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZapeoTheme.colors.danger,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { code = ""; onNewCode() }) { Text("Pedir otro código") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(code) }, enabled = code.length == 6) { Text("Emparejar") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } }
    )
}

@Composable
private fun CodeBoxes(code: String, isError: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(6) { i ->
            val char = code.getOrNull(i)
            val active = i == code.length
            val shape = MaterialTheme.shapes.small
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(52.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = if (active) 2.dp else 1.dp,
                        color = when {
                            isError -> ZapeoTheme.colors.danger
                            active -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = shape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    char?.toString().orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private const val HEX_CHARS = "0123456789ABCDEF"
