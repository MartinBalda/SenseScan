package com.sensescan.ui.links

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File

/** Whether [saveToDownloads] can work: scoped storage's `MediaStore.Downloads` starts at API 29. */
internal fun canSaveToDownloads(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/**
 * Copies [file] into the public Downloads folder through `MediaStore.Downloads` (no storage
 * permission needed). Blocking. Returns whether the copy completed; never throws.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal fun saveToDownloads(context: Context, file: File): Boolean {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, file.name)
        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    return try {
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            true
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    } catch (error: Exception) {
        false
    }
}
