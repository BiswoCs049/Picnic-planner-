package com.example

import android.content.SharedPreferences
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ThemePreferenceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * In-memory SharedPreferences double for fast, deterministic JVM testing of
 * ThemePreferenceStore without requiring an emulator or network access.
 */
internal class InMemorySharedPreferences : SharedPreferences {
    private val map = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = (map[key] as? String) ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (map[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)
    override fun edit(): SharedPreferences.Editor = InMemoryEditor(map)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private class InMemoryEditor(private val target: MutableMap<String, Any?>) : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply { if (key != null) pending[key] = values?.toSet() }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = REMOVED }
        override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) target.clear()
            pending.forEach { (k, v) -> if (v === REMOVED) target.remove(k) else target[k] = v }
        }
    }

    private companion object {
        val REMOVED = Any()
    }
}

/**
 * BLACK BOX TESTS — Tests observable theme preference behavior from a user perspective:
 * saving/restoring every theme, invalid data recovery, dark/petal toggles, reset to default,
 * and guest vs signed-in user isolation.
 */
class SixteenThemesBlackBoxTest {

    @Test
    fun guestUser_canSelectPersistAndRestoreEveryTheme() {
        val prefs = InMemorySharedPreferences()
        val store = ThemePreferenceStore(prefs)

        assertEquals(AppTheme.DEFAULT, store.loadTheme(userId = null))

        AppTheme.entries.forEach { theme ->
            store.saveTheme(theme, userId = null)
            assertEquals("Guest failed to restore $theme", theme, store.loadTheme(userId = null))
        }
    }

    @Test
    fun corruptedStoredThemeValue_recoversSafelyToDefault() {
        val prefs = InMemorySharedPreferences()
        prefs.edit().putString(ThemePreferenceStore.KEY_GUEST_THEME, "corrupted_v99_theme").commit()
        val store = ThemePreferenceStore(prefs)

        assertEquals(AppTheme.DEFAULT, store.loadTheme(null))
        assertEquals(AppTheme.DEFAULT, store.loadTheme("user_123"))
    }

    @Test
    fun signedInUsers_maintainIndependentThemeDarkModeAndPetalPreferences() {
        val prefs = InMemorySharedPreferences()
        val store = ThemePreferenceStore(prefs)

        val alice = "uid-alice-001"
        val bob = "uid-bob-002"

        store.saveTheme(AppTheme.COQUETTE_PINK_DIARY, alice)
        store.saveDarkMode(false, alice)
        store.savePetalsEnabled(true, alice)

        store.saveTheme(AppTheme.OLD_MONEY_ROMANCE, bob)
        store.saveDarkMode(true, bob)
        store.savePetalsEnabled(false, bob)

        assertEquals(AppTheme.COQUETTE_PINK_DIARY, store.loadTheme(alice))
        assertFalse(store.loadDarkMode(alice))
        assertTrue(store.loadPetalsEnabled(alice))

        assertEquals(AppTheme.OLD_MONEY_ROMANCE, store.loadTheme(bob))
        assertTrue(store.loadDarkMode(bob))
        assertFalse(store.loadPetalsEnabled(bob))
    }

    @Test
    fun resetTheme_restoresDefaultWithoutBreakingOtherPreferences() {
        val prefs = InMemorySharedPreferences()
        val store = ThemePreferenceStore(prefs)
        val uid = "super-admin-uid"

        store.saveTheme(AppTheme.DARK_ACADEMIA_ROMANCE, uid)
        store.saveDarkMode(false, uid)
        store.savePetalsEnabled(false, uid)

        val resetResult = store.resetTheme(uid)
        assertEquals(AppTheme.DEFAULT, resetResult)
        assertEquals(AppTheme.DEFAULT, store.loadTheme(uid))
        assertFalse(store.loadDarkMode(uid))
        assertFalse(store.loadPetalsEnabled(uid))
    }

    @Test
    fun sanitizeUserId_handlesSpecialCharactersSafely() {
        val keyA = ThemePreferenceStore.themeKeyFor("Alice.Admin@Example.com")
        val keyB = ThemePreferenceStore.themeKeyFor("alice_admin_example_com")
        assertTrue(keyA.startsWith("selected_app_theme_user_"))
        assertEquals(keyA, keyB)
    }
}
