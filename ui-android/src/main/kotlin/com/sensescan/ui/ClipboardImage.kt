package com.sensescan.ui

import android.content.ClipData
import android.net.Uri

/**
 * The first image on the clipboard, or null when there is no clip, only text, or nothing
 * acceptable. Each item is judged on its own: it must have a `content://` Uri and be an
 * image, meaning [typeOf] (which resolves the Uri to its MIME type) says `image/...`.
 * Only when [typeOf] cannot resolve the type (null) does the clip's description decide,
 * and only for a clip with exactly one item, where the description can only be about that
 * item; in a multi-item clip the description cannot say which item is the image, so an
 * unresolved item is skipped and a later item that resolves to an image is chosen. Only
 * `content://` is accepted, like a shared image: the library validates this itself rather
 * than trusting its host, since the clipboard is untrusted. Never logs the clip or its Uris.
 */
internal fun clipboardImageUriOf(clip: ClipData?, typeOf: (Uri) -> String?): Uri? {
    if (clip == null) return null
    val descriptionSaysImage = clip.itemCount == 1 &&
        (0 until clip.description.mimeTypeCount).any { clip.description.getMimeType(it).startsWith(IMAGE_PREFIX) }
    for (index in 0 until clip.itemCount) {
        val uri = clip.getItemAt(index).uri ?: continue
        if (uri.scheme != CONTENT_SCHEME) continue
        val isImage = typeOf(uri)?.startsWith(IMAGE_PREFIX) ?: descriptionSaysImage
        if (isImage) return uri
    }
    return null
}

/** Arms once and reads the clipboard the first time the window gains focus (never at create). */
internal class ClipboardReadGate(private var armed: Boolean) {
    val isArmed: Boolean get() = armed

    /** True exactly once, on the first focus gain while armed. */
    fun shouldReadOnFocus(hasFocus: Boolean): Boolean {
        if (!armed || !hasFocus) return false
        armed = false
        return true
    }
}

private const val IMAGE_PREFIX = "image/"
private const val CONTENT_SCHEME = "content"
