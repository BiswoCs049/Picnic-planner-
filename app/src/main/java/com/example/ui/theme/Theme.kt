package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class AppTheme(
    val id: String,
    val label: String,
    val subtitle: String
) {
    FOREST("forest", "Forest", "Pine & meadow emerald"),
    ROSE("rose", "Rose", "Velvet blush & ruby rose"),
    LAVENDER("lavender", "Lavender", "Obsidian violet & mist"),
    TULIP("tulip", "Tulip", "Sunset coral & warm gold"),

    VINTAGE_LOVE_LETTERS("vintage_love_letters", "Vintage Love Letters 💌", "Parchment, crimson ink & wax seal"),
    MIDNIGHT_ROMANCE("midnight_romance", "Midnight Romance 🌙", "Deep sapphire, velvet & starlight"),
    KOREAN_COUPLE("korean_couple", "Korean Couple Aesthetic 🎀", "Pastel peach, soft blossom & cafe cream"),
    POLAROID_MEMORIES("polaroid_memories", "Polaroid Memories 📸", "Nostalgic teal, retro film & vintage sepia"),
    ETERNAL_LOVE("eternal_love", "Eternal Love 🤍", "Pure ivory, pearl white & frosted silver"),
    PINK_BLOSSOM_DREAMS("pink_blossom_dreams", "Pink Blossom Dreams 🌸", "Sakura petals, bubblegum & soft glow"),
    OLD_MONEY_ROMANCE("old_money_romance", "Old Money Romance 🥂", "Classic racing green, gold & warm champagne"),
    MOONLIGHT_MEMORIES("moonlight_memories", "Moonlight & Memories 🌙", "Luminous indigo, silver mist & quiet night"),
    PARISIAN_LOVE_STORY("parisian_love_story", "Parisian Love Story 🗼", "Vintage wine, bistro warm lights & cafe dusk"),
    DARK_ACADEMIA_ROMANCE("dark_academia_romance", "Dark Academia Romance 🖤", "Mahogany, tweed, leather & antique gold"),
    COQUETTE_PINK_DIARY("coquette_pink_diary", "Coquette Pink Diary 🎀", "Ballet ribbon, baby pink & lace sugar"),
    OUR_LITTLE_UNIVERSE("our_little_universe", "Our Little Universe ✨", "Celestial violet, galaxy glow & stardust");

    companion object {
        fun fromId(raw: String?): AppTheme =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: LAVENDER
    }
}

@Immutable
data class AppThemePalette(
    val theme: AppTheme,
    val lightScheme: ColorScheme,
    val darkScheme: ColorScheme,
    val darkBgGradient: List<Color>,
    val lightBgGradient: List<Color>,
    val heroGradient: List<Color>,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val petalColors: List<Color>,
    val swatchPrimary: Color,
    val swatchSecondary: Color
)

private val ForestLightColorScheme = lightColorScheme(
    primary = Color(0xFF1B6B46),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F3DC),
    onPrimaryContainer = Color(0xFF0A2E1C),
    secondary = Color(0xFF2D6A4F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F5E6),
    onSecondaryContainer = Color(0xFF0E3320),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF291704),
    background = Color(0xFFF4F8F4),
    onBackground = Color(0xFF112118),
    surface = Color(0xFFFAFDFA),
    onSurface = Color(0xFF112118),
    surfaceVariant = Color(0xFFE3EFE5),
    onSurfaceVariant = Color(0xFF425A4B),
    outline = Color(0xFFB6CEBD),
    outlineVariant = Color(0xFFCEE0D3),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val ForestDarkColorScheme = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF052E1E),
    primaryContainer = Color(0xFF144530),
    onPrimaryContainer = Color(0xFFD8F3DC),
    secondary = Color(0xFF86EFAC),
    onSecondary = Color(0xFF072B17),
    secondaryContainer = Color(0xFF163D28),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = HarvestAmberBright,
    onTertiary = Color(0xFF281904),
    tertiaryContainer = HarvestAmberContainer,
    onTertiaryContainer = HarvestAmberBright,
    background = Color(0xFF0A1510),
    onBackground = Color(0xFFECF7F0),
    surface = Color(0xFF13241C),
    onSurface = Color(0xFFECF7F0),
    surfaceVariant = Color(0xFF1D3529),
    onSurfaceVariant = Color(0xFFA7C6B5),
    outline = Color(0xFF335B47),
    outlineVariant = Color(0xFF234232),
    error = BerryCrimson,
    onError = Color(0xFF3B0917),
    errorContainer = BerryCrimsonContainer,
    onErrorContainer = Color(0xFFFFD6DF)
)

private val RoseLightColorScheme = lightColorScheme(
    primary = Color(0xFFBE185D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE7F3),
    onPrimaryContainer = Color(0xFF4C0524),
    secondary = Color(0xFFE11D48),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4EC),
    onSecondaryContainer = Color(0xFF4D0B21),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF2B1805),
    background = Color(0xFFFCF3F6),
    onBackground = Color(0xFF2A101B),
    surface = Color(0xFFFFFAFC),
    onSurface = Color(0xFF2A101B),
    surfaceVariant = Color(0xFFF5E2E9),
    onSurfaceVariant = Color(0xFF6B4655),
    outline = Color(0xFFDFBAC8),
    outlineVariant = Color(0xFFECD0DB),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val RoseDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF472B6),
    onPrimary = Color(0xFF3E0721),
    primaryContainer = Color(0xFF5A1636),
    onPrimaryContainer = Color(0xFFFCE7F3),
    secondary = Color(0xFFFBCFE8),
    onSecondary = Color(0xFF420A26),
    secondaryContainer = Color(0xFF45162C),
    onSecondaryContainer = Color(0xFFFDF2F8),
    tertiary = HarvestAmberBright,
    onTertiary = Color(0xFF281904),
    tertiaryContainer = HarvestAmberContainer,
    onTertiaryContainer = HarvestAmberBright,
    background = Color(0xFF160A10),
    onBackground = Color(0xFFFDF2F6),
    surface = Color(0xFF26131D),
    onSurface = Color(0xFFFDF2F6),
    surfaceVariant = Color(0xFF381C2B),
    onSurfaceVariant = Color(0xFFD9B2C2),
    outline = Color(0xFF69354D),
    outlineVariant = Color(0xFF4B2436),
    error = Color(0xFFFF7A93),
    onError = Color(0xFF3B0917),
    errorContainer = BerryCrimsonContainer,
    onErrorContainer = Color(0xFFFFD6DF)
)

private val LavenderLightColorScheme = lightColorScheme(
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

private val LavenderDarkColorScheme = darkColorScheme(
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

private val TulipLightColorScheme = lightColorScheme(
    primary = Color(0xFFCF4520),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5DC),
    onPrimaryContainer = Color(0xFF4A1306),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451F03),
    tertiary = Color(0xFFBE185D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE7F3),
    onTertiaryContainer = Color(0xFF3B091D),
    background = Color(0xFFFFF6F2),
    onBackground = Color(0xFF2A140E),
    surface = Color(0xFFFFFBFA),
    onSurface = Color(0xFF2A140E),
    surfaceVariant = Color(0xFFF7E4DC),
    onSurfaceVariant = Color(0xFF6B483D),
    outline = Color(0xFFE4BCAE),
    outlineVariant = Color(0xFFF0D0C5),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val TulipDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF8A65),
    onPrimary = Color(0xFF3F1105),
    primaryContainer = Color(0xFF5D2110),
    onPrimaryContainer = Color(0xFFFFE5DC),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF352002),
    secondaryContainer = Color(0xFF492F08),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFFF472B6),
    onTertiary = Color(0xFF3A0820),
    tertiaryContainer = Color(0xFF4F1731),
    onTertiaryContainer = Color(0xFFFCE7F3),
    background = Color(0xFF180D0A),
    onBackground = Color(0xFFFFF3EE),
    surface = Color(0xFF291712),
    onSurface = Color(0xFFFFF3EE),
    surfaceVariant = Color(0xFF3C221A),
    onSurfaceVariant = Color(0xFFDAB6A9),
    outline = Color(0xFF6E3C2D),
    outlineVariant = Color(0xFF4F2A1F),
    error = BerryCrimson,
    onError = Color(0xFF3B0917),
    errorContainer = BerryCrimsonContainer,
    onErrorContainer = Color(0xFFFFD6DF)
)

fun paletteFor(theme: AppTheme): AppThemePalette = when (theme) {
    AppTheme.FOREST -> AppThemePalette(
        theme = AppTheme.FOREST,
        lightScheme = ForestLightColorScheme,
        darkScheme = ForestDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF07130E), Color(0xFF0F261B), Color(0xFF0A1510)),
        lightBgGradient = listOf(Color(0xFFF5FAF5), Color(0xFFE3F4E7), Color(0xFFF4F8F4)),
        heroGradient = listOf(Color(0xFF0E3824), Color(0xFF1B6B46), Color(0xFF2D936C)),
        glowPrimary = Color(0xFF2D936C),
        glowSecondary = Color(0xFF86EFAC),
        petalColors = listOf(Color(0xFF86EFAC), Color(0xFF34D399), Color(0xFFD8F3DC)),
        swatchPrimary = Color(0xFF1B6B46),
        swatchSecondary = Color(0xFF6EE7B7)
    )
    AppTheme.ROSE -> AppThemePalette(
        theme = AppTheme.ROSE,
        lightScheme = RoseLightColorScheme,
        darkScheme = RoseDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF16080F), Color(0xFF2B101F), Color(0xFF140910)),
        lightBgGradient = listOf(Color(0xFFFFF5F8), Color(0xFFFCE7F0), Color(0xFFFCF3F6)),
        heroGradient = listOf(Color(0xFF5D1333), Color(0xFFBE185D), Color(0xFFEC4899)),
        glowPrimary = Color(0xFFEC4899),
        glowSecondary = Color(0xFFFBCFE8),
        petalColors = listOf(Color(0xFFF9A8D4), Color(0xFFF472B6), Color(0xFFFCE7F3)),
        swatchPrimary = Color(0xFFBE185D),
        swatchSecondary = Color(0xFFF472B6)
    )
    AppTheme.LAVENDER -> AppThemePalette(
        theme = AppTheme.LAVENDER,
        lightScheme = LavenderLightColorScheme,
        darkScheme = LavenderDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF0E081C), Color(0xFF170D32), Color(0xFF0B0714)),
        lightBgGradient = listOf(Color(0xFFF6F3FC), Color(0xFFEDE6FA), Color(0xFFF3F1FA)),
        heroGradient = listOf(ForestDeep, Color(0xFF471894), ForestPrimary),
        glowPrimary = ForestPrimary,
        glowSecondary = SakuraBlossom,
        petalColors = listOf(SakuraPetal, SakuraBlossom, Color(0xFFE7DCFF)),
        swatchPrimary = ForestPrimary,
        swatchSecondary = SageMedium
    )
    AppTheme.TULIP -> AppThemePalette(
        theme = AppTheme.TULIP,
        lightScheme = TulipLightColorScheme,
        darkScheme = TulipDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF190C08), Color(0xFF2F1710), Color(0xFF160B08)),
        lightBgGradient = listOf(Color(0xFFFFF8F4), Color(0xFFFFE9DE), Color(0xFFFFF6F2)),
        heroGradient = listOf(Color(0xFF6B2010), Color(0xFFCF4520), Color(0xFFF59E0B)),
        glowPrimary = Color(0xFFEA580C),
        glowSecondary = Color(0xFFFBBF24),
        petalColors = listOf(Color(0xFFFCA5A5), Color(0xFFFF8A65), Color(0xFFFDE68A)),
        swatchPrimary = Color(0xFFCF4520),
        swatchSecondary = Color(0xFFFBBF24)
    )
    else -> paletteFor(AppTheme.LAVENDER)
}

val LocalAppThemePalette = staticCompositionLocalOf { paletteFor(AppTheme.LAVENDER) }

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
    appTheme: AppTheme = AppTheme.LAVENDER,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val palette = paletteFor(appTheme)
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> palette.darkScheme
        else -> palette.lightScheme
    }
    CompositionLocalProvider(LocalAppThemePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PicnicTypography,
            shapes = PicnicShapes,
            content = content
        )
    }
}
