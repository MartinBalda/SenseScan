package com.sensescan.guidance.content

/**
 * Formats an EMVCo payment amount (tag 54 of [parseEmvPayment], e.g. `"150.00"`) for
 * [locale], or null when [amount] does not parse as a plain decimal number.
 *
 * EMVCo amounts are always written with a dot as the decimal separator on the wire
 * (EMV QRCPS-MPM section 4.5.3) regardless of locale; this only changes how the parsed
 * number is *presented*: exactly zero cents are dropped ("150.00" -> "150"), non-zero
 * cents keep their digits, and [locale]'s own decimal separator is used when there are
 * any (a comma for Spanish). A value that fails to parse is never spoken or shown --
 * the payload is attacker-controlled, and guessing at a malformed amount would announce
 * garbage as though it were a real price.
 *
 * The digits come from the common [amountDigitsOrNull]; only the locale's separator is
 * read from the platform's locale data ([decimalSeparatorOf]).
 */
fun formatAmount(amount: String, locale: PlatformLocale): String? =
    amountDigitsOrNull(amount)?.replace('.', decimalSeparatorOf(locale))

/**
 * Formats an invoice total for [locale] with its grouping and decimal separators
 * ("1234567.5" -> "1.234.567,50" for Spanish, "1,234,567.50" for English), or null when
 * [amount] is not a plain non-negative decimal. A whole amount shows no decimals, a
 * fractional one at least two (a currency's usual cents) and every further significant
 * decimal ARCA sent. The digits come from the common [invoiceAmountOrNull].
 */
fun formatInvoiceAmount(amount: String, locale: PlatformLocale): String? =
    invoiceAmountOrNull(amount, groupingSeparatorOf(locale), decimalSeparatorOf(locale))
