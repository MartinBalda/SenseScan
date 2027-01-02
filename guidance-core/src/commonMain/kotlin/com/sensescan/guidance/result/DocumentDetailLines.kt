package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatBirthday
import com.sensescan.guidance.content.formatCuit
import com.sensescan.guidance.content.formatEventTime
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.isExpired
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.wording.DetailKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/*
 * The result details of the kinds that carry dates or identify a person or a document: one
 * "Label: value" line per field, in the order the screen shows them. A null or blank field is
 * skipped. [datePattern], when given, formats every date with it instead of the long or medium
 * form the screen uses; Copy passes the regional numeric pattern. [opensIn] names the app that
 * opens a derived link when it is not a browser. Dates and amounts follow [ResultWording.locale].
 */

/** One "Label: value" line, the label read from the catalog. */
internal fun detailLine(wording: ResultWording, label: PhraseKey, value: String): String =
    wording.text(OutcomeKeys.detailLine, wording.text(label), value)

/**
 * One "Warning: <sentence>" line per link warning of [url], the same sentences the "Open link"
 * confirmation names, so a suspicious link is flagged on the result screen itself.
 */
internal fun linkWarningLines(wording: ResultWording, url: String): List<String> =
    linkWarningSentences(wording.language, url).map { sentence -> detailLine(wording, DetailKeys.warning, sentence) }

/** A contact's name, phones, emails, organization, job title, addresses, webs, birthday and note. */
fun contactDetailLines(
    wording: ResultWording,
    contact: ScannedContent.Contact,
    datePattern: String? = null,
): List<String> = buildList {
    contact.name?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.name, it)) }
    contact.phones.forEach { add(detailLine(wording, DetailKeys.phone, it)) }
    contact.emails.forEach { add(detailLine(wording, DetailKeys.email, it)) }
    contact.organization?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.organization, it)) }
    contact.title?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.jobTitle, it)) }
    contact.addresses.forEach { add(detailLine(wording, DetailKeys.address, it)) }
    contact.urls.forEach { add(detailLine(wording, DetailKeys.web, it)) }
    contact.birthday?.takeIf { it.isNotBlank() }?.let {
        add(detailLine(wording, DetailKeys.birthday, formatBirthday(it, wording.locale, datePattern)))
    }
    contact.note?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.note, it)) }
}

/** A calendar event's title, start, end, location and description. */
fun calendarEventDetailLines(
    wording: ResultWording,
    event: ScannedContent.CalendarEvent,
    datePattern: String? = null,
): List<String> = buildList {
    event.summary?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.eventTitle, it)) }
    event.start?.let {
        add(detailLine(wording, DetailKeys.starts, formatEventTime(it, wording.locale, datePattern)))
    }
    event.end?.let {
        add(detailLine(wording, DetailKeys.ends, formatEventTime(it, wording.locale, datePattern)))
    }
    event.location?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.location, it)) }
    event.description?.takeIf { it.isNotBlank() }
        ?.let { add(detailLine(wording, DetailKeys.description, it)) }
}

/**
 * Product code (GTIN), Expires (followed on the same line by ", expired" when it is already
 * past [ResultWording.today], so it is heard right after the date), Best before, Batch, Serial
 * number, National medicine code, and the Digital Link's own address with its warnings, as a
 * web link's details show it.
 */
fun gs1ProductDetailLines(
    wording: ResultWording,
    product: ScannedContent.Gs1Product,
    datePattern: String? = null,
    opensIn: String? = null,
): List<String> = buildList {
    add(detailLine(wording, DetailKeys.productCode, product.gtin))
    product.expiry?.let { expiry ->
        val date = formatGs1Date(expiry, wording.locale, datePattern)
        val value = if (isExpired(expiry, wording.today)) wording.text(DetailKeys.expiredDate, date) else date
        add(detailLine(wording, DetailKeys.expires, value))
    }
    product.bestBefore?.let {
        add(detailLine(wording, DetailKeys.bestBefore, formatGs1Date(it, wording.locale, datePattern)))
    }
    product.batch?.let { add(detailLine(wording, DetailKeys.batch, it)) }
    product.serial?.let { add(detailLine(wording, DetailKeys.serial, it)) }
    product.nationalMedicineCode?.let {
        add(detailLine(wording, DetailKeys.nationalMedicineCode, it))
    }
    product.netWeightKg?.let {
        add(detailLine(wording, DetailKeys.netWeight, wording.text(DetailKeys.kilograms, gs1WeightText(wording, it))))
    }
    product.price?.let { price -> gs1PriceText(wording, price)?.let { add(detailLine(wording, DetailKeys.price, it)) } }
    product.link?.let {
        opensIn?.let { app -> add(detailLine(wording, DetailKeys.opensIn, app)) }
        addAll(linkWarningLines(wording, it))
        add(detailLine(wording, DetailKeys.address, it))
    }
}

/**
 * One labelled line per field of a current Argentine DNI, in the barcode's order. Names, sex and
 * numbers are shown as read; the dates follow the locale. The CUIL fragment is deliberately not
 * shown: it is not a full CUIL and would only confuse.
 */
fun argentineDniDetailLines(
    wording: ResultWording,
    dni: ScannedContent.ArgentineDni,
    datePattern: String? = null,
): List<String> = listOf(
    detailLine(wording, DetailKeys.dniProcedureNumber, dni.procedureNumber),
    detailLine(wording, DetailKeys.dniSurnames, personDisplayName(dni.surnames)),
    detailLine(wording, DetailKeys.dniGivenNames, personDisplayName(dni.givenNames)),
    detailLine(wording, DetailKeys.dniSex, dni.sex),
    detailLine(wording, DetailKeys.dniDocumentNumber, dni.documentNumber),
    detailLine(wording, DetailKeys.dniCopy, dni.copyLetter),
    detailLine(wording, DetailKeys.dniBirthDate, formatGs1Date(dni.birthDate, wording.locale, datePattern)),
    detailLine(wording, DetailKeys.dniIssueDate, formatGs1Date(dni.issueDate, wording.locale, datePattern)),
)

/** The ARCA invoice's date, issuer, total, voucher identification and the address's host (with its link warnings). */
fun arcaInvoiceDetailLines(
    wording: ResultWording,
    invoice: ScannedContent.ArcaInvoice,
    datePattern: String? = null,
    opensIn: String? = null,
): List<String> = buildList {
    add(detailLine(wording, DetailKeys.date, formatGs1Date(invoice.date, wording.locale, datePattern)))
    add(detailLine(wording, DetailKeys.issuerCuit, formatCuit(invoice.issuerCuit)))
    add(detailLine(wording, DetailKeys.amount, invoiceAmountText(wording, invoice.amount, invoice.currency, invoiceAmountLocale(wording, invoice))))
    add(detailLine(wording, DetailKeys.voucherType, arcaVoucherTypeText(wording.language, invoice.voucherType)))
    add(detailLine(wording, DetailKeys.pointOfSale, invoice.pointOfSale))
    add(detailLine(wording, DetailKeys.number, invoice.voucherNumber))
    opensIn?.let { add(detailLine(wording, DetailKeys.opensIn, it)) }
    addAll(linkWarningLines(wording, invoice.url))
    // Only the host: the full address carries the receiver's document in its base64 and would reach Copy.
    (webLinkOf(invoice.url) as? ScannedContent.WebLink)?.host?.let { host ->
        add(detailLine(wording, DetailKeys.address, host))
    }
}

/** The Chilean stamp's date, issuer RUT, document type, folio, total and first item; the receiver is never shown. */
fun chileTaxStampDetailLines(
    wording: ResultWording,
    stamp: ScannedContent.ChileTaxStamp,
    datePattern: String? = null,
): List<String> = listOfNotNull(
    detailLine(wording, DetailKeys.date, formatGs1Date(stamp.date, wording.locale, datePattern)),
    detailLine(wording, DetailKeys.issuerRut, stamp.issuerRut),
    detailLine(wording, DetailKeys.documentType, stamp.documentType),
    detailLine(wording, DetailKeys.folio, stamp.folio),
    detailLine(wording, DetailKeys.amount, invoiceAmountText(wording, stamp.amount, "CLP", invoiceAmountLocale(wording, stamp))),
    stamp.firstItem?.let { detailLine(wording, DetailKeys.item, it) },
)

/** The Spanish invoice's date, issuer NIF, number, total and the original address (with its link warnings). */
fun spainInvoiceDetailLines(
    wording: ResultWording,
    invoice: ScannedContent.SpainInvoice,
    datePattern: String? = null,
    opensIn: String? = null,
): List<String> = buildList {
    add(detailLine(wording, DetailKeys.date, formatGs1Date(invoice.date, wording.locale, datePattern)))
    add(detailLine(wording, DetailKeys.issuerNif, invoice.issuerNif))
    add(detailLine(wording, DetailKeys.invoiceNumber, invoice.invoiceNumber))
    add(detailLine(wording, DetailKeys.amount, invoiceAmountText(wording, invoice.amount, "EUR", invoiceAmountLocale(wording, invoice))))
    opensIn?.let { add(detailLine(wording, DetailKeys.opensIn, it)) }
    addAll(linkWarningLines(wording, invoice.url))
    add(detailLine(wording, DetailKeys.address, invoice.url))
}

/** One labelled line per field a driver license carries; a missing field is skipped. */
fun driverLicenseDetailLines(
    wording: ResultWording,
    license: ScannedContent.DriverLicense,
    datePattern: String? = null,
): List<String> {
    fun text(label: PhraseKey, value: String?) = value?.let { detailLine(wording, label, it) }

    fun date(label: PhraseKey, value: Gs1Date?) = value?.let { detailLine(wording, label, formatGs1Date(it, wording.locale, datePattern)) }
    return listOfNotNull(
        text(DetailKeys.licenseLastName, license.lastName?.let(::personDisplayName)),
        text(DetailKeys.licenseFirstName, license.firstName?.let(::personDisplayName)),
        text(DetailKeys.licenseMiddleName, license.middleName?.let(::personDisplayName)),
        text(DetailKeys.dniSex, license.sex),
        text(DetailKeys.licenseNumber, license.licenseNumber),
        date(DetailKeys.dniBirthDate, license.birthDate),
        date(DetailKeys.dniIssueDate, license.issueDate),
        date(DetailKeys.licenseExpiryDate, license.expiryDate),
        text(DetailKeys.address, license.address),
        text(DetailKeys.licenseIssuer, license.issuer),
        text(DetailKeys.licenseCountry, license.country),
    )
}

/** One labelled line per field a health card carries; a missing field is skipped. */
fun healthCardDetailLines(
    wording: ResultWording,
    card: ScannedContent.HealthCard,
    datePattern: String? = null,
): List<String> {
    fun text(label: PhraseKey, value: String?) = value?.let { detailLine(wording, label, it) }

    fun date(label: PhraseKey, value: Gs1Date?) = value?.let { detailLine(wording, label, formatGs1Date(it, wording.locale, datePattern)) }
    val province = when (card.issuer) {
        ScannedContent.HealthCardIssuer.ONTARIO -> ResultKeys.provinceOntario
        ScannedContent.HealthCardIssuer.QUEBEC -> ResultKeys.provinceQuebec
    }
    return listOfNotNull(
        text(DetailKeys.name, personDisplayName(card.name)),
        text(DetailKeys.healthNumber, card.healthNumber),
        text(DetailKeys.healthCardNumber, card.cardNumber),
        text(DetailKeys.dniSex, card.sex),
        date(DetailKeys.dniBirthDate, card.birthDate),
        date(DetailKeys.dniIssueDate, card.issueDate),
        date(DetailKeys.licenseExpiryDate, card.expiryDate),
        text(DetailKeys.province, wording.text(province)),
    )
}

/** The code, the birth date and the sex an Italian tax code carries. */
fun italianTaxCodeDetailLines(
    wording: ResultWording,
    taxCode: ScannedContent.ItalianTaxCode,
    datePattern: String? = null,
): List<String> = listOf(
    detailLine(wording, DetailKeys.italianTaxCode, taxCode.code),
    detailLine(wording, DetailKeys.dniBirthDate, formatGs1Date(taxCode.birthDate, wording.locale, datePattern)),
    detailLine(wording, DetailKeys.dniSex, taxCode.sex),
)
