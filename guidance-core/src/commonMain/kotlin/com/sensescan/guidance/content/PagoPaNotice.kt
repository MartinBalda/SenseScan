package com.sensescan.guidance.content

private val NOTICE_CODE = Regex("[0-9]{18}")
private val CREDITOR_TAX_CODE = Regex("[0-9]{11}")
private val AMOUNT_CENTS = Regex("[0-9]{2,11}")

/**
 * Parses the QR of a pagoPA payment notice into a [ScannedContent.PagoPaNotice], or null. The layout is
 * docs.pagopa.it's "Codice QR" (read 2026-11-21): `PAGOPA|002|<Codice Avviso>|<Codice Fiscale Ente
 * Creditore>|<Importo>`, five pipe-separated fields, version 002 only, the notice code 18 digits, the
 * creditor's tax code 11 digits and the amount 2 to 11 digits in euro cents. Anything else is not a notice.
 */
fun parsePagoPaNotice(text: String): ScannedContent.PagoPaNotice? {
    val fields = text.trim().split('|')
    if (fields.size != 5) return null
    val (identifier, version, noticeCode, creditor, cents) = fields
    if (!identifier.equals("PAGOPA", ignoreCase = true) || version != "002") return null
    if (!NOTICE_CODE.matches(noticeCode) || !CREDITOR_TAX_CODE.matches(creditor) || !AMOUNT_CENTS.matches(cents)) return null
    return ScannedContent.PagoPaNotice(
        noticeCode = noticeCode,
        creditorTaxCode = creditor,
        amount = DecimalNumber.parseOrNull(cents)?.movePointLeft(2)?.toPlainString() ?: return null,
    )
}
