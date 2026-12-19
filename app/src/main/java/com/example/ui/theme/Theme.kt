package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val PicnicLightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = SageSoft,
    onPrimaryContainer = ForestDeep,
    secondary = Color(0xFF6D28D9),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE4FF),
    onSecondaryContainer = ForestDeep,
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = BarkText,
    background = CreamBackground,
    onBackground = BarkText,
    surface = CreamSurface,
    onSurface = BarkText,
    surfaceVariant = CreamSurfaceVariant,
    onSurfaceVariant = MossMutedText,
    outline = CreamOutline,
    outlineVariant = Color(0xFFDCD4EE),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val PicnicDarkColorScheme = darkColorScheme(
    primary = DarkForestPrimary,
    onPrimary = DarkForestOnPrimary,
    primaryContainer = Color(0xFF311866),
    onPrimaryContainer = SageSoft,
    secondary = SageMedium,
    onSecondary = Color(0xFF1E0945),
    secondaryContainer = SakuraDarkSoft,
    onSecondaryContainer = SageSoft,
    tertiary = HarvestAmberBright,
    onTertiary = Color(0xFF281904),
    tertiaryContainer = HarvestAmberContainer,
    onTertiaryContainer = HarvestAmberBright,
    background = DarkForestBg,
    onBackground = DarkForestText,
    surface = DarkForestSurface,
    onSurface = DarkForestText,
    surfaceVariant = DarkForestSurfaceVariant,
    onSurfaceVariant = DarkForestMutedText,
    outline = Color(0xFF47357A),
    outlineVariant = Color(0xFF312457),
    error = BerryCrimson,
    onError = Color(0xFF3B0917),
    errorContainer = BerryCrimsonContainer,
    onErrorContainer = Color(0xFFFFD6DF)
)

val PicnicShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun isPicnicDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
fun adaptiveEmeraldColor(): Color = if (isPicnicDarkTheme()) MeadowEmerald else Color(0xFF15803D)

@Composable
fun adaptiveAmberColor(): Color = if (isPicnicDarkTheme()) HarvestAmber else Color(0xFFB45309)

@Composable
fun adaptiveCrimsonColor(): Color = if (isPicnicDarkTheme()) BerryCrimson else Color(0xFFBE123C)

@Composable
fun adaptiveSkyColor(): Color = if (isPicnicDarkTheme()) SkySlate else Color(0xFF0369A1)

@Composable
fun PicnicPlannerTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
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
