package com.remote.lg.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.remote.lg.ui.components.IconBadge
import com.remote.lg.ui.components.PageIndicator
import com.remote.lg.ui.components.PrimaryButton
import com.remote.lg.ui.components.SectionCard
import com.remote.lg.ui.components.TvAndPhoneIllustration
import com.remote.lg.ui.components.ZapeoLogo
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 3

/**
 * Bienvenida de la primera vez: qué es Zapeo, qué permite hacer y qué
 * preparar antes de buscar el televisor. La última página explica la
 * búsqueda en la red local, así que "Buscar mi televisor" ya inicia el escaneo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WelcomeScreen(onComplete: () -> Unit, initialPage: Int = 0) {
    val pager = rememberPagerState(initialPage = initialPage, pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val isLast = pager.currentPage == PAGE_COUNT - 1

    BackHandler(enabled = pager.currentPage > 0) {
        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        // Saltar lleva a la página de requisitos, que siempre se muestra.
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterEnd) {
            ZapeoLogo(Modifier.align(Alignment.CenterStart), markSize = 28.dp)
            if (!isLast) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(PAGE_COUNT - 1) } }) {
                    Text("Saltar", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            when (page) {
                0 -> IntroPage()
                1 -> FeaturesPage()
                else -> ChecklistPage()
            }
        }

        Spacer(Modifier.height(16.dp))
        PageIndicator(PAGE_COUNT, pager.currentPage, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(24.dp))

        AnimatedContent(
            targetState = isLast,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "welcomeCta"
        ) { last ->
            PrimaryButton(
                text = if (last) "Buscar mi televisor" else "Siguiente",
                icon = if (last) Icons.Filled.Search else Icons.AutoMirrored.Filled.ArrowForward,
                onClick = {
                    if (last) onComplete()
                    else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PageScaffold(
    title: String,
    body: String,
    top: @Composable () -> Unit,
    extra: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        top()
        Spacer(Modifier.height(28.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        extra()
    }
}

@Composable
private fun IntroPage() {
    PageScaffold(
        title = "Tu tele, en tu mano",
        body = "Zapeo convierte tu teléfono en el control de tus televisores LG webOS, Android TV y Google TV.",
        top = {
            TvAndPhoneIllustration(
                Modifier
                    .fillMaxWidth(0.82f)
                    .widthIn(max = 320.dp)
                    .aspectRatio(1.05f)
            )
        }
    )
}

@Composable
private fun FeaturesPage() {
    PageScaffold(
        title = "Todo en un solo mando",
        body = "Los controles de siempre, más lo que el control de la TV no puede hacer.",
        top = { IconBadge(Icons.Filled.Tv, size = 88.dp, shape = MaterialTheme.shapes.extraLarge) },
        extra = {
            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.widthIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeatureTile(Icons.Filled.TouchApp, "Touchpad", "Mueve el puntero con un dedo", Modifier.weight(1f))
                    FeatureTile(Icons.Filled.Keyboard, "Teclado", "Escribe búsquedas rápido", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeatureTile(Icons.Filled.Mic, "Voz", "«Abre YouTube», «sube el volumen»", Modifier.weight(1f))
                    FeatureTile(Icons.Filled.Apps, "Apps", "Abre tus apps de un toque", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeatureTile(Icons.Filled.PowerSettingsNew, "Encendido", "Por red o infrarrojo", Modifier.weight(1f))
                    FeatureTile(Icons.Filled.Lock, "Privado", "Sin cuentas ni anuncios", Modifier.weight(1f))
                }
            }
        }
    )
}

@Composable
private fun FeatureTile(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier.heightIn(min = 112.dp), contentPadding = 14.dp) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(2.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChecklistPage() {
    PageScaffold(
        title = "Antes de buscar",
        body = "Zapeo busca televisores solo en tu red Wi-Fi local. Nada sale de tu casa.",
        top = { IconBadge(Icons.Filled.Wifi, size = 88.dp, shape = MaterialTheme.shapes.extraLarge) },
        extra = {
            Spacer(Modifier.height(24.dp))
            SectionCard(Modifier.widthIn(max = 400.dp)) {
                ChecklistItem(1, "Misma red Wi-Fi", "El teléfono y el televisor tienen que estar en la misma red.")
                Spacer(Modifier.height(14.dp))
                ChecklistItem(2, "Televisor encendido", "La TV tiene que estar prendida para que aparezca.")
                Spacer(Modifier.height(14.dp))
                ChecklistItem(3, "Control de la TV a mano", "La primera vez, la TV te pide aceptar un permiso o te muestra un código.")
            }
        }
    )
}

@Composable
private fun ChecklistItem(number: Int, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
