package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val PicnicLightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = SageSoft,
    onPrimaryContainer = ForestDeep,
    secondary = SageMedium,
    onSecondary = Color.White,
    secondaryContainer = SageMuted,
    onSecondaryContainer = ForestDeep,
    tertiary = HarvestAmber,
    onTertiary = Color.White,
    tertiaryContainer = HarvestAmberContainer,
    onTertiaryContainer = BarkText,
    background = CreamBackground,
    onBackground = BarkText,
    surface = CreamSurface,
    onSurface = BarkText,
    surfaceVariant = CreamSurfaceVariant,
    onSurfaceVariant = MossMutedText,
    outline = CreamOutline,
    outlineVariant = Color(0xFFE6E1D6),
    error = BerryCrimson,
    onError = Color.White,
    errorContainer = BerryCrimsonContainer,
    onErrorContainer = BerryCrimson
)

private val PicnicDarkColorScheme = darkColorScheme(
    primary = DarkForestPrimary,
    onPrimary = DarkForestOnPrimary,
    primaryContainer = ForestDeep,
    onPrimaryContainer = SageSoft,
    secondary = SageMedium,
    onSecondary = DarkForestOnPrimary,
    secondaryContainer = DarkForestSurfaceVariant,
    onSecondaryContainer = SageSoft,
    tertiary = HarvestAmber,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF452807),
    onTertiaryContainer = HarvestAmberContainer,
    background = DarkForestBg,
    onBackground = DarkForestText,
    surface = DarkForestSurface,
    onSurface = DarkForestText,
    surfaceVariant = DarkForestSurfaceVariant,
    onSurfaceVariant = DarkForestMutedText,
    outline = Color(0xFF334A3E),
    outlineVariant = Color(0xFF25372E),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val PicnicShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PicnicPlannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PicnicDarkColorScheme
        else -> PicnicLightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PicnicTypography,
        shapes = PicnicShapes,
        content = content
    )
}
