package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.ui.theme.AppTheme
import com.example.ui.theme.DecorativeStyle
import com.example.ui.theme.paletteFor
import com.example.ui.theme.typographySpecFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * WHITE BOX TESTS — Inspects internal palette contrast ratios, luminance boundaries,
 * font asset presence on disk, non-fallback guarantees across all 12 extended themes,
 * and decorative style coverage.
 */
class SixteenThemesWhiteBoxTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = a.luminance()
        val l2 = b.luminance()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    @Test
    fun allThirtyTwoColorSchemes_meetReadableWcagContrast() {
        val minTextContrast = 4.5f
        val failures = mutableListOf<String>()

        AppTheme.entries.forEach { theme ->
            val palette = paletteFor(theme)
            listOf("light" to palette.lightScheme, "dark" to palette.darkScheme).forEach { (mode, scheme) ->
                val checks = listOf(
                    "onBackground/background" to (scheme.onBackground to scheme.background),
                    "onSurface/surface" to (scheme.onSurface to scheme.surface),
                    "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                    "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                    "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                    "onError/error" to (scheme.onError to scheme.error)
                )
                checks.forEach { (label, pair) ->
                    val ratio = contrastRatio(pair.first, pair.second)
                    if (ratio < minTextContrast) {
                        failures.add("${theme.id} [$mode] $label contrast=${"%.2f".format(ratio)} < $minTextContrast")
                    }
                }

                if (mode == "light" && scheme.background.luminance() <= 0.5f) {
                    failures.add("${theme.id} [light] background is not bright (lum=${scheme.background.luminance()})")
                }
                if (mode == "dark" && scheme.background.luminance() >= 0.35f) {
                    failures.add("${theme.id} [dark] background is not dark (lum=${scheme.background.luminance()})")
                }
            }
        }

        assertTrue("Contrast/luminance violations:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun noExtendedThemeFallsBackToLavender() {
        val lavender = paletteFor(AppTheme.LAVENDER)
        AppTheme.entries.filter { it != AppTheme.LAVENDER }.forEach { theme ->
            val p = paletteFor(theme)
            assertNotEquals(
                "Extended theme $theme incorrectly fell back to Lavender light primary",
                lavender.lightScheme.primary,
                p.lightScheme.primary
            )
            assertNotEquals(
                "Extended theme $theme incorrectly fell back to Lavender dark background",
                lavender.darkScheme.background,
                p.darkScheme.background
            )
            assertNotEquals(
                "Extended theme $theme incorrectly shares Lavender hero gradient",
                lavender.heroGradient,
                p.heroGradient
            )
        }
    }

    @Test
    fun allSixteenThemes_coverExpectedDecorativeStylesAndFontVariety() {
        val usedStyles = AppTheme.entries.map { paletteFor(it).decorativeStyle }.toSet()
        assertEquals(
            "Expected all DecorativeStyle values to be used across the 16 themes",
            DecorativeStyle.entries.toSet(),
            usedStyles
        )

        val uniqueHeadingFonts = AppTheme.entries.map { typographySpecFor(it).headingFontName }.toSet()
        val uniqueBodyFonts = AppTheme.entries.map { typographySpecFor(it).bodyFontName }.toSet()
        assertTrue("Expected at least 8 distinct heading font families, found $uniqueHeadingFonts", uniqueHeadingFonts.size >= 8)
        assertTrue("Expected at least 5 distinct body font families, found $uniqueBodyFonts", uniqueBodyFonts.size >= 5)
    }

    @Test
    fun allBundledThemeFontFiles_existAndAreNonEmpty() {
        val requiredFonts = listOf(
            "merriweather.ttf",
            "dm_sans.ttf",
            "manrope.ttf",
            "nunito_sans.ttf",
            "poppins.ttf",
            "cormorant_garamond.ttf",
            "source_sans_3.ttf",
            "inter.ttf",
            "lora.ttf",
            "libre_baskerville.ttf",
            "source_serif_4.ttf",
            "space_grotesk.ttf",
            "courier_prime.ttf",
            "playfair_display.ttf",
            "plus_jakarta_sans.ttf"
        )
        val candidates = listOf(
            File("src/main/res/font"),
            File("app/src/main/res/font")
        )
        val fontDir = candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate res/font directory from ${File(".").absolutePath}")

        requiredFonts.forEach { fileName ->
            val f = File(fontDir, fileName)
            assertTrue("Missing bundled font file: ${f.path}", f.exists())
            assertTrue("Font file is empty/corrupt: ${f.path}", f.length() > 10_000L)
        }
    }
}
