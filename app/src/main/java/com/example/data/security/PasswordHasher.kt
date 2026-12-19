package com.example.data.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.io.encoding.ExperimentalEncodingApi

object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    data class HashedSecret(
        val hash: String,
        val salt: String
    )

    @OptIn(ExperimentalEncodingApi::class)
    private fun encodeBase64(bytes: ByteArray): String = try {
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        kotlin.io.encoding.Base64.Default.encode(bytes)
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun decodeBase64(value: String): ByteArray = try {
        Base64.decode(value, Base64.NO_WRAP)
    } catch (_: Throwable) {
        kotlin.io.encoding.Base64.Default.decode(value)
    }

    fun hashSecret(secret: String): HashedSecret {
        val salt = ByteArray(SALT_BYTES).apply { SecureRandom().nextBytes(this) }
        val hashBytes = deriveKey(secret.toCharArray(), salt)
        return HashedSecret(
            hash = encodeBase64(hashBytes),
            salt = encodeBase64(salt)
        )
    }

    fun verifySecret(candidate: String, expectedHash: String, saltBase64: String): Boolean {
        if (candidate.isEmpty() || expectedHash.isEmpty() || saltBase64.isEmpty()) return false
        return try {
            val salt = decodeBase64(saltBase64)
            val expectedBytes = decodeBase64(expectedHash)
            val actualBytes = deriveKey(candidate.toCharArray(), salt)
            MessageDigest.isEqual(expectedBytes, actualBytes)
        } catch (_: Exception) {
            false
        }
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
