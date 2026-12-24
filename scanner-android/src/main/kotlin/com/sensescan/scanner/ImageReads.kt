package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode

/** One barcode as ML Kit reported it from a still image, before filtering. */
data class RawRead(
    val rawValue: String?,
    /** One of `Barcode.FORMAT_*`. */
    val format: Int,
    /** ML Kit's typed fields for this read, filled by [typedFieldsOf]; see [scannedContentOf]. */
    val typedFields: BarcodeTypedFields = BarcodeTypedFields(valueType = Barcode.TYPE_UNKNOWN),
    /** Where ML Kit found it, in the scanned bitmap's pixels; null when unknown. */
    val box: PixelBox? = null,
    /** How many raw bytes ML Kit returned; null when it returned none. Only ever logged as a count. */
    val rawBytesLength: Int? = null,
)

/**
 * A usable read and where it lies in the scanned bitmap. Kept apart from [DecodedBarcode] so
 * equality and de-duplication of reads (a picked image, the live scanner) never depend on a position.
 */
data class LocatedRead(val code: DecodedBarcode, val box: PixelBox?)

/**
 * The codes worth offering from a still image, in the detector's order.
 *
 * A code that was seen but not read is dropped, by the same [isDecoded] rule as the live
 * scanner. The same code found twice (the same format and value, as happens when a
 * picture contains a code and its reflection or a repeated label) is offered once, so a
 * blind user choosing from a spoken list is not asked to pick between identical items.
 * The same value in two formats stays as two codes: they are different symbols.
 *
 * Unlike the live scanner there is no repeated-read confirmation here, since a still
 * image is read once; the user's explicit "Accept and go back" is the safeguard.
 */
fun usableReads(reads: List<RawRead>): List<DecodedBarcode> = usableLocatedReads(reads).map { it.code }

/** [usableReads] keeping each read's place; a repeat of a code (same value, format and content) keeps its first place. */
fun usableLocatedReads(reads: List<RawRead>): List<LocatedRead> =
    reads
        .filter { isDecoded(it.rawValue, it.format) }
        .map { read ->
            val rawValue = read.rawValue.orEmpty()
            LocatedRead(
                DecodedBarcode(
                    rawValue = rawValue,
                    format = read.format,
                    content = withUpcEMark(scannedContentOf(rawValue, read.typedFields), read.format == Barcode.FORMAT_UPC_E),
                ),
                read.box,
            )
        }
        .distinctBy { it.code }
