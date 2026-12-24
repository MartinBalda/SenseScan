package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.wording.FormatKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

/** The announced name of a decoded barcode's symbology, in [language]. */
fun formatNameFor(language: WordingLanguage, format: BarcodeFormat?): String =
    SenseScanWording.catalog.text(formatKeyFor(format), language)

/** The catalog key naming [format]; an unknown or missing format gets the generic name. */
fun formatKeyFor(format: BarcodeFormat?): PhraseKey = when (format) {
    BarcodeFormat.QR_CODE -> FormatKeys.qrCode
    BarcodeFormat.EAN_13 -> FormatKeys.ean13
    BarcodeFormat.EAN_8 -> FormatKeys.ean8
    BarcodeFormat.UPC_A -> FormatKeys.upcA
    BarcodeFormat.UPC_E -> FormatKeys.upcE
    BarcodeFormat.CODE_39 -> FormatKeys.code39
    BarcodeFormat.CODE_93 -> FormatKeys.code93
    BarcodeFormat.CODE_128 -> FormatKeys.code128
    BarcodeFormat.CODABAR -> FormatKeys.codabar
    BarcodeFormat.ITF -> FormatKeys.itf
    BarcodeFormat.DATA_MATRIX -> FormatKeys.dataMatrix
    BarcodeFormat.PDF417 -> FormatKeys.pdf417
    BarcodeFormat.AZTEC -> FormatKeys.aztec
    BarcodeFormat.GS1_DATABAR -> FormatKeys.gs1Databar
    BarcodeFormat.GS1_DATABAR_EXPANDED -> FormatKeys.gs1DatabarExpanded
    BarcodeFormat.MAXICODE -> FormatKeys.maxicode
    BarcodeFormat.UNKNOWN, null -> FormatKeys.generic
}
