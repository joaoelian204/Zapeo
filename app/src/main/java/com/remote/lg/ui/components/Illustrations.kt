package com.remote.lg.ui.components

import com.remote.lg.ui.theme.ZapeoTheme
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Televisor con un teléfono delante y ondas de señal entre ambos.
 * Se dibuja con formas simples para verse nítido en cualquier pantalla.
 */
@Composable
fun TvAndPhoneIllustration(modifier: Modifier = Modifier, animated: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val wave = if (animated) {
        val t = rememberInfiniteTransition(label = "waves")
        val v by t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
            label = "wave"
        )
        v
    } else 0.6f

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.012f

        // Televisor
        val tvW = w * 0.78f
        val tvH = tvW * 0.58f
        val tvLeft = (w - tvW) / 2f - w * 0.04f
        val tvTop = h * 0.08f
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(tvLeft, tvTop),
            size = Size(tvW, tvH),
            cornerRadius = CornerRadius(w * 0.05f)
        )
        val inset = w * 0.025f
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(colors.primary.copy(alpha = 0.55f), colors.primary.copy(alpha = 0.12f)),
                start = Offset(tvLeft, tvTop),
                end = Offset(tvLeft + tvW, tvTop + tvH)
            ),
            topLeft = Offset(tvLeft + inset, tvTop + inset),
            size = Size(tvW - inset * 2, tvH - inset * 2),
            cornerRadius = CornerRadius(w * 0.032f)
        )
        // Pie
        val standTop = tvTop + tvH
        drawLine(
            colors.outline,
            Offset(tvLeft + tvW / 2f, standTop),
            Offset(tvLeft + tvW / 2f, standTop + h * 0.07f),
            strokeWidth = stroke * 1.6f
        )
        drawLine(
            colors.outline,
            Offset(tvLeft + tvW * 0.34f, standTop + h * 0.07f),
            Offset(tvLeft + tvW * 0.66f, standTop + h * 0.07f),
            strokeWidth = stroke * 1.6f,
            cap = StrokeCap.Round
        )

        // Teléfono
        val phW = w * 0.24f
        val phH = phW * 1.9f
        val phLeft = w * 0.70f
        val phTop = h - phH - h * 0.02f
        drawRoundRect(
            color = colors.surface,
            topLeft = Offset(phLeft, phTop),
            size = Size(phW, phH),
            cornerRadius = CornerRadius(phW * 0.18f)
        )
        drawRoundRect(
            color = colors.outline,
            topLeft = Offset(phLeft, phTop),
            size = Size(phW, phH),
            cornerRadius = CornerRadius(phW * 0.18f),
            style = Stroke(stroke)
        )
        // Mini mando en el teléfono: aro y botón OK
        val cx = phLeft + phW / 2f
        val cy = phTop + phH * 0.42f
        drawCircle(colors.surfaceContainerHighest, radius = phW * 0.32f, center = Offset(cx, cy))
        drawCircle(colors.primary, radius = phW * 0.13f, center = Offset(cx, cy))
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(phLeft + phW * 0.2f, phTop + phH * 0.75f),
            size = Size(phW * 0.6f, phH * 0.07f),
            cornerRadius = CornerRadius(phH * 0.035f)
        )

        // Ondas de señal desde el teléfono hacia la TV
        val origin = Offset(phLeft + phW * 0.15f, phTop + phH * 0.1f)
        for (i in 0 until 3) {
            val p = ((wave + i / 3f) % 1f)
            val r = w * (0.06f + 0.14f * p)
            drawArc(
                color = colors.primary.copy(alpha = (1f - p) * 0.9f),
                startAngle = 200f,
                sweepAngle = 50f,
                useCenter = false,
                topLeft = Offset(origin.x - r, origin.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(stroke * 1.4f, cap = StrokeCap.Round)
            )
        }
    }
}

/** Qué está pasando en la búsqueda; cambia el ánimo de [TvHero]. */
enum class HeroMood { IDLE, SCANNING, FOUND, EMPTY }

/**
 * Ilustración principal de la pantalla de conexión: un televisor encendido
 * dentro de un halo de color que gira despacio, con puntos en órbita.
 *  - IDLE: el halo respira y gira lento.
 *  - SCANNING: barrido de radar y ondas que salen del televisor.
 *  - FOUND: los puntos en órbita se iluminan (televisores encontrados).
 *  - EMPTY: todo se apaga y queda quieto.
 */
@Composable
fun TvHero(mood: HeroMood, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val colors = MaterialTheme.colorScheme
    val brand = ZapeoTheme.colors.gradient
    val success = ZapeoTheme.colors.success
    val t = rememberInfiniteTransition(label = "hero")
    val spin by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(if (mood == HeroMood.SCANNING) 2600 else 14000, easing = LinearEasing)),
        label = "heroSpin"
    )
    val breath by t.animateFloat(
        0.55f, 1f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "heroBreath"
    )
    val wave by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "heroWave"
    )
    val shimmer by t.animateFloat(
        -0.6f, 1.6f,
        infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing)),
        label = "heroShimmer"
    )
    // Transición suave entre estados (p. ej. al terminar de buscar).
    val energy by animateFloatAsState(
        when (mood) {
            HeroMood.SCANNING -> 1f
            HeroMood.FOUND -> 0.85f
            HeroMood.IDLE -> 0.65f
            HeroMood.EMPTY -> 0.25f
        },
        tween(700),
        label = "heroEnergy"
    )
    val found by animateFloatAsState(if (mood == HeroMood.FOUND) 1f else 0f, tween(600), label = "heroFound")

    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        val ring = r * 0.80f
        val stroke = 2.5.dp.toPx()
        val still = mood == HeroMood.EMPTY
        val pulse = if (still) 0.6f else breath

        // 1. Luz ambiental detrás del televisor.
        drawCircle(
            Brush.radialGradient(
                listOf(brand.first().copy(alpha = 0.38f * energy * pulse), brand.last().copy(alpha = 0.12f * energy), Color.Transparent),
                center = c, radius = r
            ),
            radius = r, center = c
        )

        // 2. Ondas que salen al buscar.
        if (mood == HeroMood.SCANNING) {
            for (i in 0 until 3) {
                val p = (wave + i / 3f) % 1f
                drawCircle(
                    colors.primary.copy(alpha = (1f - p) * 0.45f),
                    radius = r * (0.42f + 0.58f * p),
                    center = c,
                    style = Stroke(1.5.dp.toPx())
                )
            }
        }

        // 3. Guías fijas: dos anillos tenues.
        drawCircle(colors.onSurface.copy(alpha = 0.07f), radius = ring, center = c, style = Stroke(1.dp.toPx()))
        drawCircle(colors.onSurface.copy(alpha = 0.05f), radius = r * 0.60f, center = c, style = Stroke(1.dp.toPx()))

        // 4. Barrido de radar mientras busca.
        if (mood == HeroMood.SCANNING) {
            rotate(spin * 1.4f, c) {
                drawArc(
                    Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1f to colors.primary.copy(alpha = 0.40f),
                        center = c
                    ),
                    startAngle = 0f, sweepAngle = 360f, useCenter = true,
                    topLeft = Offset(c.x - ring, c.y - ring), size = Size(ring * 2, ring * 2)
                )
            }
        }

        // 5. Halo de marca que gira: un arco con degradado que se desvanece.
        rotate(if (still) 0f else spin, c) {
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.45f to brand.first().copy(alpha = 0.15f * energy),
                    0.8f to brand.first().copy(alpha = energy),
                    1f to brand.last().copy(alpha = energy),
                    center = c
                ),
                radius = ring, center = c,
                style = Stroke(stroke * 1.4f, cap = StrokeCap.Round)
            )
        }

        // 6. Puntos en órbita: televisores en la red.
        val orbitAngles = listOf(30f, 150f, 260f)
        orbitAngles.forEachIndexed { i, base ->
            val angle = Math.toRadians((base + (if (still) 0f else -spin * 0.35f)).toDouble())
            val p = Offset(c.x + ring * kotlin.math.cos(angle).toFloat(), c.y + ring * kotlin.math.sin(angle).toFloat())
            val dotColor = androidx.compose.ui.graphics.lerp(colors.onSurface.copy(alpha = 0.35f), success, found)
            val dotR = (3.5f + 2f * found).dp.toPx() * (if (i == 0) 1.15f else 1f)
            drawCircle(dotColor.copy(alpha = 0.25f * (0.4f + found)), radius = dotR * 2.6f, center = p)
            drawCircle(dotColor, radius = dotR, center = p)
        }

        // 7. El televisor.
        val tvW = r * 0.92f
        val tvH = tvW * 0.60f
        val tvTopLeft = Offset(c.x - tvW / 2f, c.y - tvH / 2f - r * 0.05f)
        val corner = CornerRadius(tvW * 0.09f)
        drawRoundRect(
            Brush.verticalGradient(listOf(colors.surfaceContainerHighest, colors.surfaceContainerHigh), startY = tvTopLeft.y, endY = tvTopLeft.y + tvH),
            topLeft = tvTopLeft, size = Size(tvW, tvH), cornerRadius = corner
        )
        val inset = tvW * 0.045f
        val screenTL = Offset(tvTopLeft.x + inset, tvTopLeft.y + inset)
        val screenSize = Size(tvW - inset * 2, tvH - inset * 2)
        val screenCorner = CornerRadius(tvW * 0.06f)
        val screenAlpha = 0.35f + 0.65f * energy
        drawRoundRect(
            Brush.linearGradient(
                listOf(brand.first().copy(alpha = screenAlpha), brand.last().copy(alpha = screenAlpha)),
                start = screenTL,
                end = Offset(screenTL.x + screenSize.width, screenTL.y + screenSize.height)
            ),
            topLeft = screenTL, size = screenSize, cornerRadius = screenCorner
        )
        // Reflejo que cruza la pantalla.
        if (!still) {
            val sx = screenTL.x + screenSize.width * shimmer
            drawRoundRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                    start = Offset(sx - screenSize.width * 0.25f, screenTL.y),
                    end = Offset(sx + screenSize.width * 0.05f, screenTL.y + screenSize.height)
                ),
                topLeft = screenTL, size = screenSize, cornerRadius = screenCorner
            )
        }
        // Brillo fijo arriba de la pantalla.
        drawRoundRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                startY = screenTL.y, endY = screenTL.y + screenSize.height * 0.5f
            ),
            topLeft = screenTL, size = screenSize, cornerRadius = screenCorner
        )
        // Pie.
        val standW = tvW * 0.34f
        drawRoundRect(
            colors.outline,
            topLeft = Offset(c.x - standW / 2f, tvTopLeft.y + tvH + r * 0.05f),
            size = Size(standW, stroke * 1.6f),
            cornerRadius = CornerRadius(stroke)
        )
    }
}
