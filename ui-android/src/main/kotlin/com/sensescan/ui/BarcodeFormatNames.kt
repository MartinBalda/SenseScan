package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.result.formatKeyFor as coreFormatKeyFor
import com.sensescan.guidance.result.formatNameFor as coreFormatNameFor
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.scanner.BarcodeFormatName

/**
 * Localised display name for a decoded barcode's symbology (see `BarcodeFormatName` in
 * `:scanner-android`), in the language of [resources]: an adapter over the shared core
 * `formatNameFor` in `:guidance-core`.
 *
 * Shared between [ScanActivity] and [ImageScanActivity] so the mapping exists in
 * exactly one place -- both screens announce and display the same wording for the same
 * symbology.
 */
internal fun formatNameFor(resources: Resources, formatName: BarcodeFormatName?): String =
    coreFormatNameFor(resources.wordingLanguage(), formatName?.toCore())

/** The catalog key naming [formatName]; an unknown or missing format gets the generic name. */
internal fun formatKeyFor(formatName: BarcodeFormatName?): PhraseKey = coreFormatKeyFor(formatName?.toCore())

/** The core format with the same name, for the shared wording in `:guidance-core`. */
internal fun BarcodeFormatName.toCore(): BarcodeFormat = when (this) {
    BarcodeFormatName.QR_CODE -> BarcodeFormat.QR_CODE
    BarcodeFormatName.EAN_13 -> BarcodeFormat.EAN_13
    BarcodeFormatName.EAN_8 -> BarcodeFormat.EAN_8
    BarcodeFormatName.UPC_A -> BarcodeFormat.UPC_A
    BarcodeFormatName.UPC_E -> BarcodeFormat.UPC_E
    BarcodeFormatName.CODE_39 -> BarcodeFormat.CODE_39
    BarcodeFormatName.CODE_93 -> BarcodeFormat.CODE_93
    BarcodeFormatName.CODE_128 -> BarcodeFormat.CODE_128
    BarcodeFormatName.CODABAR -> BarcodeFormat.CODABAR
    BarcodeFormatName.ITF -> BarcodeFormat.ITF
    BarcodeFormatName.DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
    BarcodeFormatName.PDF417 -> BarcodeFormat.PDF417
    BarcodeFormatName.AZTEC -> BarcodeFormat.AZTEC
    BarcodeFormatName.GS1_DATABAR -> BarcodeFormat.GS1_DATABAR
    BarcodeFormatName.GS1_DATABAR_EXPANDED -> BarcodeFormat.GS1_DATABAR_EXPANDED
    BarcodeFormatName.MAXICODE -> BarcodeFormat.MAXICODE
    BarcodeFormatName.UNKNOWN -> BarcodeFormat.UNKNOWN
}
