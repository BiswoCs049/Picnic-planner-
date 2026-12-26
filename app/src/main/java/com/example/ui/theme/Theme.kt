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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class DecorativeStyle {
    BOTANICAL,
    PETALS,
    CELESTIAL,
    VINTAGE_PAPER,
    POLAROID,
    MINIMAL_PEARL,
    RIBBON,
    COSMIC_STARS
}

enum class AppTheme(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: String,
    val recommendedDark: Boolean = true
) {
    FOREST("forest", "Forest", "Pine green, emerald & cream", "Nature / Organic", true),
    ROSE("rose", "Rose", "Velvet blush & ruby rose", "Romantic / Elegant", true),
    LAVENDER("lavender", "Lavender", "Obsidian violet, lilac & mist", "Soft / Minimal", true),
    TULIP("tulip", "Tulip", "Sunset coral, warm gold & peach", "Warm / Sunset", true),

    VINTAGE_LOVE_LETTERS("vintage_love_letters", "Vintage Love Letters 💌", "Parchment, crimson ink & wax seal", "Vintage / Nostalgic", false),
    MIDNIGHT_ROMANCE("midnight_romance", "Midnight Romance 🌙", "Deep sapphire, velvet & starlight", "Dark / Romantic", true),
    KOREAN_COUPLE("korean_couple", "Korean Couple Aesthetic 🎀", "Pastel peach, blossom & cafe cream", "Korean / Pastel", false),
    POLAROID_MEMORIES("polaroid_memories", "Polaroid Memories 📸", "Nostalgic teal, retro film & sepia", "Retro / Photography", false),
    ETERNAL_LOVE("eternal_love", "Eternal Love 🤍", "Pure ivory, pearl white & champagne", "Luxury / Minimal", false),
    PINK_BLOSSOM_DREAMS("pink_blossom_dreams", "Pink Blossom Dreams 🌸", "Sakura pink, bubblegum & floral gold", "Floral / Dreamy", false),
    OLD_MONEY_ROMANCE("old_money_romance", "Old Money Romance 🥂", "Racing green, champagne gold & ivory", "Classic / Premium", true),
    MOONLIGHT_MEMORIES("moonlight_memories", "Moonlight & Memories 🌙", "Luminous indigo, silver mist & night", "Celestial / Dreamy", true),
    PARISIAN_LOVE_STORY("parisian_love_story", "Parisian Love Story 🗼", "Vintage wine, bistro beige & gold", "French / Romantic", true),
    DARK_ACADEMIA_ROMANCE("dark_academia_romance", "Dark Academia Romance 🖤", "Mahogany, leather & antique gold", "Dark / Intellectual", true),
    COQUETTE_PINK_DIARY("coquette_pink_diary", "Coquette Pink Diary 🎀", "Ballet pink, lace white & ribbon red", "Coquette / Balletcore", false),
    OUR_LITTLE_UNIVERSE("our_little_universe", "Our Little Universe ✨", "Celestial violet, galaxy & stardust", "Galaxy / Cosmic", true);

    companion object {
        val DEFAULT: AppTheme = LAVENDER

        fun isValidId(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            val normalized = raw.trim().lowercase().replace('-', '_')
            return entries.any {
                it.id.equals(normalized, ignoreCase = true) || it.name.equals(normalized, ignoreCase = true)
            }
        }

        fun fromId(raw: String?): AppTheme {
            if (raw.isNullOrBlank()) return DEFAULT
            val normalized = raw.trim().lowercase().replace('-', '_')
            return entries.firstOrNull {
                it.id.equals(normalized, ignoreCase = true) || it.name.equals(normalized, ignoreCase = true)
            } ?: DEFAULT
        }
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
    val swatchSecondary: Color,
    val swatchTertiary: Color = swatchSecondary,
    val swatchSurface: Color = lightScheme.background,
    val decorativeStyle: DecorativeStyle = DecorativeStyle.PETALS,
    val cornerRadiusScale: Float = 1.0f,
    val borderWidthDp: Float = 1.0f
) {
    val swatches: List<Color>
        get() = listOf(swatchPrimary, swatchSecondary, swatchTertiary, swatchSurface)

    val typographySpec: ThemeTypographySpec
        get() = typographySpecFor(theme)
}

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
    onSurfaceVariant = Color(0xFF3E5647),
    outline = Color(0xFFB6CEBD),
    outlineVariant = Color(0xFFCEE0D3),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val ForestDarkColorScheme = darkColorScheme(
    primary = Color(0xFF52D18E),
    onPrimary = Color(0xFF042617),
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
    background = Color(0xFF071610),
    onBackground = Color(0xFFECF7F0),
    surface = Color(0xFF0F261D),
    onSurface = Color(0xFFECF7F0),
    surfaceVariant = Color(0xFF183629),
    onSurfaceVariant = Color(0xFFA7CBB6),
    outline = Color(0xFF2E5C46),
    outlineVariant = Color(0xFF1F4231),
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
    tertiary = Color(0xFF9F1239),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E6),
    onTertiaryContainer = Color(0xFF3E071B),
    background = Color(0xFFFCF3F6),
    onBackground = Color(0xFF2A101B),
    surface = Color(0xFFFFFAFC),
    onSurface = Color(0xFF2A101B),
    surfaceVariant = Color(0xFFF5E2E9),
    onSurfaceVariant = Color(0xFF664050),
    outline = Color(0xFFDFBAC8),
    outlineVariant = Color(0xFFECD0DB),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val RoseDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF472B6),
    onPrimary = Color(0xFF3E0721),
    primaryContainer = Color(0xFF5D1333),
    onPrimaryContainer = Color(0xFFFCE7F3),
    secondary = Color(0xFFFBCFE8),
    onSecondary = Color(0xFF420A26),
    secondaryContainer = Color(0xFF4A142C),
    onSecondaryContainer = Color(0xFFFDF2F8),
    tertiary = Color(0xFFFB7185),
    onTertiary = Color(0xFF3D0618),
    tertiaryContainer = Color(0xFF5A1026),
    onTertiaryContainer = Color(0xFFFFE4E6),
    background = Color(0xFF1D0411),
    onBackground = Color(0xFFFDF2F6),
    surface = Color(0xFF2E0B1E),
    onSurface = Color(0xFFFDF2F6),
    surfaceVariant = Color(0xFF42142D),
    onSurfaceVariant = Color(0xFFE3B3C6),
    outline = Color(0xFF752F52),
    outlineVariant = Color(0xFF521E38),
    error = Color(0xFFFF8BA0),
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
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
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
    primary = Color(0xFFC2410C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5D4),
    onPrimaryContainer = Color(0xFF431407),
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451F03),
    tertiary = Color(0xFFBE185D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE7F3),
    onTertiaryContainer = Color(0xFF3B091D),
    background = Color(0xFFFFF6F0),
    onBackground = Color(0xFF2C140A),
    surface = Color(0xFFFFFBFA),
    onSurface = Color(0xFF2C140A),
    surfaceVariant = Color(0xFFF9E5D8),
    onSurfaceVariant = Color(0xFF6B4333),
    outline = Color(0xFFE4BCAE),
    outlineVariant = Color(0xFFF0D0C5),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val TulipDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFB923C),
    onPrimary = Color(0xFF3B1203),
    primaryContainer = Color(0xFF6B240B),
    onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF352002),
    secondaryContainer = Color(0xFF4F3108),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFFF472B6),
    onTertiary = Color(0xFF3A0820),
    tertiaryContainer = Color(0xFF4F1731),
    onTertiaryContainer = Color(0xFFFCE7F3),
    background = Color(0xFF1F0C05),
    onBackground = Color(0xFFFFF3EB),
    surface = Color(0xFF30140A),
    onSurface = Color(0xFFFFF3EB),
    surfaceVariant = Color(0xFF452012),
    onSurfaceVariant = Color(0xFFE6BFA9),
    outline = Color(0xFF7D3D23),
    outlineVariant = Color(0xFF592A17),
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
        darkBgGradient = listOf(Color(0xFF05140E), Color(0xFF0E2B1E), Color(0xFF071610)),
        lightBgGradient = listOf(Color(0xFFF5FAF5), Color(0xFFE1F3E5), Color(0xFFF4F8F4)),
        heroGradient = listOf(Color(0xFF0B3823), Color(0xFF1B6B46), Color(0xFF2D936C)),
        glowPrimary = Color(0xFF2D936C),
        glowSecondary = Color(0xFF86EFAC),
        petalColors = listOf(Color(0xFF86EFAC), Color(0xFF34D399), Color(0xFFD8F3DC)),
        swatchPrimary = Color(0xFF1B6B46),
        swatchSecondary = Color(0xFF52D18E),
        swatchTertiary = Color(0xFF0B3823),
        swatchSurface = Color(0xFFF4F8F4),
        decorativeStyle = DecorativeStyle.BOTANICAL,
        cornerRadiusScale = 1.0f,
        borderWidthDp = 1.0f
    )
    AppTheme.ROSE -> AppThemePalette(
        theme = AppTheme.ROSE,
        lightScheme = RoseLightColorScheme,
        darkScheme = RoseDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF1E0412), Color(0xFF3C0C25), Color(0xFF16040E)),
        lightBgGradient = listOf(Color(0xFFFFF5F8), Color(0xFFFCE7F0), Color(0xFFFCF3F6)),
        heroGradient = listOf(Color(0xFF5D1333), Color(0xFFBE185D), Color(0xFFEC4899)),
        glowPrimary = Color(0xFFEC4899),
        glowSecondary = Color(0xFFFBCFE8),
        petalColors = listOf(Color(0xFFF9A8D4), Color(0xFFF472B6), Color(0xFFFCE7F3)),
        swatchPrimary = Color(0xFFBE185D),
        swatchSecondary = Color(0xFFF472B6),
        swatchTertiary = Color(0xFF5D1333),
        swatchSurface = Color(0xFFFCF3F6),
        decorativeStyle = DecorativeStyle.PETALS,
        cornerRadiusScale = 1.15f,
        borderWidthDp = 1.0f
    )
    AppTheme.LAVENDER -> AppThemePalette(
        theme = AppTheme.LAVENDER,
        lightScheme = LavenderLightColorScheme,
        darkScheme = LavenderDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF0E081C), Color(0xFF1A0F38), Color(0xFF0B0714)),
        lightBgGradient = listOf(Color(0xFFF6F3FC), Color(0xFFEDE6FA), Color(0xFFF3F1FA)),
        heroGradient = listOf(ForestDeep, Color(0xFF471894), ForestPrimary),
        glowPrimary = ForestPrimary,
        glowSecondary = SakuraBlossom,
        petalColors = listOf(SakuraPetal, SakuraBlossom, Color(0xFFE7DCFF)),
        swatchPrimary = ForestPrimary,
        swatchSecondary = SageMedium,
        swatchTertiary = Color(0xFF471894),
        swatchSurface = Color(0xFFF3F1FA),
        decorativeStyle = DecorativeStyle.PETALS,
        cornerRadiusScale = 1.05f,
        borderWidthDp = 1.0f
    )
    AppTheme.TULIP -> AppThemePalette(
        theme = AppTheme.TULIP,
        lightScheme = TulipLightColorScheme,
        darkScheme = TulipDarkColorScheme,
        darkBgGradient = listOf(Color(0xFF1F0C05), Color(0xFF3E180B), Color(0xFF1A0A04)),
        lightBgGradient = listOf(Color(0xFFFFF8F4), Color(0xFFFFE5D4), Color(0xFFFFF6F0)),
        heroGradient = listOf(Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFF59E0B)),
        glowPrimary = Color(0xFFEA580C),
        glowSecondary = Color(0xFFFBBF24),
        petalColors = listOf(Color(0xFFFB923C), Color(0xFFFDE047), Color(0xFFFCA5A5)),
        swatchPrimary = Color(0xFFEA580C),
        swatchSecondary = Color(0xFFF59E0B),
        swatchTertiary = Color(0xFFFDE047),
        swatchSurface = Color(0xFFFFF6F0),
        decorativeStyle = DecorativeStyle.PETALS,
        cornerRadiusScale = 1.1f,
        borderWidthDp = 1.0f
    )
    else -> extendedPaletteFor(theme)
}

fun shapesFor(palette: AppThemePalette): Shapes {
    val s = palette.cornerRadiusScale.coerceIn(0.45f, 1.45f)
    return Shapes(
        extraSmall = RoundedCornerShape((8f * s).dp),
        small = RoundedCornerShape((12f * s).dp),
        medium = RoundedCornerShape((16f * s).dp),
        large = RoundedCornerShape((22f * s).dp),
        extraLarge = RoundedCornerShape((28f * s).dp)
    )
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
    val palette = remember(appTheme) { paletteFor(appTheme) }
    val typography = remember(appTheme) { typographyFor(appTheme) }
    val shapes = remember(palette) { shapesFor(palette) }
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
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
