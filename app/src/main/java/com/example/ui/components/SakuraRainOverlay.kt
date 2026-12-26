package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.SakuraBlossom
import com.example.ui.theme.SakuraPetal
import com.example.ui.theme.SakuraSoftContainer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class SakuraParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speedMultiplier: Int,
    val sizeDp: Float,
    val swayAmplitudeDp: Float,
    val swayCycles: Int,
    val phaseOffset: Float,
    val initialRotation: Float,
    val spinCycles: Int,
    val baseAlpha: Float,
    val isFullBlossom: Boolean,
    val tintIndex: Int
)

private val DefaultSakuraParticles = List(10) { idx ->
    val f = idx / 10f
    SakuraParticle(
        xFraction = ((idx * 37 + 13) % 94 + 3) / 100f,
        yOffset = (idx * 0.211f) % 1f,
        speedMultiplier = if (idx % 3 == 0) 2 else 1,
        sizeDp = 8f + (idx % 4) * 2.0f,
        swayAmplitudeDp = 10f + (idx % 3) * 5f,
        swayCycles = 1 + (idx % 2),
        phaseOffset = f * (2f * PI.toFloat()),
        initialRotation = (idx * 47) % 360f,
        spinCycles = if (idx % 2 == 0) 1 else -1,
        baseAlpha = 0.20f + (idx % 3) * 0.05f,
        isFullBlossom = idx % 5 == 0,
        tintIndex = idx % 3
    )
}

/**
 * Purely decorative, non-interactive sakura flower rain overlay using low-glare pastel
 * tones optimized with GPU-accelerated primitive draw calls for zero-jank frame rates.
 */
@Composable
fun SakuraRainOverlay(
    modifier: Modifier = Modifier,
    alphaMultiplier: Float = 1f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "sakura_rain_transition")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sakura_rain_progress"
    )
    val palette = com.example.ui.theme.LocalAppThemePalette.current

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val density = this.density
        val palettePetals = palette.petalColors

        DefaultSakuraParticles.forEach { p ->
            val travel = (p.yOffset + progress * p.speedMultiplier) % 1f
            val totalHeight = size.height + 48f * density
            val y = travel * totalHeight - 24f * density

            val angleRad = progress * p.swayCycles * 2f * PI.toFloat() + p.phaseOffset
            val swayPx = sin(angleRad) * p.swayAmplitudeDp * density
            val x = (p.xFraction * size.width + swayPx).coerceIn(-20f, size.width + 20f)

            val rotationDeg = p.initialRotation + progress * p.spinCycles * 360f
            val radiusPx = p.sizeDp * density
            val baseColor = palettePetals.getOrElse(p.tintIndex) { SakuraPetal }
            val effectiveAlpha = (p.baseAlpha * alphaMultiplier * 0.65f).coerceIn(0.06f, 0.32f)
            val fillColor = baseColor.copy(alpha = effectiveAlpha)

            rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                if (p.isFullBlossom) {
                    for (petalIdx in 0 until 5) {
                        val theta = (petalIdx * 72f) * (PI.toFloat() / 180f)
                        val px = x + cos(theta) * (radiusPx * 0.48f)
                        val py = y + sin(theta) * (radiusPx * 0.48f)
                        drawCircle(
                            color = fillColor,
                            radius = radiusPx * 0.38f,
                            center = Offset(px, py)
                        )
                    }
                    drawCircle(
                        color = Color(0xFFF6D58E).copy(alpha = (effectiveAlpha * 1.1f).coerceAtMost(0.5f)),
                        radius = radiusPx * 0.18f,
                        center = Offset(x, y)
                    )
                } else {
                    drawOval(
                        color = fillColor,
                        topLeft = Offset(x - radiusPx * 0.40f, y - radiusPx * 0.72f),
                        size = Size(width = radiusPx * 0.80f, height = radiusPx * 1.44f)
                    )
                }
            }
        }
    }
}
