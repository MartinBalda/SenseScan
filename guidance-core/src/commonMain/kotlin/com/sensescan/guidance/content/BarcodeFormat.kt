package com.sensescan.guidance.content

/**
 * A decoded barcode's symbology, as the shared wording sees it. It mirrors `BarcodeFormatName`
 * in `:scanner-android` constant for constant and by name; that one lives beside ML Kit, which
 * the core cannot see, so `:ui-android` maps it here with `toCore()`.
 */
enum class BarcodeFormat {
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
    GS1_DATABAR,
    GS1_DATABAR_EXPANDED,
    MAXICODE,

    /** Any format not covered above, or one the scanner could not identify. */
    UNKNOWN,
}

/**
 * Whether this is a one-dimensional barcode that commonly holds a serial number or an internal
 * code rather than a product number: the formats a plain-text read of is worth explaining. EAN
 * and UPC are product numbers and are not here. Same rule as `BarcodeFormatName.holdsFreeText`.
 */
val BarcodeFormat?.holdsFreeText: Boolean
    get() = when (this) {
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93,
        BarcodeFormat.CODABAR,
        BarcodeFormat.ITF,
        -> true

        else -> false
    }
