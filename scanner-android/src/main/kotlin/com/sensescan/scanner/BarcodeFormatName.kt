package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode

/**
 * A decoded barcode's symbology, independent of any particular wording.
 *
 * ML Kit reports the symbology as a plain `Int` (`Barcode.FORMAT_*`), which is fine for
 * routing but useless to announce to a user -- nobody wants to hear "format 256". This
 * closed set is what a caller announces instead; the actual wording (and its
 * localisation into English and Spanish) lives with the caller, since `:scanner-android`
 * has no string resources of its own. See `app`'s `LiveGuidanceActivity` for the
 * mapping onto display strings.
 */
enum class BarcodeFormatName {
    QR_CODE,
    EAN_13,
    EAN_8,
    UPC_A,
    UPC_E,
    CODE_39,
    CODE_93,
    CODE_128,
    CODABAR,
    ITF,
    DATA_MATRIX,
    PDF417,
    AZTEC,

    /** Read only by the ZXing fallback (ML Kit has no constant for it); see [ExtraBarcodeFormats]. */
    GS1_DATABAR,
    GS1_DATABAR_EXPANDED,
    MAXICODE,

    /** Any format not covered above, or one ML Kit could not identify. */
    UNKNOWN,
}

/**
 * Format constants for symbologies only the ZXing fallback reads. ML Kit's `Barcode.FORMAT_*`
 * values are small powers of two (the largest, Aztec, is 4096), so these start far above
 * them and cannot collide with a value ML Kit reports.
 */
object ExtraBarcodeFormats {
    const val GS1_DATABAR = 1 shl 16
    const val GS1_DATABAR_EXPANDED = 1 shl 17
    const val MAXICODE = 1 shl 18
}

/**
 * Whether this is a one-dimensional barcode that commonly holds a serial number or an
 * internal code rather than a product number: the formats a plain-text read of is worth
 * explaining (see `contentDescriptionFor`). EAN and UPC are product numbers and are not here.
 */
val BarcodeFormatName?.holdsFreeText: Boolean
    get() = when (this) {
        BarcodeFormatName.CODE_128,
        BarcodeFormatName.CODE_39,
        BarcodeFormatName.CODE_93,
        BarcodeFormatName.CODABAR,
        BarcodeFormatName.ITF,
        -> true

        else -> false
    }

/** Maps an ML Kit `Barcode.FORMAT_*` constant onto [BarcodeFormatName]. */
fun barcodeFormatNameFor(format: Int): BarcodeFormatName = when (format) {
    Barcode.FORMAT_QR_CODE -> BarcodeFormatName.QR_CODE
    Barcode.FORMAT_EAN_13 -> BarcodeFormatName.EAN_13
    Barcode.FORMAT_EAN_8 -> BarcodeFormatName.EAN_8
    Barcode.FORMAT_UPC_A -> BarcodeFormatName.UPC_A
    Barcode.FORMAT_UPC_E -> BarcodeFormatName.UPC_E
    Barcode.FORMAT_CODE_39 -> BarcodeFormatName.CODE_39
    Barcode.FORMAT_CODE_93 -> BarcodeFormatName.CODE_93
    Barcode.FORMAT_CODE_128 -> BarcodeFormatName.CODE_128
    Barcode.FORMAT_CODABAR -> BarcodeFormatName.CODABAR
    Barcode.FORMAT_ITF -> BarcodeFormatName.ITF
    Barcode.FORMAT_DATA_MATRIX -> BarcodeFormatName.DATA_MATRIX
    Barcode.FORMAT_PDF417 -> BarcodeFormatName.PDF417
    Barcode.FORMAT_AZTEC -> BarcodeFormatName.AZTEC
    ExtraBarcodeFormats.GS1_DATABAR -> BarcodeFormatName.GS1_DATABAR
    ExtraBarcodeFormats.GS1_DATABAR_EXPANDED -> BarcodeFormatName.GS1_DATABAR_EXPANDED
    ExtraBarcodeFormats.MAXICODE -> BarcodeFormatName.MAXICODE
    else -> BarcodeFormatName.UNKNOWN
}
