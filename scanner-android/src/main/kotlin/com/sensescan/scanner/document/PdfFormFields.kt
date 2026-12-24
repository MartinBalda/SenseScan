package com.sensescan.scanner.document

import java.io.InputStream

/**
 * Whether a PDF's bytes show form fields. `PdfRenderer` never draws form widgets, so a code kept in one
 * (a payment slip's button field) is invisible to a page render. Pure and stream-based: it looks for
 * `/AcroForm` or `/Subtype /Widget` (whitespace between the two names is optional) in the first
 * `maxBytes` bytes, a buffer at a time. Fields inside compressed object streams are not seen.
 */
internal object PdfFormFields {

    private val marker = Regex("""/AcroForm(?![A-Za-z0-9])|/Subtype\s*/Widget(?![A-Za-z0-9])""")

    /** Enough to carry the longest marker plus a run of whitespace over a buffer boundary. */
    private const val OVERLAP = 64
    private const val BUFFER = 16 * 1024

    fun contains(stream: InputStream, maxBytes: Long, isCancelled: () -> Boolean = { false }, bufferSize: Int = BUFFER): Boolean {
        val buffer = ByteArray(bufferSize)
        var tail = ""
        var total = 0L
        while (total < maxBytes) {
            if (isCancelled()) return false
            val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), maxBytes - total).toInt())
            if (read < 0) break
            total += read
            val window = tail + String(buffer, 0, read, Charsets.ISO_8859_1)
            if (marker.containsMatchIn(window)) return true
            tail = window.takeLast(OVERLAP)
        }
        return false
    }
}
