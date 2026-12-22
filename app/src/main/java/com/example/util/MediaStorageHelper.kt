package com.example.util

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Persists picked product or receipt images into app-private filesDir/media/
 * so URI references remain valid across app restarts and device reboots.
 */
object MediaStorageHelper {
    private const val MEDIA_DIR = "media"

    fun copyUriToInternalStorage(context: Context, uri: Uri, prefix: String = "img"): String? {
        return runCatching {
            val dir = File(context.filesDir, MEDIA_DIR).apply { mkdirs() }
            val ext = when (context.contentResolver.getType(uri)?.lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val file = File(dir, "${prefix}_${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            file.absolutePath
        }.getOrNull()
    }
}
