package com.sensescan.guidance.content

private const val UPI_SCHEME = "upi:"
private const val UPI_PAY = "upi://pay"
private const val DEFAULT_UPI_CURRENCY = "INR"

/**
 * Parses a UPI payment link, `upi://pay?pa=...&pn=...&am=...&cu=...&tn=...` (NPCI's linking format,
 * scheme, host and parameter names in any case), into a [ScannedContent.UpiPayment], or null when [text]
 * is not one or has no payee address (`pa`, which must contain `@`). Values are percent-decoded and `+`
 * reads as a space, as in any URL query. The payee address is checked, never kept.
 */
fun parseUpiPayment(text: String): ScannedContent.UpiPayment? {
    val trimmed = text.trim()
    if (!trimmed.startsWith(UPI_PAY, ignoreCase = true)) return null
    val rest = trimmed.substring(UPI_PAY.length)
    if (rest.isNotEmpty() && rest[0] != '?' && rest[0] != '/') return null
    val query = rest.substringAfter('?', missingDelimiterValue = "")
    val parameters = LinkedHashMap<String, String>()
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val value = pair.substringAfter('=', missingDelimiterValue = "").replace('+', ' ')
        parameters.getOrPut(pair.substringBefore('=').lowercase()) { percentDecodeOrNull(value) ?: value }
    }
    if (parameters["pa"]?.contains('@') != true) return null
    return ScannedContent.UpiPayment(
        payeeName = capped(parameters["pn"]),
        amount = capped(parameters["am"]),
        currency = capped(parameters["cu"])?.uppercase() ?: DEFAULT_UPI_CURRENCY,
        note = capped(parameters["tn"]),
    )
}

/** True for any text with a `upi:` scheme, read or not, so diagnostics treat it as private: its address is often a phone number. */
fun looksLikeUpiCode(text: String): Boolean = text.trim().startsWith(UPI_SCHEME, ignoreCase = true)

/**
 * [parseUpiPayment] for the decoders' parser chains; any other `upi:` text (a mandate, or a pay link
 * without a readable address) is still a UPI payment that names nothing, so its address, often a phone
 * number, never reaches plain text.
 */
fun parseUpiContent(text: String): ScannedContent.UpiPayment? = parseUpiPayment(text)
    ?: ScannedContent.UpiPayment(payeeName = null, amount = null, currency = "INR", note = null).takeIf { looksLikeUpiCode(text) }
