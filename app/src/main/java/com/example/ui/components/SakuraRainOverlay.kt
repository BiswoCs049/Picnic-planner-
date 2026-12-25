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

private val DefaultSakuraParticles = List(18) { idx ->
    val f = idx / 18f
    SakuraParticle(
        xFraction = ((idx * 37 + 13) % 94 + 3) / 100f,
        yOffset = (idx * 0.137f) % 1f,
        speedMultiplier = if (idx % 3 == 0) 2 else 1,
        sizeDp = 9f + (idx % 5) * 2.2f,
        swayAmplitudeDp = 12f + (idx % 4) * 6f,
        swayCycles = 1 + (idx % 2),
        phaseOffset = f * (2f * PI.toFloat()),
        initialRotation = (idx * 47) % 360f,
        spinCycles = if (idx % 2 == 0) 1 else -1,
        baseAlpha = 0.24f + (idx % 4) * 0.055f,
        isFullBlossom = idx % 5 == 0,
        tintIndex = idx % 3
    )
}

/**
 * Purely decorative, non-interactive sakura flower rain overlay using low-glare pastel
 * cherry blossom tones designed for eye comfort.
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
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sakura_rain_progress"
    )
    val palette = com.example.ui.theme.LocalAppThemePalette.current
    val petalPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val density = this.density
        val palettePetals = palette.petalColors

        DefaultSakuraParticles.forEach { p ->
            val travel = (p.yOffset + progress * p.speedMultiplier) % 1f
            val totalHeight = size.height + 64f * density
            val y = travel * totalHeight - 32f * density

            val angleRad = progress * p.swayCycles * 2f * PI.toFloat() + p.phaseOffset
            val swayPx = sin(angleRad) * p.swayAmplitudeDp * density
            val x = (p.xFraction * size.width + swayPx).coerceIn(-30f, size.width + 30f)

            val rotationDeg = p.initialRotation + progress * p.spinCycles * 360f
            val radiusPx = p.sizeDp * density
            val baseColor = palettePetals.getOrElse(p.tintIndex) { SakuraPetal }
            val effectiveAlpha = (p.baseAlpha * alphaMultiplier * 0.65f).coerceIn(0.06f, 0.36f)
            val fillColor = baseColor.copy(alpha = effectiveAlpha)

            if (p.isFullBlossom) {
                rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                    for (petalIdx in 0 until 5) {
                        val theta = (petalIdx * 72f) * (PI.toFloat() / 180f)
                        val px = x + cos(theta) * (radiusPx * 0.52f)
                        val py = y + sin(theta) * (radiusPx * 0.52f)
                        drawCircle(
                            color = fillColor,
                            radius = radiusPx * 0.42f,
                            center = Offset(px, py)
                        )
                    }
                    drawCircle(
                        color = Color(0xFFF6D58E).copy(alpha = (effectiveAlpha * 1.1f).coerceAtMost(0.6f)),
                        radius = radiusPx * 0.20f,
                        center = Offset(x, y)
                    )
                }
            } else {
                rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                    petalPath.reset()
                    petalPath.moveTo(x, y - radiusPx * 0.72f)
                    petalPath.cubicTo(
                        x + radiusPx * 0.78f, y - radiusPx * 0.30f,
                        x + radiusPx * 0.52f, y + radiusPx * 0.62f,
                        x, y + radiusPx * 0.78f
                    )
                    petalPath.cubicTo(
                        x - radiusPx * 0.52f, y + radiusPx * 0.62f,
                        x - radiusPx * 0.78f, y - radiusPx * 0.30f,
                        x, y - radiusPx * 0.72f
                    )
                    petalPath.close()
                    drawPath(path = petalPath, color = fillColor)
                }
            }
        }
    }
}
