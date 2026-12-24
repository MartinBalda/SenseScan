package com.sensescan.guidance.content

/**
 * The six digit Spanish "codigo nacional" (CN) that [content] carries, or null when it is not a
 * Spanish medicine pack or carries no CN. The CN is what CIMA (AEMPS) is asked about.
 *
 * Two places hold it: GS1 AI 712 (seven digits: the CN plus a check digit, which is dropped), and
 * the Spanish NTIN, a GTIN-14 of `0847000` + CN + GTIN check digit (Enalapril `08470006773819` is
 * CN `677381`; AEMPS publishes this rule). AI 712 is read first. The other national AIs
 * (710 Germany, 711 France, 713-715) are never Spanish, so they give null.
 */
fun spanishMedicineCn(content: ScannedContent): String? = when (content) {
    is ScannedContent.Gs1Product -> cnFromAi712(content) ?: cnFromSpanishNtin(content.gtin)
    is ScannedContent.ProductNumber -> cnFromSpanishNtin(content.digits)
    else -> null
}

private fun cnFromAi712(product: ScannedContent.Gs1Product): String? {
    if (product.nationalMedicineAi != SPAIN_NATIONAL_AI) return null
    val code = product.nationalMedicineCode ?: return null
    if (code.length != AI_712_LENGTH || !code.all { it in '0'..'9' }) return null
    return code.dropLast(1)
}

private fun cnFromSpanishNtin(digits: String): String? {
    if (!isValidGtin(digits)) return null
    val gtin14 = digits.padStart(GTIN_14_LENGTH, '0')
    if (!gtin14.startsWith(SPANISH_NTIN_PREFIX)) return null
    return gtin14.substring(SPANISH_NTIN_PREFIX.length, SPANISH_NTIN_PREFIX.length + CN_LENGTH)
}

private const val SPAIN_NATIONAL_AI = "712"
private const val AI_712_LENGTH = 7
private const val GTIN_14_LENGTH = 14
private const val CN_LENGTH = 6
private const val SPANISH_NTIN_PREFIX = "0847000"
