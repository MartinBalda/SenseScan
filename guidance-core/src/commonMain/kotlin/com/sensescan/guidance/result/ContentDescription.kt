package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatCuit
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.holdsFreeText
import com.sensescan.guidance.content.looksLikeEncodedData
import com.sensescan.guidance.content.midSentence
import com.sensescan.guidance.content.SocialLink
import com.sensescan.guidance.content.SocialLinkKind
import com.sensescan.guidance.content.socialLinkOf
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/**
 * The sentence spoken and shown for a decoded code's [ScannedContent] -- what a sighted
 * user would read at a glance ("mercadopago.com.ar", "Kiosco Juan") rather than the raw
 * payload a blind user would otherwise have no way to make sense of.
 *
 * The exact same [String] this returns is used on screen and spoken, so the screen reader
 * and the user's own eyes never disagree about what was scanned.
 *
 * A [ScannedContent.Wifi]'s password is never part of this sentence, whether spoken or
 * shown: only whether the network has one ([ScannedContent.Wifi.hasPassword]). The raw
 * value itself is never part of this sentence for typed content either -- "Use this
 * code" and "Copy" are the only paths that still return it, unchanged.
 *
 * Every kind's sentence ends with the format name ("Link to example.com, QR code"),
 * agreed with the tester so a look-alike symbology can never pass for another. The
 * format name is adjusted with [midSentence] so a Spanish name that starts with a whole
 * word reads lowercased there ("código QR") while an English name led by an acronym
 * ("QR code", "EAN-13 barcode") is left alone.
 *
 * A web link or GS1 Digital Link with warnings (asked for by the tester so a
 * look-alike is heard right after the result) gets "Attention: " and each warning sentence
 * appended after the format, in the details order. The sentences come from
 * [linkWarningSentences], each already ending in a period, so they are joined with a space
 * and nothing else.
 *
 * 1.5.2: a web link that opens in an installed app other than a browser says so right after
 * the domain ("Link to wa.me, opens in WhatsApp, QR code"); [opensIn] is that app's name,
 * null for everything else. [productName] is a known product's name (a database's or the
 * user's own label), said instead of the digits or the word "Product".
 */
fun contentDescriptionFor(
    wording: ResultWording,
    content: ScannedContent,
    format: BarcodeFormat?,
    productName: String? = null,
    opensIn: String? = null,
): String {
    val sentence = when (content) {
        // A messaging or social network link says what it opens and whose it is, the same on every
        // platform, so the app that opens it is not named.
        is ScannedContent.WebLink -> socialLinkOf(content)?.let { socialLinkSentence(wording, it) } ?: wording.text(
            when {
                opensIn == null -> if (content.secure) ResultKeys.linkSecure else ResultKeys.linkInsecure
                content.secure -> ResultKeys.linkSecureInApp
                else -> ResultKeys.linkInsecureInApp
            },
            *listOfNotNull(content.registrableDomain ?: content.host, opensIn).toTypedArray(),
        )

        is ScannedContent.Wifi -> wording.text(
            if (content.hasPassword) ResultKeys.wifiSecured else ResultKeys.wifiOpen,
            content.ssid,
        )

        is ScannedContent.Phone -> wording.text(ResultKeys.phone, content.number)
        is ScannedContent.Email -> buildString {
            append(wording.text(ResultKeys.email, content.address))
            content.subject?.let { append(wording.text(ResultKeys.messageSubject, it)) }
            content.body?.let { append(wording.text(ResultKeys.messageBody, it)) }
        }
        is ScannedContent.Sms -> buildString {
            append(wording.text(ResultKeys.sms, content.number))
            content.message?.let { append(wording.text(ResultKeys.messageBody, it)) }
        }
        is ScannedContent.GeoPoint -> wording.text(ResultKeys.geoPoint)

        is ScannedContent.Contact -> content.name?.takeIf { it.isNotBlank() }
            ?.let { name -> wording.text(ResultKeys.contactNamed, name) }
            ?: wording.text(ResultKeys.contactNameless)

        is ScannedContent.CalendarEvent -> content.summary?.takeIf { it.isNotBlank() }
            ?.let { summary -> wording.text(ResultKeys.calendarEventNamed, summary) }
            ?: wording.text(ResultKeys.calendarEventNameless)

        is ScannedContent.Payment -> paymentSentence(wording, content)
        is ScannedContent.UpiPayment -> upiPaymentSentence(wording, content)
        is ScannedContent.PagoPaNotice -> pagoPaSentence(wording, content)
        is ScannedContent.CryptoPayment -> cryptoSentence(wording, content)
        // Nothing of the payload; whoever made it is unknown.
        ScannedContent.UnreadablePayment -> wording.text(ResultKeys.unreadablePayment)

        // Only who is asked to be paid and how much; the IBAN and the reference are in the details.
        is ScannedContent.EpcPayment -> paymentRequestSentence(wording, content.beneficiary, content.amount, content.currency)
        is ScannedContent.SwissQrBill -> paymentRequestSentence(wording, content.creditorName, content.amount, content.currency)

        // The kind of document, date, total and issuer; the receiver is never read, so never spoken.
        is ScannedContent.ChileTaxStamp -> wording.text(
            when (content.documentType) {
                "39", "41" -> ResultKeys.chileReceipt
                "33", "34" -> ResultKeys.chileInvoice
                else -> ResultKeys.chileDocument
            },
            formatGs1Date(content.date, wording.locale),
            invoiceAmountText(wording, content.amount, "CLP", invoiceAmountLocale(wording, content)),
            content.issuerRut,
        )

        is ScannedContent.SpainInvoice -> wording.text(
            ResultKeys.spainInvoice,
            formatGs1Date(content.date, wording.locale),
            invoiceAmountText(wording, content.amount, "EUR", invoiceAmountLocale(wording, content)),
            content.issuerNif,
        )

        // The date, the total and who issued it; the receiver is never read, so never spoken.
        is ScannedContent.ArcaInvoice -> wording.text(
            ResultKeys.arcaInvoice,
            formatGs1Date(content.date, wording.locale),
            invoiceAmountText(wording, content.amount, content.currency, invoiceAmountLocale(wording, content)),
            formatCuit(content.issuerCuit),
        )

        is ScannedContent.Gs1Product -> gs1ProductSentence(wording, content, productName)

        // Parsed fields never got validated, so none are spoken -- just
        // the plain warning; see ScannedContent.Gs1Unreadable's own KDoc.
        is ScannedContent.Gs1Unreadable -> wording.text(ResultKeys.gs1Unreadable)

        // The names as read; every number, date and the sex are only in the details.
        is ScannedContent.ArgentineDni -> wording.text(
            ResultKeys.dni,
            personDisplayName(content.surnames),
            personDisplayName(content.givenNames),
        )

        // The name as read; every number, date, the sex and the address are only in the details.
        is ScannedContent.DriverLicense -> wording.text(
            ResultKeys.driverLicense,
            personDisplayName(listOfNotNull(content.firstName, content.lastName).joinToString(" ")),
        )

        // The province's card and the name as read; the numbers, dates and sex are only in the details.
        is ScannedContent.HealthCard -> wording.text(
            when (content.issuer) {
                ScannedContent.HealthCardIssuer.ONTARIO -> ResultKeys.healthCardOntario
                ScannedContent.HealthCardIssuer.QUEBEC -> ResultKeys.healthCardQuebec
            },
            personDisplayName(content.name),
        )

        // The type only; the code, the birth date and the sex are personal data, in the details.
        is ScannedContent.ItalianTaxCode -> wording.text(ResultKeys.italianTaxCode)

        // The service and the account, never the secret key (only "Show secret key" reveals it).
        is ScannedContent.TwoFactorSetup -> twoFactorSetupSentence(wording, content)

        // Nothing of the export: it carries many accounts and their secret keys.
        ScannedContent.TwoFactorExport -> wording.text(ResultKeys.twoFactorExport)

        // What the code is and what it is for; its digits are a one-time key exchange.
        ScannedContent.PasskeySignIn -> wording.text(ResultKeys.passkeySignIn)

        // Nothing of the payload: it is meaningless as text and may carry a person's name.
        is ScannedContent.BinaryData -> wording.text(
            if (content.transportTicket) ResultKeys.transportTicket else ResultKeys.binaryData,
        )

        // Neither type carries a real-world meaning beyond the raw digits/text, so the
        // sentence is just the value itself; the format named below is what tells them apart.
        // A known product name (a database's or the user's own label) is said instead of the digits.
        is ScannedContent.ProductNumber -> productName ?: content.digits
        // 1.5.1: an opaque token (a sign-in QR) is announced, not dictated; the raw value stays
        // in the details, Copy and "Accept and go back".
        is ScannedContent.PlainText ->
            if (looksLikeEncodedData(content.value)) wording.text(ResultKeys.encoded) else content.value
    }

    // 1.5.2: a GS1 Digital Link or an invoice QR whose address opens in an app says so like a web link does.
    val named = if (opensIn != null && content !is ScannedContent.WebLink) {
        sentence + wording.text(ResultKeys.opensInApp, opensIn)
    } else {
        sentence
    }
    val formatted = wording.text(ResultKeys.withFormat, named, midSentence(formatNameFor(wording.language, format)))
    // A tester heard only the text and the format of a Code 128 and could not tell whether
    // something had failed: say what a one-dimensional text code usually is.
    // The encoded-data note takes that place when both apply: it says whose the token is.
    val noteKey = when {
        content !is ScannedContent.PlainText -> null
        looksLikeEncodedData(content.value) -> ResultKeys.noteEncoded
        isInvoicePaymentBarcode(format, content.value) -> ResultKeys.noteItfPayment
        format.holdsFreeText -> ResultKeys.noteTextBarcode
        else -> null
    }
    val described = noteKey?.let { wording.text(ResultKeys.withNote, formatted, wording.text(it)) } ?: formatted
    val warnings = linkUrlOf(content)?.let { linkWarningSentences(wording.language, it) }.orEmpty() +
        listOfNotNull(hiddenCharactersWarning(wording.language, content), paymentAmountWarning(wording.language, content))
    if (warnings.isEmpty()) return described
    return wording.text(ResultKeys.withWarnings, described, warnings.joinToString(" "))
}

/** What [link] opens and whose it is, with a WhatsApp link's pre-filled message. */
private fun socialLinkSentence(wording: ResultWording, link: SocialLink): String {
    val network = link.network.displayName
    val name = link.name
    val sentence = when (link.kind) {
        SocialLinkKind.CHAT -> if (name != null) wording.text(ResultKeys.socialChat, network, name) else wording.text(ResultKeys.socialChatNameless, network)
        SocialLinkKind.GROUP_INVITE -> wording.text(ResultKeys.socialGroupInvite, network)
        SocialLinkKind.PROFILE -> if (name != null) wording.text(ResultKeys.socialProfile, network, name) else wording.text(ResultKeys.socialProfileNameless, network)
        SocialLinkKind.PAGE -> if (name != null) wording.text(ResultKeys.socialPage, network, name) else wording.text(ResultKeys.socialPageNameless, network)
        SocialLinkKind.CHANNEL -> if (name != null) wording.text(ResultKeys.socialChannel, network, name) else wording.text(ResultKeys.socialChannelNameless, network)
        SocialLinkKind.VIDEO -> if (name != null) wording.text(ResultKeys.socialVideoBy, network, name) else wording.text(ResultKeys.socialVideo, network)
    }
    return sentence + (link.message?.let { wording.text(ResultKeys.messageBody, it) } ?: "")
}
