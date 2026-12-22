package com.example.util

import java.security.MessageDigest

/**
 * Backup payload integrity checksum helper (kept strictly separate from removed app PIN hashing).
 */
object BackupChecksum {
    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
