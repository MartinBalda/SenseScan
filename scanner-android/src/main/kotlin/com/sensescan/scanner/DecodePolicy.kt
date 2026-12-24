package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ontarioHealthCardTextOf

/**
 * Whether ML Kit actually read a barcode, as opposed to merely seeing one.
 *
 * The scanner enables `enableAllPotentialBarcodes()` so that codes too small or too
 * blurred to read are still reported, which is what lets guidance start before a read is
 * possible. Those potential barcodes arrive with [Barcode.FORMAT_UNKNOWN] and an empty
 * value, not a null one. Treating a non-null value as a read was a real defect, observed
 * on the A21s: every code counted as scanned on the first frame it was
 * seen, guidance never engaged, and the user heard "Scanned" followed by nothing.
 */
fun isDecoded(rawValue: String?, format: Int): Boolean =
    format != Barcode.FORMAT_UNKNOWN && !rawValue.isNullOrBlank()

/**
 * The value a read carries: ML Kit's text value, or, for a PDF417 that ML Kit returned only as
 * [rawBytes] because it is binary, the text of an Ontario health card from those bytes (see
 * [ontarioHealthCardTextOf]). Any other binary code keeps ML Kit's value, so [isDecoded] still
 * drops it. The camera and a still image both go through this, so a card reads the same way in
 * either, and the kept value parses again after a rotation.
 */
fun readValueOf(rawValue: String?, format: Int, rawBytes: ByteArray?): String? =
    if (rawValue.isNullOrEmpty() && format == Barcode.FORMAT_PDF417 && rawBytes != null) {
        ontarioHealthCardTextOf(rawBytes) ?: rawValue
    } else {
        rawValue
    }

/** [readValueOf] for an ML Kit [Barcode]; the raw bytes are fetched only for a PDF417 with no text value. */
val Barcode.readValue: String?
    get() {
        val value = rawValue
        return if (value.isNullOrEmpty() && format == Barcode.FORMAT_PDF417) readValueOf(value, format, rawBytes) else value
    }
