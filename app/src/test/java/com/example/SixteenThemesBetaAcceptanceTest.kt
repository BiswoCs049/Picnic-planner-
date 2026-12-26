package com.example

import com.example.ui.theme.AppTheme
import com.example.ui.theme.ThemePreferenceStore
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
 * BETA ACCEPTANCE TESTS — End-to-end realistic user acceptance scenarios matching
 * the Picnic Planner 16-Theme Final Acceptance Checklist.
 */
class SixteenThemesBetaAcceptanceTest {

    @Test
    fun betaScenarioA_firstTimeGuestPicksVintageThemeAndReopensApp() {
        val deviceStorage = InMemorySharedPreferences()

        // First launch: default Lavender
        val session1 = ThemePreferenceStore(deviceStorage)
        assertEquals(AppTheme.LAVENDER, session1.loadTheme())
        assertTrue(session1.loadDarkMode())

        // User explores Vintage Love Letters in light mode
        session1.saveTheme(AppTheme.VINTAGE_LOVE_LETTERS)
        session1.saveDarkMode(false)

        // Simulated app restart (new store instance over same storage)
        val session2 = ThemePreferenceStore(deviceStorage)
        assertEquals(AppTheme.VINTAGE_LOVE_LETTERS, session2.loadTheme())
        assertFalse(session2.loadDarkMode())
        assertEquals("Cormorant Garamond", typographySpecFor(session2.loadTheme()).headingFontName)
        assertEquals("Source Sans 3", typographySpecFor(session2.loadTheme()).bodyFontName)
    }

    @Test
    fun betaScenarioB_multiAdminWorkspacePreservesEachAdminsAesthetic() {
        val storage = InMemorySharedPreferences()
        val store = ThemePreferenceStore(storage)

        // Super Admin biswo logs in and chooses Old Money Romance (dark)
        val superUid = "biswo-super-uid"
        store.saveTheme(AppTheme.OLD_MONEY_ROMANCE, superUid)
        store.saveDarkMode(true, superUid)

        // Co-admin logs in and chooses Korean Couple Aesthetic (light, petals on)
        val adminUid = "co-admin-uid"
        store.saveTheme(AppTheme.KOREAN_COUPLE, adminUid)
        store.saveDarkMode(false, adminUid)
        store.savePetalsEnabled(true, adminUid)

        // Switch back to Super Admin — their preference is untouched
        assertEquals(AppTheme.OLD_MONEY_ROMANCE, store.loadTheme(superUid))
        assertTrue(store.loadDarkMode(superUid))

        // Switch back to Co-admin — their preference is untouched
        assertEquals(AppTheme.KOREAN_COUPLE, store.loadTheme(adminUid))
        assertFalse(store.loadDarkMode(adminUid))
        assertTrue(store.loadPetalsEnabled(adminUid))
    }

    @Test
    fun betaScenarioC_userCyclesThroughAllSixteenThemesWithoutErrors() {
        val store = ThemePreferenceStore(InMemorySharedPreferences())
        val renderedPairs = mutableSetOf<String>()

        AppTheme.entries.forEach { theme ->
            store.saveTheme(theme, "beta_tester")
            val active = store.loadTheme("beta_tester")
            assertEquals(theme, active)

            val palette = paletteFor(active)
            val typography = typographyFor(active)
            val shapes = shapesFor(palette)
            val spec = typographySpecFor(active)

            // Every theme card requirement: name, description, category, 4 swatches, font preview
            assertTrue(active.label.isNotBlank())
            assertTrue(active.subtitle.isNotBlank())
            assertTrue(active.category.isNotBlank())
            assertEquals(4, palette.swatches.size)
            assertTrue(spec.headingFontName.isNotBlank() && spec.bodyFontName.isNotBlank())
            assertTrue(typography.displaySmall.fontSize.value > typography.bodySmall.fontSize.value)
            assertNotEquals(shapes.extraSmall, shapes.extraLarge)

            renderedPairs.add("${palette.lightScheme.primary.value}|${spec.headingFontName}|${spec.bodyFontName}")
        }
        assertEquals("Every one of the 16 themes must produce a distinct visual/font identity", 16, renderedPairs.size)
    }

    @Test
    fun betaScenarioD_corruptAndLegacyThemeIdsRecoverCleanly() {
        val storage = InMemorySharedPreferences()
        val store = ThemePreferenceStore(storage)

        // Legacy hyphenated format should resolve to exact theme
        storage.edit().putString(ThemePreferenceStore.KEY_GUEST_THEME, "our-little-universe").commit()
        assertEquals(AppTheme.OUR_LITTLE_UNIVERSE, store.loadTheme())

        // Invalid strings must fall back safely without throwing
        listOf("'; DROP TABLE themes;--", "theme_999", "   ", "").forEach { bad ->
            storage.edit().putString(ThemePreferenceStore.KEY_GUEST_THEME, bad).commit()
            assertEquals(AppTheme.DEFAULT, store.loadTheme())
        }
    }
}
