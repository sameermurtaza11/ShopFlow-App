package com.example.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated AES-256-GCM encryption for ShopConsole backups.
 * Supports:
 * 1) Password-based portable encryption (PBKDF2-HMAC-SHA256, 120,000 iterations)
 *    so encrypted backups can be restored on ANY device using the user's password.
 * 2) Device-bound Android Keystore AES-256-GCM for local on-device backup files.
 */
object BackupEncryptionManager {
    const val ALG_PASSWORD_AES_GCM = "PBKDF2_AES_256_GCM"
    const val ALG_KEYSTORE_AES_GCM = "KEYSTORE_AES_256_GCM"
    private const val KEYSTORE_ALIAS = "bizora_local_backup_key_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    data class EncryptedPayload(
        val algorithm: String,
        val saltB64: String,
        val ivB64: String,
        val ciphertextB64: String,
        val iterations: Int = PBKDF2_ITERATIONS
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("algorithm", algorithm)
            put("salt", saltB64)
            put("iv", ivB64)
            put("ciphertext", ciphertextB64)
            put("iterations", iterations)
        }

        companion object {
            fun fromJson(obj: JSONObject): EncryptedPayload = EncryptedPayload(
                algorithm = obj.getString("algorithm"),
                saltB64 = obj.optString("salt", ""),
                ivB64 = obj.getString("iv"),
                ciphertextB64 = obj.getString("ciphertext"),
                iterations = obj.optInt("iterations", PBKDF2_ITERATIONS)
            )
        }
    }

    fun encryptWithPassword(plaintext: String, password: String): EncryptedPayload {
        require(password.length >= 6) { "Backup password must be at least 6 characters" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            algorithm = ALG_PASSWORD_AES_GCM,
            saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextB64 = Base64.encodeToString(ct, Base64.NO_WRAP),
            iterations = PBKDF2_ITERATIONS
        )
    }

    fun decryptWithPassword(encrypted: EncryptedPayload, password: String): Result<String> = runCatching {
        require(encrypted.algorithm == ALG_PASSWORD_AES_GCM) { "Unsupported encryption algorithm" }
        require(password.isNotEmpty()) { "Enter backup password to decrypt" }
        val salt = Base64.decode(encrypted.saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(encrypted.ivB64, Base64.NO_WRAP)
        val ct = Base64.decode(encrypted.ciphertextB64, Base64.NO_WRAP)
        val key = deriveKey(password, salt, encrypted.iterations.coerceAtLeast(10_000))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.recoverCatching {
        throw IllegalArgumentException("Incorrect password or corrupted encrypted backup")
    }

    fun encryptWithKeystore(plaintext: String): Result<EncryptedPayload> = runCatching {
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        EncryptedPayload(
            algorithm = ALG_KEYSTORE_AES_GCM,
            saltB64 = "",
            ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            ciphertextB64 = Base64.encodeToString(ct, Base64.NO_WRAP),
            iterations = 0
        )
    }

    fun decryptWithKeystore(encrypted: EncryptedPayload): Result<String> = runCatching {
        require(encrypted.algorithm == ALG_KEYSTORE_AES_GCM) { "Not a device-keystore encrypted backup" }
        val key = getOrCreateKeystoreKey()
        val iv = Base64.decode(encrypted.ivB64, Base64.NO_WRAP)
        val ct = Base64.decode(encrypted.ciphertextB64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
