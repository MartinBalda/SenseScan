package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.looksLikeAamvaLicense
import com.sensescan.guidance.content.looksLikeCanadianHealthCard
import com.sensescan.guidance.content.looksLikeItalianTaxCode
import com.sensescan.guidance.content.looksLikeTwoFactorCode
import com.sensescan.guidance.content.looksLikeUpiCode
import com.sensescan.guidance.content.looksLikeChileTaxStamp
import com.sensescan.guidance.content.parseAamvaDriverLicense
import com.sensescan.guidance.content.parseArgentineDni
import com.sensescan.guidance.content.parseBinaryData

/**
 * What a diagnostics log says about one decoded [value]: a hash and a length, enough to tell
 * two reads apart without revealing them. A current Argentine DNI is personal data, so not
 * even a hash or a length of it is logged. Neither is a payload shaped like one (an older
 * layout, or a current one with an impossible date): it is not read as a DNI, but it still
 * carries a name and a document number. The same goes for a US or Canadian driver license
 * (AAMVA PDF417), whether it parses or only has the license header, and for a Chilean
 * electronic stamp (it carries the receiver's RUT and name), and for an Ontario or Quebec
 * health card, parsed or only shaped like one, for an Italian tax code (codice fiscale), for any `otpauth` text (it may carry a secret key), for any `upi:` text (its address is often a phone number), and for binary data, which often carries a name.
 */
internal fun valueDiagnostic(value: String, mlKitValueType: Int? = null): String =
    if (mlKitValueType == Barcode.TYPE_DRIVER_LICENSE || parseArgentineDni(value) != null || looksLikeDni(value) || looksLikeAamvaLicense(value) || looksLikeChileTaxStamp(value) || parseAamvaDriverLicense(value) != null || looksLikeCanadianHealthCard(value) || looksLikeItalianTaxCode(value) || looksLikeTwoFactorCode(value) || looksLikeUpiCode(value) || parseBinaryData(value) != null) {
        "personalData"
    } else {
        "valueHash=${Integer.toHexString(value.hashCode())} valueLength=${value.length}"
    }

/**
 * A license built from ML Kit's typed fields (the raw header failed the strict check) is
 * personal data whatever the raw payload looks like, so the decoded content counts too.
 */
internal fun readDiagnostic(read: DecodedBarcode): String =
    valueDiagnostic(read.rawValue, if (read.content is ScannedContent.DriverLicense) Barcode.TYPE_DRIVER_LICENSE else null)

/**
 * What a diagnostics log says about a read ML Kit reported but [isDecoded] dropped: its format,
 * whether a text value came with it, how many raw bytes it carried and its box size. This tells
 * a code ML Kit only located (UNKNOWN, no bytes) from one it decoded into bytes with no text
 * value (binary content). Never the value or the bytes themselves.
 */
internal fun droppedReadDiagnostic(read: RawRead): String {
    val value = when {
        read.rawValue == null -> "null"
        read.rawValue.isBlank() -> "blank"
        else -> "present"
    }
    val box = read.box?.let { "${it.right - it.left + 1}x${it.bottom - it.top + 1}" } ?: "none"
    return "${barcodeFormatNameFor(read.format)} value=$value bytes=${read.rawBytesLength} box=$box"
}

/** Every DNI layout separates its fields with "@"; ordinary text rarely has this many. */
private fun looksLikeDni(value: String): Boolean = value.count { it == '@' } >= DNI_LIKE_SEPARATORS

private const val DNI_LIKE_SEPARATORS = 6
