package com.remote.lg.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.remote.lg.ui.theme.BrandColors

/**
 * Ícono de Zapeo dibujado en código: el mismo diseño que el ícono de la app
 * (pantalla con una Z en zigzag sobre degradado coral a magenta).
 */
@Composable
fun ZapeoMark(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.width / 108f // unidades del diseño original (108×108)
        drawRoundRect(
            brush = Brush.linearGradient(
                0f to BrandColors.coral, 0.55f to BrandColors.rose, 1f to BrandColors.plum,
                start = Offset.Zero, end = Offset(this.size.width, this.size.height)
            ),
            cornerRadius = CornerRadius(this.size.width * 0.28f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(29 * u, 33 * u),
            size = Size(50 * u, 37 * u),
            cornerRadius = CornerRadius(9 * u),
            style = Stroke(5 * u)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(45 * u, 75 * u),
            size = Size(18 * u, 4.5f * u),
            cornerRadius = CornerRadius(2.25f * u)
        )
        val z = Path().apply {
            moveTo(42 * u, 45 * u)
            lineTo(66 * u, 45 * u)
            lineTo(42 * u, 58.5f * u)
            lineTo(66 * u, 58.5f * u)
        }
        drawPath(z, Color.White, style = Stroke(5.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Logo completo: ícono y nombre. */
@Composable
fun ZapeoLogo(modifier: Modifier = Modifier, markSize: Dp = 32.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ZapeoMark(markSize)
        Spacer(Modifier.width(10.dp))
        Text("Zapeo", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
