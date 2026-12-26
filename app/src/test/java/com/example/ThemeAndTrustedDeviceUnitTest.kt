package com.example

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.remote.TrustedDeviceRecord
import com.example.data.remote.TrustedDeviceRepository
import com.example.data.remote.TrustedDeviceStatus
import com.example.data.security.TrustedDeviceStore
import com.example.ui.components.CompactThemeChipRow
import com.example.ui.components.ThemePickerGrid
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PicnicPlannerTheme
import com.example.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ThemeAndTrustedDeviceUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allFourThemes_haveDistinctPalettesAndSafeFallback() {
        assertEquals(listOf(AppTheme.FOREST, AppTheme.ROSE, AppTheme.LAVENDER, AppTheme.TULIP), AppTheme.entries.take(4))
        assertEquals(16, AppTheme.entries.size)
        assertEquals(AppTheme.FOREST, AppTheme.fromId("forest"))
        assertEquals(AppTheme.ROSE, AppTheme.fromId("ROSE"))
        assertEquals(AppTheme.TULIP, AppTheme.fromId("tulip"))
        assertEquals(AppTheme.VINTAGE_LOVE_LETTERS, AppTheme.fromId("vintage_love_letters"))
        assertEquals(AppTheme.MIDNIGHT_ROMANCE, AppTheme.fromId("midnight_romance"))
        assertEquals(AppTheme.LAVENDER, AppTheme.fromId("unknown_theme"))

        val lightPrimaries = listOf(AppTheme.FOREST, AppTheme.ROSE, AppTheme.LAVENDER, AppTheme.TULIP).map { paletteFor(it).lightScheme.primary }.toSet()
        val darkPrimaries = listOf(AppTheme.FOREST, AppTheme.ROSE, AppTheme.LAVENDER, AppTheme.TULIP).map { paletteFor(it).darkScheme.primary }.toSet()
        assertEquals(4, lightPrimaries.size)
        assertEquals(4, darkPrimaries.size)
    }

    @Test
    fun themePickerGrid_andCompactChipRow_selectAllFourThemes() {
        var pickedInGrid: AppTheme? = null
        var pickedInChips: AppTheme? = null

        composeRule.setContent {
            PicnicPlannerTheme(darkTheme = true, appTheme = AppTheme.FOREST) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    CompactThemeChipRow(
                        selectedTheme = AppTheme.FOREST,
                        onSelectTheme = { pickedInChips = it }
                    )
                    ThemePickerGrid(
                        selectedTheme = AppTheme.FOREST,
                        onSelectTheme = { pickedInGrid = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        AppTheme.entries.forEach { theme ->
            composeRule.onNodeWithTag("auth_theme_chip_${theme.id}").performScrollTo().performClick()
            assertEquals(theme, pickedInChips)
        }
        AppTheme.entries.forEach { theme ->
            composeRule.onNodeWithTag("theme_option_${theme.id}").performScrollTo().performClick()
            assertEquals(theme, pickedInGrid)
        }
    }

    @Test
    fun trustedDeviceStore_isolatesDevicesWithSha256Hash() {
        val ctx = RuntimeEnvironment.getApplication()
        val ownerPrefs = ctx.getSharedPreferences("owner_device_test", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val otherPrefs = ctx.getSharedPreferences("other_device_test", Context.MODE_PRIVATE).apply { edit().clear().commit() }

        val ownerStore = TrustedDeviceStore(ownerPrefs, useAndroidKeystore = false)
        val otherStore = TrustedDeviceStore(otherPrefs, useAndroidKeystore = false)

        val ownerHash = ownerStore.getOrCreateDeviceTokenHash()
        assertEquals(64, ownerHash.length)
        assertTrue(ownerHash.matches(Regex("^[a-f0-9]{64}$")))
        assertEquals(ownerHash, ownerStore.getOrCreateDeviceTokenHash())
        assertTrue(ownerStore.matchesServerHash(ownerHash))

        val otherHash = otherStore.getOrCreateDeviceTokenHash()
        assertNotEquals(ownerHash, otherHash)
        assertFalse(otherStore.matchesServerHash(ownerHash))

        // After revoking/clearing local token, device no longer matches
        ownerStore.clearLocalToken()
        assertFalse(ownerStore.matchesServerHash(ownerHash))
    }

    @Test
    fun trustedDeviceRepository_requiresIdAndPasswordOnOtherDeviceOrEmail() {
        val ctx = RuntimeEnvironment.getApplication()
        val ownerPrefs = ctx.getSharedPreferences("repo_owner_test", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val otherPrefs = ctx.getSharedPreferences("repo_other_test", Context.MODE_PRIVATE).apply { edit().clear().commit() }

        val ownerStore = TrustedDeviceStore(ownerPrefs, useAndroidKeystore = false)
        val otherStore = TrustedDeviceStore(otherPrefs, useAndroidKeystore = false)

        val ownerEmail = "biswoprakash337@gmail.com"
        assertTrue(TrustedDeviceRepository.evaluateStatus(null, ownerEmail, ownerStore) is TrustedDeviceStatus.NoneRegistered)

        val ownerHash = ownerStore.getOrCreateDeviceTokenHash()
        val boundRecord = TrustedDeviceRecord(
            id = "trusted_device",
            deviceTokenHash = ownerHash,
            deviceLabel = "Owner Phone",
            ownerUid = "biswo-uid",
            ownerEmail = ownerEmail
        )

        // Same device + same owner email -> passwordless unlock allowed
        assertTrue(TrustedDeviceRepository.evaluateStatus(boundRecord, ownerEmail, ownerStore) is TrustedDeviceStatus.ThisDeviceTrusted)
        // Mixed-case Google email on same device -> still allowed
        assertTrue(TrustedDeviceRepository.evaluateStatus(boundRecord, "BiswoPrakash337@Gmail.com", ownerStore) is TrustedDeviceStatus.ThisDeviceTrusted)
        // Different device with same owner email -> MUST require ID + password
        assertTrue(TrustedDeviceRepository.evaluateStatus(boundRecord, ownerEmail, otherStore) is TrustedDeviceStatus.OtherDeviceTrusted)
        // Same device with different email -> MUST require ID + password
        assertTrue(TrustedDeviceRepository.evaluateStatus(boundRecord, "other.admin@example.com", ownerStore) is TrustedDeviceStatus.OtherDeviceTrusted)
    }
}
