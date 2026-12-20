package com.example.data.security

import android.util.Base64
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.io.encoding.ExperimentalEncodingApi

object PasswordHasher {
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_LENGTH_BITS = 256

    private const val ARGON2_PREFIX = "argon2id$"
    private const val ARGON2_ITERATIONS = 2
    private const val ARGON2_MEMORY_KB = 16_384 // 16 MiB (2^14 KB)
    private const val ARGON2_PARALLELISM = 1
    private const val ARGON2_HASH_BYTES = 32
    private const val SALT_BYTES = 16

    const val MASKED_PASSWORD_DISPLAY = "••••••••••"
    const val PASSWORD_HASHED_LABEL = "Password securely hashed"

    private val secureRandom = SecureRandom()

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
        val salt = ByteArray(SALT_BYTES).apply { secureRandom.nextBytes(this) }
        val hashBytes = deriveArgon2id(secret.toCharArray(), salt, ARGON2_ITERATIONS, ARGON2_MEMORY_KB, ARGON2_PARALLELISM)
        val encoded = "$ARGON2_PREFIX$ARGON2_ITERATIONS$$ARGON2_MEMORY_KB$$ARGON2_PARALLELISM$${encodeBase64(hashBytes)}"
        return HashedSecret(
            hash = encoded,
            salt = encodeBase64(salt)
        )
    }

    fun hashLegacyPbkdf2ForTest(secret: String): HashedSecret {
        val salt = ByteArray(SALT_BYTES).apply { secureRandom.nextBytes(this) }
        val hashBytes = derivePbkdf2Key(secret.toCharArray(), salt)
        return HashedSecret(
            hash = encodeBase64(hashBytes),
            salt = encodeBase64(salt)
        )
    }

    fun needsRehash(expectedHash: String): Boolean = !expectedHash.startsWith(ARGON2_PREFIX)

    fun verifySecret(candidate: String, expectedHash: String, saltBase64: String): Boolean {
        if (candidate.isEmpty() || expectedHash.isEmpty() || saltBase64.isEmpty()) return false
        return try {
            val salt = decodeBase64(saltBase64)
            if (expectedHash.startsWith(ARGON2_PREFIX)) {
                val parts = expectedHash.split("$")
                if (parts.size != 5) return false
                val iterations = parts[1].toIntOrNull() ?: return false
                val memoryKb = parts[2].toIntOrNull() ?: return false
                val parallelism = parts[3].toIntOrNull() ?: return false
                val expectedBytes = decodeBase64(parts[4])
                val actualBytes = deriveArgon2id(candidate.toCharArray(), salt, iterations, memoryKb, parallelism)
                MessageDigest.isEqual(expectedBytes, actualBytes)
            } else {
                val expectedBytes = decodeBase64(expectedHash)
                val actualBytes = derivePbkdf2Key(candidate.toCharArray(), salt)
                MessageDigest.isEqual(expectedBytes, actualBytes)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun validateStrongPassword(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (!password.any { it.isUpperCase() }) return "Password must contain at least one uppercase letter."
        if (!password.any { it.isLowerCase() }) return "Password must contain at least one lowercase letter."
        if (!password.any { it.isDigit() }) return "Password must contain at least one digit."
        return null
    }

    fun generateTemporaryPassword(length: Int = 16): String {
        val targetLength = length.coerceAtLeast(14)
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val digits = "23456789"
        val symbols = "!@#\$%^&*-_=+"
        val all = upper + lower + digits + symbols

        val chars = MutableList(targetLength) { ' ' }
        chars[0] = upper[secureRandom.nextInt(upper.length)]
        chars[1] = lower[secureRandom.nextInt(lower.length)]
        chars[2] = digits[secureRandom.nextInt(digits.length)]
        chars[3] = symbols[secureRandom.nextInt(symbols.length)]
        for (i in 4 until targetLength) {
            chars[i] = all[secureRandom.nextInt(all.length)]
        }
        // Fisher-Yates shuffle using SecureRandom
        for (i in targetLength - 1 downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    private fun deriveArgon2id(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
        memoryKb: Int,
        parallelism: Int
    ): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withIterations(iterations)
            .withMemoryAsKB(memoryKb)
            .withParallelism(parallelism)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(params)
        val output = ByteArray(ARGON2_HASH_BYTES)
        val byteInput = chars.concatToString().toByteArray(Charsets.UTF_8)
        return try {
            generator.generateBytes(byteInput, output)
            output
        } finally {
            byteInput.fill(0)
            chars.fill('\u0000')
        }
    }

    private fun derivePbkdf2Key(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
