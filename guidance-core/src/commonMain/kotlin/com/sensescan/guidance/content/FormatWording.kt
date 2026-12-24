package com.sensescan.guidance.content

/**
 * Adjusts a localised format name (see `BarcodeFormatName` in `:scanner-android` and its
 * display strings in `:ui-android`) so it reads naturally in the middle of a sentence,
 * where [name] is normally shown at the start of its own ("QR code", "Código QR").
 *
 * A Spanish name starts with a whole word ("Código QR", "Código de barras EAN-13") and
 * must read lowercased mid-sentence ("código QR", "código de barras EAN-13"). An English
 * name starts either with an acronym ("QR code", "EAN-13 barcode") -- which must never be
 * lowercased, since "qR code" or "eAN-13 barcode" would misread the acronym -- or with an
 * ordinary word; either way it already matches [name]'s own case. The rule that tells
 * these apart without a language flag: lowercase the first character only when the
 * second character is itself a lowercase letter, which is true for a whole word
 * ("Có", "Co") and false for an acronym ("QR", "EA", "PD").
 *
 * Some English names start with a symbology's proper name ("Data Matrix code", "Aztec
 * code", "Code 128 barcode"), which keeps its capital mid-sentence; they are listed in
 * [PROPER_NAME_PREFIXES]. A Spanish name always starts with the common noun "Código", so
 * the proper name inside it is unaffected.
 */
fun midSentence(name: String): String {
    if (name.length < 2 || !name[1].isLowerCase()) return name
    if (PROPER_NAME_PREFIXES.any { name.startsWith("$it ") }) return name
    return name[0].lowercaseChar() + name.substring(1)
}

/** Symbology names that are proper nouns and lead some English format names. */
private val PROPER_NAME_PREFIXES = listOf("Data Matrix", "Aztec", "Codabar", "Code 39", "Code 93", "Code 128", "MaxiCode")
