package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

object PinHasher {
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = computeHash(pin, salt)
        return saltB64 to hashB64
    }

    fun verifyPin(pin: String, saltB64: String, expectedHashB64: String): Boolean {
        if (saltB64.isEmpty() || expectedHashB64.isEmpty()) return false
        return try {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val actualHash = computeHash(pin, salt)
            MessageDigest.isEqual(
                actualHash.toByteArray(Charsets.UTF_8),
                expectedHashB64.toByteArray(Charsets.UTF_8)
            )
        } catch (_: Exception) {
            false
        }
    }

    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun computeHash(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val hash = digest.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }
}
