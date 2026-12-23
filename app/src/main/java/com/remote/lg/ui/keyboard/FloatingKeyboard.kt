package com.remote.lg.ui.keyboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.ui.voice.rememberVoiceInput
import kotlinx.coroutines.delay

/**
 * Teclado flotante tipo hoja inferior.
 *
 * No escribe en vivo: acumula el texto en el teléfono y, al pulsar
 * "Enviar"/OK, manda el texto completo al campo de la TV y confirma con
 * Enter (para que se ejecute la búsqueda).
 */
@Composable
fun FloatingKeyboard(
    visible: Boolean,
    fieldFocused: Boolean,
    status: String,
    history: List<String>,
    liveTyping: Boolean,
    onDismiss: () -> Unit,
    onLiveText: (String) -> Unit,
    onSend: (String) -> Unit
) {
    if (!visible) return

    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scrimInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }
    val scroll = rememberScrollState()

    val voice = rememberVoiceInput(
        onResult = { said ->
            text = if (text.isBlank()) said else "$text $said"
        },
        onError = { /* se ignora en el teclado; el usuario puede reintentar */ }
    )

    BackHandler(enabled = true) { onDismiss() }

    LaunchedEffect(Unit) {
        delay(200)
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    // Modo opcional: escribir en la TV con una pausa mientras se teclea.
    LaunchedEffect(text, liveTyping) {
        if (liveTyping && text.isNotBlank()) {
            delay(500)
            onLiveText(text)
        }
    }

    fun submit() {
        if (text.isNotBlank()) {
            onSend(text.trim())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Fondo oscurecido; tocarlo cierra el teclado.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null
                ) { onDismiss() }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .clickable(
                    interactionSource = sheetInteraction,
                    indication = null
                ) { /* consume el toque */ },
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Keyboard, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Escribir en la TV",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            if (liveTyping) "El texto aparece en la TV mientras escribes"
                            else "El texto se envía completo al tocar Enviar",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, "Cerrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder = { Text("Escribe la búsqueda…", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    shape = MaterialTheme.shapes.medium,
                    minLines = 3,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                if (history.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scroll),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.History,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        history.take(6).forEach { item ->
                            AssistChip(
                                onClick = { text = item },
                                label = {
                                    Text(
                                        item,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = { voice.startListening() },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            Icons.Filled.Mic,
                            "Dictar",
                            tint = if (voice.isListening) ZapeoTheme.colors.danger else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { submit() },
                        enabled = text.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Enviar a la TV", style = MaterialTheme.typography.titleMedium)
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = when {
                        status.isNotBlank() -> status
                        voice.isListening -> "Escuchando… habla y el texto se agrega al campo."
                        fieldFocused ->
                            "El campo de la TV está listo. Al enviar se confirma con OK."
                        else ->
                            "Toca un buscador o campo de texto en la TV. Si no lo detecta, igual puedes enviar: se intenta en el campo activo."
                    },
                    color = when {
                        status.startsWith("La TV no aceptó") || status.startsWith("No hay TV") -> ZapeoTheme.colors.warning
                        status.startsWith("Enviado") -> ZapeoTheme.colors.success
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
