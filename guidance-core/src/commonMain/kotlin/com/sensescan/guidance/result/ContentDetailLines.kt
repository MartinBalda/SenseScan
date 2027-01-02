package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.content.formatIban
import com.sensescan.guidance.content.formatQrReference
import com.sensescan.guidance.wording.DetailKeys
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/**
 * Every field [content] carries, one "Label: value" line per field -- what
 * [contentDescriptionFor]'s single short sentence deliberately leaves out. By design, speech stays short (the sentence, unchanged), but
 * every field is shown on screen and reachable one at a time by swiping, each line
 * becoming its own screen reader stop once rendered as its own view.
 *
 * A field that is null, blank or an empty list is skipped outright rather than shown as
 * an empty line. A list field (a [ScannedContent.Contact]'s phones, emails, addresses
 * and urls) gets one line per entry, already capped by the parser that built the list
 * (`ContentCaps`), so a hostile code cannot flood this screen. Never includes a Wi-Fi
 * password (see [ScannedContent.Wifi]'s KDoc) or any field the model itself does not
 * already expose; these lines are plain read-only text, no linkification.
 *
 * The list starts with a "Format: <name>" line for every kind, agreed with the
 * tester so the symbology is always readable on screen, not only when it is the sole
 * piece of information (as it used to be for [ScannedContent.ProductNumber] and
 * [ScannedContent.PlainText]). [opensIn] names the app that opens a link when it is not a browser.
 */
fun detailLinesFor(
    wording: ResultWording,
    content: ScannedContent,
    format: BarcodeFormat?,
    opensIn: String? = null,
): List<String> {
    val formatLine = detailLine(wording, DetailKeys.format, formatNameFor(wording.language, format))
    return listOf(formatLine) + contentDetailLines(wording, content, opensIn = opensIn)
}

/**
 * [content]'s own lines, without the "Format" line. [datePattern], when given, formats every
 * date with it instead of the long or medium form the screen uses; Copy passes the regional
 * numeric pattern.
 */
internal fun contentDetailLines(
    wording: ResultWording,
    content: ScannedContent,
    datePattern: String? = null,
    opensIn: String? = null,
): List<String> =
    when (content) {
        is ScannedContent.Contact -> contactDetailLines(wording, content, datePattern)

        is ScannedContent.CalendarEvent -> calendarEventDetailLines(wording, content, datePattern)

        is ScannedContent.Gs1Product -> gs1ProductDetailLines(wording, content, datePattern, opensIn)

        is ScannedContent.ArgentineDni -> argentineDniDetailLines(wording, content, datePattern)

        is ScannedContent.DriverLicense -> driverLicenseDetailLines(wording, content, datePattern)

        is ScannedContent.HealthCard -> healthCardDetailLines(wording, content, datePattern)

        is ScannedContent.ItalianTaxCode -> italianTaxCodeDetailLines(wording, content, datePattern)

        is ScannedContent.BinaryData -> emptyList()

        is ScannedContent.TwoFactorSetup -> listOfNotNull(
            content.issuer?.let { detailLine(wording, DetailKeys.service, it) },
            content.account?.let { detailLine(wording, DetailKeys.account, it) },
        )

        ScannedContent.TwoFactorExport -> emptyList()

        ScannedContent.PasskeySignIn -> emptyList()

        is ScannedContent.ArcaInvoice -> arcaInvoiceDetailLines(wording, content, datePattern, opensIn)

        is ScannedContent.SpainInvoice -> spainInvoiceDetailLines(wording, content, datePattern, opensIn)

        is ScannedContent.ChileTaxStamp -> chileTaxStampDetailLines(wording, content, datePattern)

        is ScannedContent.EpcPayment -> paymentRequestDetailLines(wording, content.beneficiary, content.iban, content.amount, content.currency, content.remittance)

        is ScannedContent.SwissQrBill ->
            paymentRequestDetailLines(
                wording,
                content.creditorName,
                content.iban,
                content.amount,
                content.currency,
                content.reference?.let(::formatQrReference),
            ) + listOfNotNull(content.additionalInfo?.let { detailLine(wording, DetailKeys.message, it) })

        is ScannedContent.Wifi -> wifiDetailLines(wording, content)

        is ScannedContent.WebLink -> webLinkDetailLines(wording, content, opensIn)

        is ScannedContent.Payment -> paymentDetailLines(wording, content)

        is ScannedContent.CryptoPayment -> listOfNotNull(
            detailLine(
                wording,
                DetailKeys.cryptoNetwork,
                content.chainId?.let { wording.text(ResultKeys.cryptoNetworkChain, cryptoNetworkName(content.network), it) }
                    ?: cryptoNetworkName(content.network),
            ),
            content.address?.let {
                detailLine(wording, DetailKeys.cryptoAddress, if (content.addressValid) it else wording.text(DetailKeys.cryptoAddressInvalid, it))
            },
            cryptoAmountText(wording, content)?.let { detailLine(wording, DetailKeys.amount, it) },
            content.label?.let { detailLine(wording, DetailKeys.cryptoName, it) },
            content.message?.let { detailLine(wording, DetailKeys.message, it) },
            content.requestHost?.let { detailLine(wording, DetailKeys.cryptoWebsite, it) },
        )

        is ScannedContent.PagoPaNotice -> listOfNotNull(
            pagoPaAmountText(wording, content)?.let { detailLine(wording, DetailKeys.amount, it) },
            detailLine(wording, DetailKeys.pagopaNoticeCode, content.noticeCode),
            detailLine(wording, DetailKeys.creditorTaxCode, content.creditorTaxCode),
        )

        is ScannedContent.UpiPayment -> listOfNotNull(
            content.payeeName?.let { detailLine(wording, DetailKeys.merchant, it) },
            upiAmountText(wording, content)?.let { detailLine(wording, DetailKeys.amount, it) } ?: amountWarningLine(wording, content),
            content.note?.let { detailLine(wording, DetailKeys.message, it) },
        )

        is ScannedContent.Gs1Unreadable ->
            listOf(detailLine(wording, DetailKeys.content, visibleGs1Raw(content.raw)))

        is ScannedContent.Phone -> listOf(detailLine(wording, DetailKeys.phone, content.number))

        is ScannedContent.Email -> listOfNotNull(
            detailLine(wording, DetailKeys.email, content.address),
            content.subject?.let { detailLine(wording, DetailKeys.subject, it) },
            content.body?.let { detailLine(wording, DetailKeys.message, it) },
        )

        // An SMS destination is itself a phone number; same label as ScannedContent.Phone.
        is ScannedContent.Sms -> listOfNotNull(
            detailLine(wording, DetailKeys.phone, content.number),
            content.message?.let { detailLine(wording, DetailKeys.message, it) },
        )

        is ScannedContent.GeoPoint -> listOf(
            detailLine(wording, DetailKeys.latitude, content.lat.toString()),
            detailLine(wording, DetailKeys.longitude, content.lng.toString()),
        )

        is ScannedContent.ProductNumber -> listOf(detailLine(wording, DetailKeys.content, content.digits))

        is ScannedContent.PlainText -> listOf(detailLine(wording, DetailKeys.content, namedHiddenCharacters(wording.language, content.value)))

        ScannedContent.UnreadablePayment -> emptyList()
    }

private fun wifiDetailLines(wording: ResultWording, wifi: ScannedContent.Wifi): List<String> = buildList {
    wifi.ssid.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.network, it)) }
    add(detailLine(wording, DetailKeys.security, wifiSecurityLabel(wording, wifi.security)))
}

private fun wifiSecurityLabel(wording: ResultWording, security: ScannedContent.WifiSecurity): String = wording.text(
    when (security) {
        ScannedContent.WifiSecurity.OPEN -> DetailKeys.wifiSecurityOpen
        ScannedContent.WifiSecurity.WPA -> DetailKeys.wifiSecurityWpa
        ScannedContent.WifiSecurity.WEP -> DetailKeys.wifiSecurityWep
        ScannedContent.WifiSecurity.UNKNOWN -> DetailKeys.wifiSecurityUnknown
    },
)

/** Domain, the app it opens in, one warning line per link warning (heard next to the name), then the address. */
private fun webLinkDetailLines(wording: ResultWording, link: ScannedContent.WebLink, opensIn: String?): List<String> = buildList {
    add(detailLine(wording, DetailKeys.domain, link.registrableDomain ?: link.host))
    opensIn?.let { add(detailLine(wording, DetailKeys.opensIn, it)) }
    addAll(linkWarningLines(wording, link.url))
    add(detailLine(wording, DetailKeys.address, link.url))
}

/**
 * [raw] with GS1's group separator (U+001D) made visible as " | ",
 * since it is otherwise an invisible control character a screen reader would silently skip
 * over, leaving no trace that a separator was ever there.
 */
private fun visibleGs1Raw(raw: String): String = raw.replace(GS1_GROUP_SEPARATOR.toString(), " | ")

private const val GS1_GROUP_SEPARATOR = '\u001D'

/** Beneficiary, IBAN in groups of four, amount and reference of an EPC or Swiss QR-bill payment request; missing fields are skipped. */
private fun paymentRequestDetailLines(
    wording: ResultWording,
    name: String,
    iban: String,
    amount: String?,
    currency: String?,
    reference: String?,
): List<String> = listOfNotNull(
    detailLine(wording, DetailKeys.beneficiary, name),
    detailLine(wording, DetailKeys.iban, formatIban(iban)),
    if (amount != null && currency != null) {
        detailLine(wording, DetailKeys.amount, invoiceAmountText(wording, amount, currency))
    } else {
        null
    },
    reference?.let { detailLine(wording, DetailKeys.reference, it) },
)

private fun paymentDetailLines(wording: ResultWording, payment: ScannedContent.Payment): List<String> = buildList {
    add(detailLine(wording, DetailKeys.merchant, payment.merchantName))
    payment.city?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.city, it)) }
    payment.amount?.let { amount ->
        val formatted = formatAmount(amount, wording.locale) ?: return@let
        add(detailLine(wording, DetailKeys.amount, emvAmountText(wording.language, formatted, payment.currencyCode)))
    }
    amountWarningLine(wording, payment)?.let(::add)
}

/** The "Warning" line in place of the amount when [paymentAmountWarning] has one. */
private fun amountWarningLine(wording: ResultWording, content: ScannedContent): String? =
    paymentAmountWarning(wording.language, content)?.let { detailLine(wording, DetailKeys.warning, it) }
