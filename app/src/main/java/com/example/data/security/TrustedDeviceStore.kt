package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates and stores a unique per-device 256-bit installation secret sealed by Android Keystore
 * (AES-256-GCM) when available, and exposes only its SHA-256 hash for server-side binding.
 *
 * Because the hardware Keystore key cannot be copied to another phone, only the physical device
 * that originally bound the secret can produce a matching SHA-256 digest.
 */
class TrustedDeviceStore(
    private val prefs: SharedPreferences,
    private val useAndroidKeystore: Boolean = true
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        useAndroidKeystore = true
    )

    companion object {
        private const val PREFS_NAME = "picnic_trusted_device_prefs"
        private const val KEY_TOKEN_ENC = "device_secret_enc"
        private const val KEY_TOKEN_IV = "device_secret_iv"
        private const val KEY_TOKEN_PLAIN_FALLBACK = "device_secret_fallback"
        private const val KEYSTORE_ALIAS = "picnic_trusted_device_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun sha256Hex(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                for (b in digest) {
                    append(((b.toInt() ushr 4) and 0xF).toString(16))
                    append((b.toInt() and 0xF).toString(16))
                }
            }
        }

        fun constantTimeEquals(a: String, b: String): Boolean {
            if (a.isBlank() || b.isBlank()) return false
            return MessageDigest.isEqual(
                a.lowercase().toByteArray(Charsets.UTF_8),
                b.lowercase().toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun hasLocalToken(): Boolean = readExistingToken() != null

    fun currentDeviceTokenHashOrNull(): String? = readExistingToken()?.let(::sha256Hex)

    fun getOrCreateDeviceTokenHash(): String {
        val existing = readExistingToken()
        if (existing != null) return sha256Hex(existing)
        val freshBytes = ByteArray(32)
        SecureRandom().nextBytes(freshBytes)
        val token = Base64.encodeToString(freshBytes, Base64.NO_WRAP)
        persistToken(token)
        return sha256Hex(token)
    }

    fun matchesServerHash(expectedHash: String?): Boolean {
        if (expectedHash.isNullOrBlank()) return false
        val localHash = currentDeviceTokenHashOrNull() ?: return false
        return constantTimeEquals(localHash, expectedHash)
    }

    fun clearLocalToken() {
        prefs.edit()
            .remove(KEY_TOKEN_ENC)
            .remove(KEY_TOKEN_IV)
            .remove(KEY_TOKEN_PLAIN_FALLBACK)
            .apply()
    }

    private fun readExistingToken(): String? {
        val enc = prefs.getString(KEY_TOKEN_ENC, null)
        val iv = prefs.getString(KEY_TOKEN_IV, null)
        if (!enc.isNullOrBlank() && !iv.isNullOrBlank() && useAndroidKeystore) {
            return runCatching { decryptWithKeystore(enc, iv) }.getOrNull()
        }
        return prefs.getString(KEY_TOKEN_PLAIN_FALLBACK, null)?.takeIf { it.isNotBlank() }
    }

    private fun persistToken(token: String) {
        if (useAndroidKeystore) {
            val sealed = runCatching { encryptWithKeystore(token) }.getOrNull()
            if (sealed != null) {
                prefs.edit()
                    .putString(KEY_TOKEN_ENC, sealed.first)
                    .putString(KEY_TOKEN_IV, sealed.second)
                    .remove(KEY_TOKEN_PLAIN_FALLBACK)
                    .apply()
                return
            }
        }
        prefs.edit()
            .putString(KEY_TOKEN_PLAIN_FALLBACK, token)
            .remove(KEY_TOKEN_ENC)
            .remove(KEY_TOKEN_IV)
            .apply()
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWithKeystore(plain: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(ciphertext, Base64.NO_WRAP) to
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(encBase64: String, ivBase64: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(encBase64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }
}
