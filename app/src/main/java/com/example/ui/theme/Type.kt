package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

private fun safeFontFamily(
    resId: Int,
    fallback: FontFamily,
    weights: List<FontWeight> = listOf(
        FontWeight.Normal,
        FontWeight.Medium,
        FontWeight.SemiBold,
        FontWeight.Bold
    )
): FontFamily = try {
    FontFamily(weights.map { Font(resId, it) })
} catch (_: Throwable) {
    fallback
}

val DisplayFontFamily: FontFamily = safeFontFamily(R.font.playfair_display, FontFamily.Serif)
val BodyFontFamily: FontFamily = safeFontFamily(R.font.plus_jakarta_sans, FontFamily.SansSerif)

val MerriweatherFontFamily: FontFamily = safeFontFamily(R.font.merriweather, FontFamily.Serif)
val DmSansFontFamily: FontFamily = safeFontFamily(R.font.dm_sans, FontFamily.SansSerif)
val ManropeFontFamily: FontFamily = safeFontFamily(R.font.manrope, FontFamily.SansSerif)
val NunitoSansFontFamily: FontFamily = safeFontFamily(R.font.nunito_sans, FontFamily.SansSerif)
val PoppinsFontFamily: FontFamily = safeFontFamily(R.font.poppins, FontFamily.SansSerif)
val CormorantGaramondFontFamily: FontFamily = safeFontFamily(R.font.cormorant_garamond, FontFamily.Serif)
val SourceSans3FontFamily: FontFamily = safeFontFamily(R.font.source_sans_3, FontFamily.SansSerif)
val InterFontFamily: FontFamily = safeFontFamily(R.font.inter, FontFamily.SansSerif)
val LoraFontFamily: FontFamily = safeFontFamily(R.font.lora, FontFamily.Serif)
val LibreBaskervilleFontFamily: FontFamily = safeFontFamily(R.font.libre_baskerville, FontFamily.Serif)
val SourceSerif4FontFamily: FontFamily = safeFontFamily(R.font.source_serif_4, FontFamily.Serif)
val SpaceGroteskFontFamily: FontFamily = safeFontFamily(R.font.space_grotesk, FontFamily.SansSerif)
val CourierPrimeFontFamily: FontFamily = safeFontFamily(R.font.courier_prime, FontFamily.Monospace)

@Immutable
data class ThemeTypographySpec(
    val headingFontName: String,
    val bodyFontName: String,
    val uiFontName: String,
    val headingFont: FontFamily,
    val bodyFont: FontFamily,
    val uiFont: FontFamily = bodyFont,
    val headingWeight: FontWeight = FontWeight.Bold,
    val bodyWeight: FontWeight = FontWeight.Normal,
    val uiWeight: FontWeight = FontWeight.SemiBold,
    val headingLetterSpacing: TextUnit = (-0.25).sp,
    val bodyLineHeightScale: Float = 1.0f,
    val fontScale: Float = 1.0f,
    val headingFallback: String = "serif",
    val bodyFallback: String = "sans-serif"
)

fun typographySpecFor(theme: AppTheme): ThemeTypographySpec = when (theme) {
    AppTheme.FOREST -> ThemeTypographySpec(
        headingFontName = "Merriweather",
        bodyFontName = "DM Sans",
        uiFontName = "DM Sans",
        headingFont = MerriweatherFontFamily,
        bodyFont = DmSansFontFamily,
        uiFont = DmSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = (-0.3).sp,
        bodyLineHeightScale = 1.04f,
        fontScale = 1.0f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.ROSE -> ThemeTypographySpec(
        headingFontName = "Playfair Display",
        bodyFontName = "DM Sans",
        uiFontName = "DM Sans",
        headingFont = DisplayFontFamily,
        bodyFont = DmSansFontFamily,
        uiFont = DmSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.0.sp,
        bodyLineHeightScale = 1.04f,
        fontScale = 1.0f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.LAVENDER -> ThemeTypographySpec(
        headingFontName = "Manrope",
        bodyFontName = "Nunito Sans",
        uiFontName = "Manrope",
        headingFont = ManropeFontFamily,
        bodyFont = NunitoSansFontFamily,
        uiFont = ManropeFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = (-0.25).sp,
        bodyLineHeightScale = 1.05f,
        fontScale = 1.0f,
        headingFallback = "sans-serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.TULIP -> ThemeTypographySpec(
        headingFontName = "Poppins",
        bodyFontName = "Poppins",
        uiFontName = "Poppins",
        headingFont = PoppinsFontFamily,
        bodyFont = PoppinsFontFamily,
        uiFont = PoppinsFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = (-0.2).sp,
        bodyLineHeightScale = 1.03f,
        fontScale = 0.99f,
        headingFallback = "sans-serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.VINTAGE_LOVE_LETTERS -> ThemeTypographySpec(
        headingFontName = "Cormorant Garamond",
        bodyFontName = "Source Sans 3",
        uiFontName = "Source Sans 3",
        headingFont = CormorantGaramondFontFamily,
        bodyFont = SourceSans3FontFamily,
        uiFont = SourceSans3FontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.25.sp,
        bodyLineHeightScale = 1.08f,
        fontScale = 1.04f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.MIDNIGHT_ROMANCE -> ThemeTypographySpec(
        headingFontName = "Playfair Display",
        bodyFontName = "Manrope",
        uiFontName = "Manrope",
        headingFont = DisplayFontFamily,
        bodyFont = ManropeFontFamily,
        uiFont = ManropeFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.1.sp,
        bodyLineHeightScale = 1.05f,
        fontScale = 1.0f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.KOREAN_COUPLE -> ThemeTypographySpec(
        headingFontName = "Nunito Sans",
        bodyFontName = "Nunito Sans",
        uiFontName = "Nunito Sans",
        headingFont = NunitoSansFontFamily,
        bodyFont = NunitoSansFontFamily,
        uiFont = NunitoSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = (-0.1).sp,
        bodyLineHeightScale = 1.06f,
        fontScale = 1.01f,
        headingFallback = "sans-serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.POLAROID_MEMORIES -> ThemeTypographySpec(
        headingFontName = "Courier Prime",
        bodyFontName = "DM Sans",
        uiFontName = "DM Sans",
        headingFont = CourierPrimeFontFamily,
        bodyFont = DmSansFontFamily,
        uiFont = DmSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.2.sp,
        bodyLineHeightScale = 1.05f,
        fontScale = 0.99f,
        headingFallback = "monospace",
        bodyFallback = "sans-serif"
    )
    AppTheme.ETERNAL_LOVE -> ThemeTypographySpec(
        headingFontName = "Cormorant Garamond",
        bodyFontName = "Inter",
        uiFontName = "Inter",
        headingFont = CormorantGaramondFontFamily,
        bodyFont = InterFontFamily,
        uiFont = InterFontFamily,
        headingWeight = FontWeight.SemiBold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.Medium,
        headingLetterSpacing = 0.3.sp,
        bodyLineHeightScale = 1.06f,
        fontScale = 1.02f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.PINK_BLOSSOM_DREAMS -> ThemeTypographySpec(
        headingFontName = "Lora",
        bodyFontName = "Nunito Sans",
        uiFontName = "Nunito Sans",
        headingFont = LoraFontFamily,
        bodyFont = NunitoSansFontFamily,
        uiFont = NunitoSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.0.sp,
        bodyLineHeightScale = 1.06f,
        fontScale = 1.01f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.OLD_MONEY_ROMANCE -> ThemeTypographySpec(
        headingFontName = "Libre Baskerville",
        bodyFontName = "Source Sans 3",
        uiFontName = "Source Sans 3",
        headingFont = LibreBaskervilleFontFamily,
        bodyFont = SourceSans3FontFamily,
        uiFont = SourceSans3FontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.15.sp,
        bodyLineHeightScale = 1.05f,
        fontScale = 1.0f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.MOONLIGHT_MEMORIES -> ThemeTypographySpec(
        headingFontName = "Cormorant Garamond",
        bodyFontName = "Manrope",
        uiFontName = "Manrope",
        headingFont = CormorantGaramondFontFamily,
        bodyFont = ManropeFontFamily,
        uiFont = ManropeFontFamily,
        headingWeight = FontWeight.SemiBold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.Medium,
        headingLetterSpacing = 0.25.sp,
        bodyLineHeightScale = 1.07f,
        fontScale = 1.02f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.PARISIAN_LOVE_STORY -> ThemeTypographySpec(
        headingFontName = "Playfair Display",
        bodyFontName = "DM Sans",
        uiFontName = "DM Sans",
        headingFont = DisplayFontFamily,
        bodyFont = DmSansFontFamily,
        uiFont = DmSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.15.sp,
        bodyLineHeightScale = 1.05f,
        fontScale = 1.01f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.DARK_ACADEMIA_ROMANCE -> ThemeTypographySpec(
        headingFontName = "Source Serif 4",
        bodyFontName = "Source Sans 3",
        uiFontName = "Source Sans 3",
        headingFont = SourceSerif4FontFamily,
        bodyFont = SourceSans3FontFamily,
        uiFont = SourceSans3FontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.1.sp,
        bodyLineHeightScale = 1.07f,
        fontScale = 1.01f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.COQUETTE_PINK_DIARY -> ThemeTypographySpec(
        headingFontName = "Cormorant Garamond",
        bodyFontName = "Nunito Sans",
        uiFontName = "Nunito Sans",
        headingFont = CormorantGaramondFontFamily,
        bodyFont = NunitoSansFontFamily,
        uiFont = NunitoSansFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = 0.2.sp,
        bodyLineHeightScale = 1.06f,
        fontScale = 1.03f,
        headingFallback = "serif",
        bodyFallback = "sans-serif"
    )
    AppTheme.OUR_LITTLE_UNIVERSE -> ThemeTypographySpec(
        headingFontName = "Space Grotesk",
        bodyFontName = "Inter",
        uiFontName = "Space Grotesk",
        headingFont = SpaceGroteskFontFamily,
        bodyFont = InterFontFamily,
        uiFont = SpaceGroteskFontFamily,
        headingWeight = FontWeight.Bold,
        bodyWeight = FontWeight.Normal,
        uiWeight = FontWeight.SemiBold,
        headingLetterSpacing = (-0.35).sp,
        bodyLineHeightScale = 1.04f,
        fontScale = 0.99f,
        headingFallback = "sans-serif",
        bodyFallback = "sans-serif"
    )
}

fun buildTypography(spec: ThemeTypographySpec): Typography {
    val fs = spec.fontScale.coerceIn(0.9f, 1.12f)
    val lhs = spec.bodyLineHeightScale.coerceIn(0.95f, 1.25f)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = spec.headingWeight,
            fontSize = (44f * fs).sp,
            lineHeight = (50f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        displayMedium = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = spec.headingWeight,
            fontSize = (36f * fs).sp,
            lineHeight = (42f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        displaySmall = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = spec.headingWeight,
            fontSize = (30f * fs).sp,
            lineHeight = (36f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        headlineLarge = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = spec.headingWeight,
            fontSize = (28f * fs).sp,
            lineHeight = (34f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        headlineMedium = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = (24f * fs).sp,
            lineHeight = (31f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        headlineSmall = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * fs).sp,
            lineHeight = (27f * fs).sp,
            letterSpacing = spec.headingLetterSpacing
        ),
        titleLarge = TextStyle(
            fontFamily = spec.headingFont,
            fontWeight = FontWeight.Bold,
            fontSize = (18f * fs).sp,
            lineHeight = (24f * fs).sp,
            letterSpacing = spec.headingLetterSpacing * 0.5f
        ),
        titleMedium = TextStyle(
            fontFamily = spec.uiFont,
            fontWeight = spec.uiWeight,
            fontSize = (16f * fs).sp,
            lineHeight = (22f * fs * lhs).sp
        ),
        titleSmall = TextStyle(
            fontFamily = spec.uiFont,
            fontWeight = spec.uiWeight,
            fontSize = (14f * fs).sp,
            lineHeight = (20f * fs * lhs).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = spec.bodyFont,
            fontWeight = spec.bodyWeight,
            fontSize = (15f * fs).sp,
            lineHeight = (22f * fs * lhs).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = spec.bodyFont,
            fontWeight = spec.bodyWeight,
            fontSize = (13.5f * fs).sp,
            lineHeight = (19.5f * fs * lhs).sp
        ),
        bodySmall = TextStyle(
            fontFamily = spec.bodyFont,
            fontWeight = spec.bodyWeight,
            fontSize = (12f * fs).sp,
            lineHeight = (16.5f * fs * lhs).sp
        ),
        labelLarge = TextStyle(
            fontFamily = spec.uiFont,
            fontWeight = spec.uiWeight,
            fontSize = (14f * fs).sp,
            lineHeight = (20f * fs).sp
        ),
        labelMedium = TextStyle(
            fontFamily = spec.uiFont,
            fontWeight = spec.uiWeight,
            fontSize = (12f * fs).sp,
            lineHeight = (16f * fs).sp
        ),
        labelSmall = TextStyle(
            fontFamily = spec.uiFont,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * fs).sp,
            lineHeight = (14f * fs).sp
        )
    )
}

fun typographyFor(theme: AppTheme): Typography = buildTypography(typographySpecFor(theme))

val PicnicTypography: Typography = typographyFor(AppTheme.LAVENDER)
