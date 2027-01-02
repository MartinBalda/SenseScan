package com.sensescan.guidance.content

/**
 * Whether [content] identifies a medicine, in which case no product lookup may ever run
 * for it and no cached lookup result may be shown.
 *
 * Why: a tester's Enalapril pack (a GS1 DataMatrix with GTIN 08470006773819) was announced
 * as a food, "Trigo espelta 100% integral", from wrong Open Food Facts community data. A
 * medicine must never be announced with food data, and the lookup is for groceries only.
 *
 * A [ScannedContent.Gs1Product] is a medicine when it carries a serial number (AI 21) or a
 * national healthcare reimbursement number (AI 710-715), or when its GTIN is in a national
 * medicine numbering range ([isMedicineGtin]). A [ScannedContent.ProductNumber] is one when
 * its digits are such a GTIN. Every other kind is not a product code at all.
 */
fun isMedicineIdentifier(content: ScannedContent): Boolean = when (content) {
    is ScannedContent.Gs1Product ->
        content.serial != null || content.nationalMedicineCode != null || isMedicineGtin(content.gtin)

    is ScannedContent.ProductNumber -> isMedicineGtin(content.digits)

    else -> false
}

/**
 * Whether [digits] -- a GTIN of 8 to 14 digits, in any length -- is in a national medicine
 * numbering range. It is normalized to 14 digits, then the GTIN-13 that follows the
 * packaging indicator (the leading digit) is checked for: Spain `847000`, Germany's PZN
 * NTIN `4150`, France's CIP `34009`. Anything that is not 8 to 14 digits is not one.
 */
fun isMedicineGtin(digits: String): Boolean {
    if (digits.length !in 8..14 || !digits.all { it in '0'..'9' }) return false
    val gtin13 = digits.padStart(14, '0').substring(1)
    return MEDICINE_GTIN_PREFIXES.any { gtin13.startsWith(it) }
}

private val MEDICINE_GTIN_PREFIXES = listOf("847000", "4150", "34009")

/**
 * Whether [content] counts as a medicine ([isMedicineIdentifier]) only because of its serial
 * number (AI 21): a [ScannedContent.Gs1Product] with a serial, no national medicine code and a
 * GTIN outside every medicine range. Electronics and other serialized goods look like this, so
 * the screens say "this product" instead of "this medicine" for it. It is still never looked up.
 */
fun isMedicineBySerialOnly(content: ScannedContent): Boolean =
    content is ScannedContent.Gs1Product &&
        content.serial != null &&
        content.nationalMedicineCode == null &&
        !isMedicineGtin(content.gtin)
