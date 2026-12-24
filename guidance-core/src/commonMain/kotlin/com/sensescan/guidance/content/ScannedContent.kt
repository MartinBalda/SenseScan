package com.sensescan.guidance.content

/**
 * What a scanned code *is*, independent of wording: a typed, pure model built from the
 * decoded payload, never from anything acted upon. Announce only; the raw value scanned
 * is still what "Accept and go back" and "Copy" return (see the feature's out-of-scope note).
 */
sealed interface ScannedContent {

    /**
     * A web link: the host a browser would actually navigate to, and the full address.
     *
     * [registrableDomain] is the part of [host] that actually decides who controls the
     * site -- the public suffix plus one label, e.g. `sitiotrucho.com` for a host of
     * `mercadopago.com.ar.sitiotrucho.com` -- so the sentence, the details and the
     * "Open link" confirmation can name the real owner instead of the full,
     * attacker-chosen host. Null falls back to [host] everywhere it would otherwise be
     * named: an IP literal, a host that is itself a public suffix, or (never guessing)
     * when the bundled Public Suffix List resource could not be loaded at all -- see
     * `registrableDomainOf` in `:guidance-core`. Filled only by [webLinkOf]; every
     * other construction site is a test fixture.
     */
    data class WebLink(
        val host: String,
        val secure: Boolean,
        val url: String,
        val registrableDomain: String? = null,
    ) : ScannedContent

    /** How a Wi-Fi network scanned from a code is protected, or [UNKNOWN] for anything else. */
    enum class WifiSecurity { OPEN, WPA, WEP, UNKNOWN }

    /**
     * A Wi-Fi network. [hasPassword] is announced; the password itself never is, since
     * the raw value may still be read in public. The password is never stored here: see
     * `wifiPasswordOf` for the one place it is ever read out of a scanned `WIFI:` text,
     * used only by an explicit "Connect" action, never by a mapping, screen or speech path.
     */
    data class Wifi(
        val ssid: String,
        val security: WifiSecurity = WifiSecurity.UNKNOWN,
        val hasPassword: Boolean,
    ) : ScannedContent

    data class Phone(val number: String) : ScannedContent

    /** An email address; [subject] and [body] come from the code's `mailto:` query, capped and trimmed. */
    data class Email(
        val address: String,
        val subject: String? = null,
        val body: String? = null,
    ) : ScannedContent

    /** A text message destination; [message] is the pre-filled text of the code, capped and trimmed. */
    data class Sms(
        val number: String,
        val message: String? = null,
    ) : ScannedContent

    data class GeoPoint(val lat: Double, val lng: Double) : ScannedContent

    /**
     * A contact card. Every field beyond [name] defaults so a call site that only ever
     * knew a name (`Contact(name)`) keeps compiling unchanged. Lists are already capped
     * and trimmed by the parser that built them (see `parseVCardContact`,
     * `parseMeCardContact`, `cappedList`) so a hostile code cannot flood the result screen.
     */
    data class Contact(
        val name: String?,
        val phones: List<String> = emptyList(),
        val emails: List<String> = emptyList(),
        val organization: String? = null,
        val title: String? = null,
        val addresses: List<String> = emptyList(),
        val urls: List<String> = emptyList(),
        val birthday: String? = null,
        val note: String? = null,
    ) : ScannedContent

    /**
     * One point in time from a calendar event's `DTSTART`/`DTEND`. [hour] and [minute] are
     * null for a date-only event (an iCalendar `VALUE=DATE` or a bare `YYYYMMDD` value);
     * ML Kit's own typed field exposes no such distinction, so a date-only event mapped
     * from ML Kit instead carries whatever hour/minute it reports (see `typedFieldsOf`).
     */
    data class EventTime(
        val year: Int,
        val month: Int,
        val day: Int,
        val hour: Int? = null,
        val minute: Int? = null,
        val isUtc: Boolean = false,
    )

    /** A calendar event. Every field beyond [summary] defaults, for the same reason as [Contact]. */
    data class CalendarEvent(
        val summary: String?,
        val start: EventTime? = null,
        val end: EventTime? = null,
        val location: String? = null,
        val description: String? = null,
    ) : ScannedContent

    /**
     * An EAN/UPC/ISBN product code; digits only, no lookup performed here. [upcE] is true when the
     * barcode format was UPC-E: its eight digits look like an EAN-8's, so the format is what tells them apart.
     */
    data class ProductNumber(val digits: String, val upcE: Boolean = false) : ScannedContent

    /**
     * GS1 product data read offline from a GS1 DataMatrix element string or a GS1
     * Digital Link URL (see [parseGs1ElementString] and [parseGs1DigitalLink]):
     * exactly the application identifiers `01` (GTIN, always 14 digits, check digit
     * verified), `17` (expiry), `15` (best-before), `10` (batch/lot), `21`
     * (serial), one of `710`-`715` ([nationalMedicineCode], with its AI in [nationalMedicineAi]),
     * `310n` ([netWeightKg], net weight in kilograms, on weighed food) and one of `392n`/`393n`
     * ([price], the amount payable). No product lookup is performed here -- the digits are shown and
     * announced generically ("Product"), never as "medicine" or any other guess at
     * what the code actually is; see the feature's safety rule.
     *
     * [link] is the original GS1 Digital Link URL when this was read from one, null
     * for an element string; a non-null [link] keeps the existing "Open link"
     * action, exactly like [WebLink].
     */
    data class Gs1Product(
        val gtin: String,
        val expiry: Gs1Date? = null,
        val bestBefore: Gs1Date? = null,
        val batch: String? = null,
        val serial: String? = null,
        val nationalMedicineCode: String? = null,
        val nationalMedicineAi: String? = null,
        val link: String? = null,
        val netWeightKg: Gs1Decimal? = null,
        val price: Gs1Price? = null,
    ) : ScannedContent

    /**
     * GS1-looking data that failed the safety checks (see [parseGs1ElementString] and
     * [looksLikeGs1ElementString]): the text starts with what would be application
     * identifier `01` (or `(01)`) followed by 14 digits, but the rest of it did not
     * survive [parseGs1ElementString]'s own validation -- an invalid GTIN check digit,
     * an invalid date, a missing separator, or any other doubt the parser refuses to
     * guess at. Never shows parsed fields: there is nothing safe to show. [raw] is the
     * original scanned text, kept only for the detail screen and "Copy"/"Use this
     * code", exactly like every other kind.
     */
    data class Gs1Unreadable(val raw: String) : ScannedContent

    /** An EMVCo merchant-presented payment request, parsed by [parseEmvPayment]. */
    data class Payment(
        val merchantName: String,
        val city: String?,
        val amount: String?,
        val currencyCode: String?,
        val pix: Boolean = false,
    ) : ScannedContent

    /**
     * The front-of-card PDF417 of a current Argentine national identity card (DNI), read
     * by [parseArgentineDni] only when every strict rule there holds. Personal data: every
     * field is kept exactly as read (PDF417 text carries no accents, and some cards show
     * mangled names; a name is never "fixed"), the dates are real calendar dates, and
     * [cuilFragment] is the optional 3-digit last field, which is not a full CUIL and is
     * never announced. The raw value scanned travels beside this type, as for every other
     * kind. [toString] is redacted on purpose so no log line or crash report can leak a
     * field; this type must never be logged, stored or sent anywhere.
     */
    data class ArgentineDni(
        val procedureNumber: String,
        val surnames: String,
        val givenNames: String,
        val sex: String,
        val documentNumber: String,
        val copyLetter: String,
        val birthDate: Gs1Date,
        val issueDate: Gs1Date,
        val cuilFragment: String? = null,
    ) : ScannedContent {
        override fun toString(): String = "ArgentineDni(redacted)"
    }

    /**
     * A SEPA credit transfer request (EPC069-12 QR), read by [parseEpcPayment]. Announced only:
     * SenseScan never pays. [iban] is compact and checksum-verified; [amount] is a plain decimal
     * in [currency] (always `EUR`), null when the code leaves it to the payer.
     */
    data class EpcPayment(
        val beneficiary: String,
        val iban: String,
        val amount: String?,
        val currency: String,
        val remittance: String?,
    ) : ScannedContent

    /**
     * A Chilean SII electronic stamp (Timbre Electronico), read by [parseChileTaxStamp] from
     * the `DD` fields only. Announced only; the receiver is never kept. [documentType] is the
     * SII document code (39 and 41 receipts, 33 and 34 invoices), [amount] the total in Chilean
     * pesos and [firstItem] the first item line, if any.
     */
    data class ChileTaxStamp(
        val issuerRut: String,
        val documentType: String,
        val folio: String,
        val date: Gs1Date,
        val amount: String,
        val firstItem: String?,
    ) : ScannedContent

    /**
     * A Spanish invoice verification QR (VERI*FACTU), read by [parseSpainInvoice]. Announced
     * only; [url] (the original AEAT address) keeps the "Open link" action. [amount] is the
     * invoice total in euros as a plain decimal (negative for a credit note).
     */
    data class SpainInvoice(
        val issuerNif: String,
        val invoiceNumber: String,
        val date: Gs1Date,
        val amount: String,
        val url: String,
    ) : ScannedContent

    /**
     * A Swiss QR-bill payment slip, read by [parseSwissQrBill]. Announced only: SenseScan never
     * pays. [amount] is null when the payer fills it in; [reference] is the QR or creditor
     * reference, null for none; [additionalInfo] is the free message of the bill.
     */
    data class SwissQrBill(
        val creditorName: String,
        val iban: String,
        val amount: String?,
        val currency: String,
        val reference: String?,
        val additionalInfo: String?,
    ) : ScannedContent

    /**
     * An Argentine electronic invoice QR (ARCA, formerly AFIP), read by [parseArcaInvoice].
     * Announced only: the receiver's document is not a field. [url] is the original address,
     * whose base64 `p` still encodes that document (it is NOT rebuilt without it: ARCA's
     * verifier is not known to accept that), so it is used only for the "Open link" action and
     * the link warnings. It is never shown, copied or printed: [toString] is redacted and the
     * details show only its host. [amount] is the invoice total as a
     * plain decimal in [currency] (ARCA's 3-character code, for example `PES` or `DOL`).
     */
    data class ArcaInvoice(
        val date: Gs1Date,
        val issuerCuit: String,
        val amount: String,
        val currency: String,
        val pointOfSale: String,
        val voucherType: String,
        val voucherNumber: String,
        val url: String,
    ) : ScannedContent {
        override fun toString(): String = "ArcaInvoice(redacted)"
    }

    /**
     * A US or Canadian driver license, read by [parseAamvaDriverLicense] (or built from ML Kit's
     * parsed fields by [driverLicenseOf]). Personal data, treated exactly like [ArgentineDni]:
     * [toString] is redacted, nothing is logged, only the name is ever spoken, Copy is marked
     * sensitive. Every field is optional except that at least one name is present; values are
     * capped and kept as read, dates are real calendar dates or null. [sex] is `M`, `F` or `X`.
     */
    data class DriverLicense(
        val firstName: String? = null,
        val middleName: String? = null,
        val lastName: String? = null,
        val sex: String? = null,
        val licenseNumber: String? = null,
        val birthDate: Gs1Date? = null,
        val issueDate: Gs1Date? = null,
        val expiryDate: Gs1Date? = null,
        val address: String? = null,
        val issuer: String? = null,
        val country: String? = null,
    ) : ScannedContent {
        override fun toString(): String = "DriverLicense(redacted)"
    }

    /** The province that issued a [HealthCard]. */
    enum class HealthCardIssuer { ONTARIO, QUEBEC }

    /**
     * An Ontario or Quebec health card, read by [parseCanadianHealthCard]. Personal data, treated
     * exactly like [DriverLicense]: [toString] is redacted, nothing is logged, only the name is ever
     * spoken, Copy is marked sensitive. [name] is as printed on the card; [healthNumber] is grouped
     * as printed (Ontario `1234-567-890-AB`, Quebec `ABCD 1234 5678`). [cardNumber] is Ontario's
     * document number from the back; [sex] (`M`, `F` or `X`) is only on a Quebec card. Dates are
     * real calendar dates or null; a Quebec expiry has only a month and ends on its last day.
     */
    data class HealthCard(
        val issuer: HealthCardIssuer,
        val name: String,
        val healthNumber: String,
        val cardNumber: String? = null,
        val sex: String? = null,
        val birthDate: Gs1Date? = null,
        val issueDate: Gs1Date? = null,
        val expiryDate: Gs1Date? = null,
    ) : ScannedContent {
        override fun toString(): String = "HealthCard(redacted)"
    }

    /**
     * An Italian tax code (codice fiscale), as on the back of the CIE identity card and the
     * health card, read by [parseItalianTaxCode]. Personal data, treated like [DriverLicense]:
     * [toString] is redacted, nothing is logged, Copy is marked sensitive, and the sentence
     * names the type only; [code], [birthDate] and [sex] (`M` or `F`) are in the details.
     */
    data class ItalianTaxCode(
        val code: String,
        val birthDate: Gs1Date,
        val sex: String,
    ) : ScannedContent {
        override fun toString(): String = "ItalianTaxCode(redacted)"
    }

    /**
     * A payload that is binary data, read by [parseBinaryData]: never shown or spoken as text,
     * since it is meaningless as text and often carries a person's name. [transportTicket] is
     * true for a UIC 918.3 railway ticket such as the Deutschlandticket. It holds no value.
     */
    data class BinaryData(val transportTicket: Boolean) : ScannedContent

    /**
     * A two-step verification setup code (`otpauth://totp` or `hotp`), read by [parseTwoFactorSetup]:
     * the service ([issuer]) and the [account] it is for. The secret key is never stored here, only
     * whether there is one: see `twoFactorSecretOf` for the one place it is read, at an explicit
     * "Show secret key" tap. [toString] is redacted, nothing is logged and Copy is sensitive.
     */
    data class TwoFactorSetup(val issuer: String?, val account: String?, val hasSecret: Boolean) : ScannedContent {
        override fun toString(): String = "TwoFactorSetup(redacted)"
    }

    /**
     * A Google Authenticator export (`otpauth-migration://`), which carries many accounts and their
     * secret keys at once: announced as what it is, with no content and nothing to show.
     */
    data object TwoFactorExport : ScannedContent

    /**
     * The QR a computer shows to sign in with a passkey from a phone (FIDO hybrid, `FIDO:/` and
     * digits), read by [parsePasskeySignIn]: announced as what it is and what it is for, with no
     * content. Its digits are a one-time key exchange, meaningless to hear.
     */
    data object PasskeySignIn : ScannedContent

    /**
     * A UPI payment link (India, NPCI), `upi://pay?...`, read by [parseUpiPayment]: the payee name, the
     * amount, its currency (INR when the link gives none) and the note. The payee address (`pa`), often a
     * phone number, is never kept.
     */
    data class UpiPayment(val payeeName: String?, val amount: String?, val currency: String, val note: String?) : ScannedContent

    /**
     * The QR of an Italian pagoPA payment notice, read by [parsePagoPaNotice]: the 18-digit notice code, the
     * creditor's 11-digit tax code (a public body's, not a person's) and the [amount] in euros as a plain
     * decimal (`"99.99"`). The QR carries no payee name.
     */
    data class PagoPaNotice(val noticeCode: String, val creditorTaxCode: String, val amount: String) : ScannedContent

    /**
     * A crypto payment link, read by [parseCryptoPayment]. [address] is the payee (the
     * recipient of a token transfer, the contract of a contract call, null for a website's transaction
     * request; an ENS name for an Ethereum name link) and [addressValid] whether its check digits match (always false when there is no address). The address is announced only by its last
     * four characters; [amount] is a plain decimal in the network's coin, null for a token or a contract call.
     */
    data class CryptoPayment(
        val network: CryptoNetwork,
        val request: CryptoRequest,
        val address: String?,
        val addressValid: Boolean,
        val amount: String?,
        val label: String?,
        val message: String?,
        val requestHost: String?,
        /** The EIP-681 chain id when it is not Ethereum mainnet (`1`); the amount is then not in ETH. */
        val chainId: String? = null,
        /** The full https URL of a Solana transaction request, so it gets the usual link warnings. */
        val requestUrl: String? = null,
    ) : ScannedContent

    /**
     * An EMV-shaped payment code that [parseEmvPayment] could not read (a bad CRC, no merchant name): announced as
     * a payment code whose payee is unknown, with nothing of its content.
     */
    data object UnreadablePayment : ScannedContent

    data class PlainText(val value: String) : ScannedContent
}

/**
 * The host a browser would actually open for [url], or null when [url] is not an
 * `http`/`https` link or has no host.
 *
 * This never uses the JDK `URI` class's lenient parsing: it walks the string explicitly so a
 * look-alike host placed in the user-info part (`https://mercadopago.com.ar@evil.example`),
 * the query or the fragment is never mistaken for the real destination. Backslashes are
 * treated as path delimiters, exactly as a browser does for the special `http`/`https`
 * schemes (WHATWG URL). Punycode labels (`xn--...`) are returned verbatim, never decoded.
 */
fun linkHostOf(url: String): String? {
    // WHATWG treats http/https as "special" schemes: a backslash works exactly like a
    // forward slash anywhere in the URL, including as the delimiter that ends the host.
    val normalized = url.replace('\\', '/')

    val schemeEnd = normalized.indexOf("://")
    if (schemeEnd <= 0) return null
    val scheme = normalized.substring(0, schemeEnd).lowercase()
    if (scheme != "http" && scheme != "https") return null

    val afterScheme = normalized.substring(schemeEnd + 3)
    val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it == -1) afterScheme.length else it }
    val authority = afterScheme.substring(0, authorityEnd)

    // Only the substring after the LAST '@' is the host:port; anything before it is
    // user-info, which is exactly where a look-alike host gets planted.
    val hostAndPort = authority.substringAfterLast('@')
    if (hostAndPort.isEmpty()) return null

    val host = if (hostAndPort.startsWith("[")) {
        // Bracketed IPv6 literal: keep the brackets, ignore a trailing ":port".
        val closing = hostAndPort.indexOf(']')
        if (closing == -1) return null
        hostAndPort.substring(0, closing + 1)
    } else {
        val colon = hostAndPort.lastIndexOf(':')
        if (colon == -1) {
            hostAndPort
        } else {
            val maybePort = hostAndPort.substring(colon + 1)
            if (maybePort.all { it.isDigit() }) hostAndPort.substring(0, colon) else hostAndPort
        }
    }

    val normalizedHost = host.lowercase().removeSuffix(".")
    return normalizedHost.ifEmpty { null }
}

/** [ScannedContent.WebLink] when [url] has a real host, else [ScannedContent.PlainText]. */
fun webLinkOf(url: String): ScannedContent {
    val host = linkHostOf(url) ?: return ScannedContent.PlainText(url)
    // Same backslash normalisation as linkHostOf, so "https:\\host" is not judged insecure
    // while its host was parsed as a real https destination.
    val secure = url.replace('\\', '/').startsWith("https://", ignoreCase = true)
    return ScannedContent.WebLink(host = host, secure = secure, url = url, registrableDomain = registrableDomainOf(host))
}
