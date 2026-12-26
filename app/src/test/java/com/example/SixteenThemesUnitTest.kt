package com.example

import com.example.ui.theme.AppTheme
import com.example.ui.theme.buildTypography
import com.example.ui.theme.paletteFor
import com.example.ui.theme.shapesFor
import com.example.ui.theme.typographyFor
import com.example.ui.theme.typographySpecFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UNIT TESTS — Pure JVM verification of the 16-theme registry, typography specs,
 * shape builders, ID normalization, and fallback safety.
 */
class SixteenThemesUnitTest {

    @Test
    fun registry_containsExactlySixteenUniqueThemes() {
        val themes = AppTheme.entries
        assertEquals(16, themes.size)
        assertEquals(16, themes.map { it.id }.toSet().size)
        assertEquals(16, themes.map { it.label }.toSet().size)
        themes.forEach { theme ->
            assertTrue("Theme id blank for $theme", theme.id.isNotBlank())
            assertTrue("Theme label blank for $theme", theme.label.isNotBlank())
            assertTrue("Theme subtitle blank for $theme", theme.subtitle.isNotBlank())
            assertTrue("Theme category blank for $theme", theme.category.isNotBlank())
        }
    }

    @Test
    fun fromId_supportsUnderscoresHyphensCaseInsensitivityAndFallback() {
        AppTheme.entries.forEach { theme ->
            assertEquals(theme, AppTheme.fromId(theme.id))
            assertEquals(theme, AppTheme.fromId(theme.id.uppercase()))
            assertEquals(theme, AppTheme.fromId(theme.id.replace('_', '-')))
            assertEquals(theme, AppTheme.fromId("  ${theme.id}  "))
            assertEquals(theme, AppTheme.fromId(theme.name))
            assertTrue(AppTheme.isValidId(theme.id))
            assertTrue(AppTheme.isValidId(theme.id.replace('_', '-')))
        }

        // Invalid / missing IDs must safely fall back to default
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId(null))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId(""))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId("   "))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId("nonexistent_theme"))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId("<script>alert(1)</script>"))
        assertFalse(AppTheme.isValidId(null))
        assertFalse(AppTheme.isValidId(""))
        assertFalse(AppTheme.isValidId("unknown"))
    }

    @Test
    fun allSixteenThemes_haveUniqueLightAndDarkPalettesAndFourSwatches() {
        val lightSignatures = mutableSetOf<String>()
        val darkSignatures = mutableSetOf<String>()
        AppTheme.entries.forEach { theme ->
            val palette = paletteFor(theme)
            assertEquals(theme, palette.theme)
            assertEquals("Expected 4 swatches for $theme", 4, palette.swatches.size)
            assertEquals(3, palette.darkBgGradient.size)
            assertEquals(3, palette.lightBgGradient.size)
            assertEquals(3, palette.heroGradient.size)
            assertTrue(palette.petalColors.size >= 3)

            val lightSig = "${palette.lightScheme.primary.value}_${palette.lightScheme.background.value}_${palette.lightScheme.secondary.value}"
            val darkSig = "${palette.darkScheme.primary.value}_${palette.darkScheme.background.value}_${palette.darkScheme.secondary.value}"
            assertTrue("Duplicate light palette detected for $theme", lightSignatures.add(lightSig))
            assertTrue("Duplicate dark palette detected for $theme", darkSignatures.add(darkSig))
        }
        assertEquals(16, lightSignatures.size)
        assertEquals(16, darkSignatures.size)
    }

    @Test
    fun allSixteenThemes_defineCompleteTypographyAndShapes() {
        AppTheme.entries.forEach { theme ->
            val spec = typographySpecFor(theme)
            assertTrue(spec.headingFontName.isNotBlank())
            assertTrue(spec.bodyFontName.isNotBlank())
            assertTrue(spec.uiFontName.isNotBlank())
            assertTrue(spec.headingFallback.isNotBlank())
            assertTrue(spec.bodyFallback.isNotBlank())

            val typo = typographyFor(theme)
            assertEquals(spec.headingFont, typo.displayLarge.fontFamily)
            assertEquals(spec.headingFont, typo.displaySmall.fontFamily)
            assertEquals(spec.headingFont, typo.headlineMedium.fontFamily)
            assertEquals(spec.headingFont, typo.titleLarge.fontFamily)
            assertEquals(spec.bodyFont, typo.bodyLarge.fontFamily)
            assertEquals(spec.bodyFont, typo.bodyMedium.fontFamily)
            assertEquals(spec.bodyFont, typo.bodySmall.fontFamily)
            assertEquals(spec.uiFont, typo.titleMedium.fontFamily)
            assertEquals(spec.uiFont, typo.labelLarge.fontFamily)
            assertEquals(spec.uiFont, typo.labelSmall.fontFamily)

            val shapes = shapesFor(paletteFor(theme))
            assertNotEquals(shapes.small, shapes.extraLarge)
        }
    }

    @Test
    fun buildTypography_clampsExtremeScaleValuesSafely() {
        val base = typographySpecFor(AppTheme.FOREST)
        val tiny = buildTypography(base.copy(fontScale = 0.2f, bodyLineHeightScale = 0.2f))
        val huge = buildTypography(base.copy(fontScale = 5.0f, bodyLineHeightScale = 5.0f))

        assertEquals(15f * 0.9f, tiny.bodyLarge.fontSize.value, 0.01f)
        assertEquals(15f * 1.12f, huge.bodyLarge.fontSize.value, 0.01f)
        assertEquals(22f * 0.9f * 0.95f, tiny.bodyLarge.lineHeight.value, 0.05f)
        assertEquals(22f * 1.12f * 1.25f, huge.bodyLarge.lineHeight.value, 0.05f)
    }
}
