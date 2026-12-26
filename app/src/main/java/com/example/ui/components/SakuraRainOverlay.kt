package com.example.ui.components

import android.provider.Settings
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import com.example.ui.theme.DecorativeStyle
import com.example.ui.theme.LocalAppThemePalette
import com.example.ui.theme.SakuraPetal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientParticle(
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
    val isAccent: Boolean,
    val tintIndex: Int
)

private val DefaultAmbientParticles = List(10) { idx ->
    val f = idx / 10f
    AmbientParticle(
        xFraction = ((idx * 37 + 13) % 94 + 3) / 100f,
        yOffset = (idx * 0.211f) % 1f,
        speedMultiplier = if (idx % 3 == 0) 2 else 1,
        sizeDp = 7f + (idx % 4) * 2.0f,
        swayAmplitudeDp = 10f + (idx % 3) * 5f,
        swayCycles = 1 + (idx % 2),
        phaseOffset = f * (2f * PI.toFloat()),
        initialRotation = (idx * 47) % 360f,
        spinCycles = if (idx % 2 == 0) 1 else -1,
        baseAlpha = 0.20f + (idx % 3) * 0.05f,
        isAccent = idx % 5 == 0,
        tintIndex = idx % 3
    )
}

/**
 * Subtle, non-interactive ambient overlay matching the active theme's decorative style
 * (petals, botanical leaves, twinkling stars, pearls, vintage motes, ribbons, polaroid sparkles).
 * Respects system reduced-motion settings (ANIMATOR_DURATION_SCALE == 0f).
 */
@Composable
fun SakuraRainOverlay(
    modifier: Modifier = Modifier,
    alphaMultiplier: Float = 1f
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
    val palette = LocalAppThemePalette.current

    val progress = if (reducedMotion) {
        0.25f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_theme_transition")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ambient_theme_progress"
        )
        animated
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val density = this.density
        val paletteColors = palette.petalColors
        val style = palette.decorativeStyle

        DefaultAmbientParticles.forEach { p ->
            val travel = (p.yOffset + progress * p.speedMultiplier) % 1f
            val totalHeight = size.height + 48f * density
            val y = if (style == DecorativeStyle.CELESTIAL || style == DecorativeStyle.COSMIC_STARS) {
                (p.yOffset * 0.92f + 0.04f) * size.height
            } else {
                travel * totalHeight - 24f * density
            }

            val angleRad = progress * p.swayCycles * 2f * PI.toFloat() + p.phaseOffset
            val swayPx = sin(angleRad) * p.swayAmplitudeDp * density
            val x = (p.xFraction * size.width + swayPx).coerceIn(-20f, size.width + 20f)
            val rotationDeg = p.initialRotation + progress * p.spinCycles * 360f
            val radiusPx = p.sizeDp * density
            val baseColor = paletteColors.getOrElse(p.tintIndex) { SakuraPetal }
            val twinkle = if (style == DecorativeStyle.CELESTIAL || style == DecorativeStyle.COSMIC_STARS) {
                0.5f + 0.5f * sin(angleRad * 2f)
            } else 1f
            val effectiveAlpha = (p.baseAlpha * alphaMultiplier * 0.62f * twinkle).coerceIn(0.05f, 0.34f)
            val fillColor = baseColor.copy(alpha = effectiveAlpha)

            when (style) {
                DecorativeStyle.CELESTIAL, DecorativeStyle.COSMIC_STARS -> {
                    // Four-point twinkle star + subtle glow
                    drawCircle(
                        color = fillColor.copy(alpha = effectiveAlpha * 0.35f),
                        radius = radiusPx * 0.95f,
                        center = Offset(x, y)
                    )
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(x - radiusPx * 0.7f, y - radiusPx * 0.12f),
                        size = Size(radiusPx * 1.4f, radiusPx * 0.24f)
                    )
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(x - radiusPx * 0.12f, y - radiusPx * 0.7f),
                        size = Size(radiusPx * 0.24f, radiusPx * 1.4f)
                    )
                }
                DecorativeStyle.MINIMAL_PEARL -> {
                    drawCircle(
                        color = fillColor,
                        radius = radiusPx * 0.52f,
                        center = Offset(x, y)
                    )
                }
                DecorativeStyle.BOTANICAL -> {
                    rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                        drawOval(
                            color = fillColor,
                            topLeft = Offset(x - radiusPx * 0.32f, y - radiusPx * 0.85f),
                            size = Size(radiusPx * 0.64f, radiusPx * 1.7f)
                        )
                    }
                }
                DecorativeStyle.POLAROID -> {
                    rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                        drawRect(
                            color = fillColor,
                            topLeft = Offset(x - radiusPx * 0.42f, y - radiusPx * 0.52f),
                            size = Size(radiusPx * 0.84f, radiusPx * 1.04f)
                        )
                    }
                }
                DecorativeStyle.VINTAGE_PAPER -> {
                    rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                        drawCircle(
                            color = fillColor,
                            radius = radiusPx * 0.28f,
                            center = Offset(x, y)
                        )
                        drawOval(
                            color = fillColor.copy(alpha = effectiveAlpha * 0.65f),
                            topLeft = Offset(x - radiusPx * 0.55f, y - radiusPx * 0.18f),
                            size = Size(radiusPx * 1.1f, radiusPx * 0.36f)
                        )
                    }
                }
                DecorativeStyle.RIBBON -> {
                    rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                        drawOval(
                            color = fillColor,
                            topLeft = Offset(x - radiusPx * 0.68f, y - radiusPx * 0.28f),
                            size = Size(radiusPx * 0.62f, radiusPx * 0.56f)
                        )
                        drawOval(
                            color = fillColor,
                            topLeft = Offset(x + radiusPx * 0.06f, y - radiusPx * 0.28f),
                            size = Size(radiusPx * 0.62f, radiusPx * 0.56f)
                        )
                        drawCircle(
                            color = fillColor.copy(alpha = (effectiveAlpha * 1.2f).coerceAtMost(0.45f)),
                            radius = radiusPx * 0.16f,
                            center = Offset(x, y)
                        )
                    }
                }
                DecorativeStyle.PETALS -> {
                    rotate(degrees = rotationDeg, pivot = Offset(x, y)) {
                        if (p.isAccent) {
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
    }
}
