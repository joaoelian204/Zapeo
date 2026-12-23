package com.remote.lg.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import com.remote.lg.tv.TvPlatform
import com.remote.lg.ui.components.ScreenHeader
import com.remote.lg.ui.components.SecondaryButton
import com.remote.lg.ui.components.SectionCard
import com.remote.lg.ui.theme.ZapeoTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

private data class DiagResult(
    val label: String,
    val ok: Boolean,
    val detail: String
)

/**
 * Diagnóstico de red: comprueba los puertos que usan las TVs y muestra la
 * información de la sesión. Sirve para saber si el problema es de red, de
 * la TV o de la app.
 */
@Composable
fun DiagnosticsScreen(
    ip: String,
    platform: TvPlatform,
    tvName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var running by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<DiagResult>>(emptyList()) }
    var copied by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(ip, attempt) {
        running = true
        results = withContext(Dispatchers.IO) { probe(ip, platform, tvName) }
        running = false
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            "Diagnóstico",
            subtitle = "Si el teléfono llega a la TV y qué puertos responden",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {

        if (running) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Comprobando…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
        }

        results.forEach { item ->
            SectionCard(modifier = Modifier.padding(bottom = 8.dp), contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (item.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                        null,
                        tint = if (item.ok) ZapeoTheme.colors.success else ZapeoTheme.colors.danger,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                        Text(item.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(
                text = if (copied) "Copiado" else "Copiar informe",
                icon = Icons.Filled.ContentCopy,
                onClick = {
                    val text = buildString {
                        appendLine("Zapeo · diagnóstico")
                        appendLine("TV: ${tvName.ifBlank { "-" }} ($ip)")
                        appendLine("Plataforma: $platform")
                        results.forEach { appendLine("${if (it.ok) "[OK]" else "[X]"} ${it.label}: ${it.detail}") }
                    }
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Diagnóstico Zapeo", text))
                    copied = true
                },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Repetir",
                icon = Icons.Filled.Refresh,
                onClick = { attempt++ },
                enabled = !running,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Puertos: 3000/3001 son de LG webOS; 6466/6467 son de Android TV. " +
                "Si ninguno responde, revisa que la TV esté encendida y en la misma red Wi-Fi.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
    }
    }
}

private fun probe(ip: String, platform: TvPlatform, tvName: String): List<DiagResult> {
    val results = mutableListOf<DiagResult>()
    results += DiagResult(
        "Equipo",
        true,
        "${tvName.ifBlank { "TV sin nombre" }} · $ip · ${platform.name}"
    )
    if (ip.isBlank()) {
        results += DiagResult("Dirección IP", false, "No hay una IP guardada")
        return results
    }

    val ports = listOf(
        3000 to "LG webOS (SSAP)",
        3001 to "LG webOS (seguro)",
        6466 to "Android TV (remoto)",
        6467 to "Android TV (emparejamiento)"
    )
    var anyOpen = false
    ports.forEach { (port, label) ->
        val start = System.currentTimeMillis()
        val ok = try {
            Socket().use { it.connect(InetSocketAddress(ip, port), 900) }
            true
        } catch (_: Exception) {
            false
        }
        val ms = System.currentTimeMillis() - start
        if (ok) anyOpen = true
        results += DiagResult(
            "Puerto $port · $label",
            ok,
            if (ok) "Responde en $ms ms" else "Cerrado o sin respuesta ($ms ms)"
        )
    }

    results += if (anyOpen) {
        DiagResult("Alcance de la TV", true, "El teléfono llega a la TV por la red local")
    } else {
        DiagResult(
            "Alcance de la TV",
            false,
            "Sin puertos abiertos: TV apagada, en otra red o con el control remoto bloqueado"
        )
    }
    return results
}
