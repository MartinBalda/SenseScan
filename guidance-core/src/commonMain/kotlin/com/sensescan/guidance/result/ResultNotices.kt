package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.HiddenCharacters
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.amountDigitsOrNull
import com.sensescan.guidance.content.hiddenCharactersIn
import com.sensescan.guidance.content.isDirectionCharacter
import com.sensescan.guidance.content.isInvisibleCharacter
import com.sensescan.guidance.content.isValidGtin
import com.sensescan.guidance.wording.ArcaKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

private fun WordingLanguage.text(key: PhraseKey, vararg args: Any?): String = SenseScanWording.catalog.text(key, this, *args)

/**
 * 1.5: the line that says SenseScan does not pay, for every payment kind; null for anything else.
 * It belongs to the result text and to Copy, never to the bare result description a host gets back.
 */
fun paymentNoticeFor(language: WordingLanguage, content: ScannedContent): String? = when (content) {
    is ScannedContent.Payment, is ScannedContent.EpcPayment, is ScannedContent.SwissQrBill, is ScannedContent.UpiPayment, is ScannedContent.PagoPaNotice, is ScannedContent.CryptoPayment, ScannedContent.UnreadablePayment ->
        language.text(OutcomeKeys.paymentNotice)

    else -> null
}

/** [text] followed by the payment notice when [content] is a payment, with one period between them; otherwise [text] unchanged. */
fun withPaymentNotice(language: WordingLanguage, text: String, content: ScannedContent?): String {
    val notice = content?.let { paymentNoticeFor(language, it) } ?: return text
    return if (text.endsWith('.')) "$text $notice" else "$text. $notice"
}

/**
 * The name of an ARCA voucher type from its code ("6" -> "Factura B"), from the shared wording
 * catalog ([ArcaKeys]); an unknown code is returned as it is.
 */
fun arcaVoucherTypeText(language: WordingLanguage, code: String): String =
    ArcaKeys.voucherType(code)?.let { language.text(it) } ?: code

/**
 * The warning for an EMVCo or UPI payment whose amount is there but cannot be read ([amountDigitsOrNull]), or
 * null: without it the amount would be left out as if the code had none. It does not call
 * the code harmful, since a badly made one looks the same.
 */
fun paymentAmountWarning(language: WordingLanguage, content: ScannedContent): String? {
    val amount = when (content) {
        is ScannedContent.Payment -> content.amount
        is ScannedContent.UpiPayment -> content.amount
        else -> null
    }
    if (amount.isNullOrBlank() || amountDigitsOrNull(amount) != null) return null
    return language.text(ResultKeys.paymentAmountInvalid)
}

/** The warning for hidden characters in plain text or a web link, or null when there are none. */
fun hiddenCharactersWarning(language: WordingLanguage, content: ScannedContent): String? {
    val text = when (content) {
        is ScannedContent.PlainText -> content.value
        is ScannedContent.WebLink -> content.url
        else -> return null
    }
    return when (hiddenCharactersIn(text)) {
        HiddenCharacters.DIRECTION -> language.text(ResultKeys.hiddenDirection)
        HiddenCharacters.INVISIBLE -> language.text(ResultKeys.hiddenInvisible)
        null -> null
    }
}

/** Every warning the result sentence of [content] says, in its order: the link's, hidden characters, an unreadable amount. */
internal fun resultWarnings(language: WordingLanguage, content: ScannedContent): List<String> =
    linkUrlOf(content)?.let { linkWarningSentences(language, it) }.orEmpty() +
        listOfNotNull(hiddenCharactersWarning(language, content), paymentAmountWarning(language, content))

/** [text] with each hidden character replaced by its spoken name, such as "[invisible space]". */
fun namedHiddenCharacters(language: WordingLanguage, text: String): String {
    if (hiddenCharactersIn(text) == null) return text
    val invisible = language.text(OutcomeKeys.hiddenMarkerInvisible)
    val direction = language.text(OutcomeKeys.hiddenMarkerDirection)
    return buildString {
        for (c in text) {
            when {
                isDirectionCharacter(c) -> append(direction)
                isInvisibleCharacter(c) -> append(invisible)
                else -> append(c)
            }
        }
    }
}

/**
 * Whether a digits-only read is probably the payment barcode of an invoice. ITF (Argentine utility invoices
 * print 14 to 50+ digits): at least 14 digits and not a valid GTIN-14, which is a shipping carton's number and
 * keeps the generic note. Code 128 (AySA and ABL Vicente López print 48 digits): at least 36 digits, above the
 * 34 of a FedEx shipping label.
 */
fun isInvoicePaymentBarcode(format: BarcodeFormat?, value: String): Boolean {
    if (!value.all { it in '0'..'9' }) return false
    return when (format) {
        BarcodeFormat.ITF -> value.length >= ITF_PAYMENT_MIN_LENGTH && !isValidGtin(value)
        BarcodeFormat.CODE_128 -> value.length >= CODE_128_PAYMENT_MIN_LENGTH
        else -> false
    }
}

private const val ITF_PAYMENT_MIN_LENGTH = 14
private const val CODE_128_PAYMENT_MIN_LENGTH = 36
