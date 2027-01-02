package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.capped
import com.sensescan.guidance.content.cappedList
import com.sensescan.guidance.content.contentFromUntypedText
import com.sensescan.guidance.content.driverLicenseOf
import com.sensescan.guidance.content.parseAamvaDriverLicense
import com.sensescan.guidance.content.parseArcaInvoice
import com.sensescan.guidance.content.parseCryptoPayment
import com.sensescan.guidance.content.parseGs1DigitalLink
import com.sensescan.guidance.content.parsePasskeySignIn
import com.sensescan.guidance.content.parseSpainInvoice
import com.sensescan.guidance.content.parseTwoFactorContent
import com.sensescan.guidance.content.parseUpiContent
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.content.withUpcEMark as coreWithUpcEMark
import java.util.Calendar

/**
 * The typed fields ML Kit extracted from a barcode's structured payload (`Barcode.getUrl()`,
 * `Barcode.getWifi()`, `Barcode.getContactInfo()`, `Barcode.getCalendarEvent()`, and so on),
 * gathered by [typedFieldsOf] so [scannedContentOf] itself never takes an ML Kit `Barcode`
 * in its signature and stays plain-JVM testable without a device, Robolectric, or a
 * hand-built `Barcode` -- its own constructor needs an internal `BarcodeSource` that cannot
 * be built outside ML Kit.
 *
 * The Wi-Fi password never appears here: [typedFieldsOf] reduces ML Kit's raw
 * `Barcode.WiFi.password` to [wifiHasPassword] immediately, so it cannot leak into the
 * model, a screen or a spoken sentence through this type. [wifiSecurity] is likewise
 * already reduced from ML Kit's raw encryption-type int. ML Kit exposes no contact
 * birthday or note, so [ScannedContent.Contact] always gets those two as null here.
 */
data class BarcodeTypedFields(
    val valueType: Int,
    val url: String? = null,
    val wifiSsid: String? = null,
    val wifiSecurity: ScannedContent.WifiSecurity = ScannedContent.WifiSecurity.UNKNOWN,
    val wifiHasPassword: Boolean = false,
    val phoneNumber: String? = null,
    val emailAddress: String? = null,
    val smsPhoneNumber: String? = null,
    val emailSubject: String? = null,
    val emailBody: String? = null,
    val smsMessage: String? = null,
    val geoLat: Double? = null,
    val geoLng: Double? = null,
    val contactFormattedName: String? = null,
    val contactPhones: List<String> = emptyList(),
    val contactEmails: List<String> = emptyList(),
    val contactUrls: List<String> = emptyList(),
    val contactAddresses: List<String> = emptyList(),
    val contactOrganization: String? = null,
    val contactTitle: String? = null,
    val calendarSummary: String? = null,
    val calendarStart: ScannedContent.EventTime? = null,
    val calendarEnd: ScannedContent.EventTime? = null,
    val calendarLocation: String? = null,
    val calendarDescription: String? = null,
    val driverLicense: DriverLicenseFields? = null,
)

/** Fills [BarcodeTypedFields] from ML Kit's [barcode]; the adapter-side half of the mapping. */
fun typedFieldsOf(barcode: Barcode): BarcodeTypedFields {
    val wifi = barcode.wifi
    val contact = barcode.contactInfo
    val event = barcode.calendarEvent

    return BarcodeTypedFields(
        valueType = barcode.valueType,
        url = barcode.url?.url,
        wifiSsid = wifi?.ssid,
        wifiSecurity = wifiSecurityFor(wifi?.encryptionType),
        wifiHasPassword = !wifi?.password.isNullOrEmpty(),
        phoneNumber = barcode.phone?.number,
        emailAddress = barcode.email?.address,
        smsPhoneNumber = barcode.sms?.phoneNumber,
        emailSubject = barcode.email?.subject,
        emailBody = barcode.email?.body,
        smsMessage = barcode.sms?.message,
        geoLat = barcode.geoPoint?.lat,
        geoLng = barcode.geoPoint?.lng,
        contactFormattedName = contact?.name?.formattedName,
        contactPhones = contact?.phones.orEmpty().mapNotNull { it.number },
        contactEmails = contact?.emails.orEmpty().mapNotNull { it.address },
        contactUrls = contact?.urls.orEmpty(),
        contactAddresses = contact?.addresses.orEmpty().mapNotNull(::addressLineOf),
        contactOrganization = contact?.organization,
        contactTitle = contact?.title,
        calendarSummary = event?.summary,
        calendarStart = event?.start?.toEventTime(),
        calendarEnd = event?.end?.toEventTime(),
        calendarLocation = event?.location,
        calendarDescription = event?.description,
        driverLicense = barcode.driverLicense?.let { license ->
            DriverLicenseFields(
                firstName = license.firstName,
                middleName = license.middleName,
                lastName = license.lastName,
                gender = license.gender,
                licenseNumber = license.licenseNumber,
                birthDate = license.birthDate,
                issueDate = license.issueDate,
                expiryDate = license.expiryDate,
                addressStreet = license.addressStreet,
                addressCity = license.addressCity,
                addressState = license.addressState,
                addressZip = license.addressZip,
                issuingCountry = license.issuingCountry,
            )
        },
    )
}

/** ML Kit's Wi-Fi encryption-type int, mapped to the pure [ScannedContent.WifiSecurity]. */
private fun wifiSecurityFor(encryptionType: Int?): ScannedContent.WifiSecurity = when (encryptionType) {
    Barcode.WiFi.TYPE_OPEN -> ScannedContent.WifiSecurity.OPEN
    Barcode.WiFi.TYPE_WPA -> ScannedContent.WifiSecurity.WPA
    Barcode.WiFi.TYPE_WEP -> ScannedContent.WifiSecurity.WEP
    else -> ScannedContent.WifiSecurity.UNKNOWN
}

/** [Barcode.Address.getAddressLines] joined with ", ", skipping blanks; null when nothing is left. */
private fun addressLineOf(address: Barcode.Address): String? =
    address.addressLines?.filter { it.isNotBlank() }?.joinToString(", ")?.takeIf { it.isNotBlank() }

/**
 * [Barcode.CalendarDateTime] mapped to the pure [ScannedContent.EventTime] through
 * [eventTimeOf]. ML Kit exposes no separate "date-only" flag the way a raw iCalendar
 * `DTSTART;VALUE=DATE` does (see `parseICalendarEvent` in `:guidance-core`); instead it
 * reports a negative hour/minute for a date-only event, which [eventTimeOf] maps to null.
 */
private fun Barcode.CalendarDateTime.toEventTime(): ScannedContent.EventTime? =
    eventTimeOf(year = year, month = month, day = day, hours = hours, minutes = minutes, isUtc = isUtc)

/**
 * Pure mapping from ML Kit's [Barcode.CalendarDateTime] fields to [ScannedContent.EventTime].
 * ML Kit reports the month 1-based, matching the raw iCalendar digits it parses (a
 * `DTSTART:20260101` has month `01`), so it is carried across as-is with no offset.
 *
 * ML Kit uses a negative sentinel for an hour or minute it did not find (a date-only
 * event); a raw -1 must never reach [ScannedContent.EventTime] as a literal hour or
 * minute, so a negative value is mapped to null instead. The two are only ever kept
 * together: an hour with no minute (or a minute with no hour) is not a real time of
 * day, so rather than fabricating the missing half as `:00`, both become null and the
 * event falls back to date-only.
 *
 * [year]/[month]/[day] is still attacker-controlled data ML Kit parsed out of the code, so
 * a combination that is not a real date (month 13, February 30, February 29 outside a
 * leap year) yields null for the whole event time rather than a date that was never
 * actually scanned -- the same rule [formatEventTime] applies when rendering one.
 */
internal fun eventTimeOf(
    year: Int,
    month: Int,
    day: Int,
    hours: Int,
    minutes: Int,
    isUtc: Boolean,
): ScannedContent.EventTime? {
    if (!isRealDate(year, month, day)) return null
    val hasTimeOfDay = hours >= 0 && minutes >= 0
    return ScannedContent.EventTime(
        year = year,
        month = month,
        day = day,
        hour = hours.takeIf { hasTimeOfDay },
        minute = minutes.takeIf { hasTimeOfDay },
        isUtc = isUtc,
    )
}

/** Whether [year]/[month]/[day] is a real calendar date, leap years included. */
private fun isRealDate(year: Int, month: Int, day: Int): Boolean {
    if (month !in 1..12 || day !in 1..31) return false
    val calendar = java.util.Calendar.getInstance().apply {
        isLenient = false
        clear()
        set(year, month - 1, day)
    }
    return try {
        calendar.time
        true
    } catch (error: IllegalArgumentException) {
        false
    }
}

/**
 * Maps ML Kit's value type and typed fields, together with the [rawValue] payload it
 * decoded, to the pure [ScannedContent] model that `:guidance-core` announces.
 *
 * [currentYear] resolves a GS1 date's sliding-window century (see `parseGs1ElementString`
 * and [parseGs1DigitalLink]); it defaults to the device clock's own year, read here --
 * the Android edge -- rather than inside `:guidance-core`, which stays pure and takes no
 * clock reading of its own. Tests pass an explicit value instead.
 *
 * A missing or blank typed field for the reported type falls back to
 * [contentFromUntypedText] (GS1, then EMVCo, then [ScannedContent.PlainText])
 * rather than throwing or emitting a half-built content value: the payload is
 * attacker-controlled, and a corrupted or hostile code is exactly what produces a type
 * without its matching field.
 */
fun scannedContentOf(
    rawValue: String,
    fields: BarcodeTypedFields,
    currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
): ScannedContent = when (fields.valueType) {
    Barcode.TYPE_URL -> {
        val url = fields.url.nonBlank() ?: rawValue
        // A GS1 Digital Link is a URL first, so it must be tried before the plain
        // web-link mapping, or its GTIN/expiry/batch/serial would never be read.
        parseTwoFactorContent(url) ?: parsePasskeySignIn(url) ?: parseUpiContent(url) ?: parseCryptoPayment(url) ?: parseGs1DigitalLink(url, currentYear) ?: parseArcaInvoice(url) ?: parseSpainInvoice(url) ?: webLinkOf(url)
    }

    Barcode.TYPE_WIFI -> fields.wifiSsid.nonBlank()?.let { ssid ->
        ScannedContent.Wifi(
            ssid = ssid,
            security = fields.wifiSecurity,
            hasPassword = fields.wifiHasPassword && fields.wifiSecurity != ScannedContent.WifiSecurity.OPEN,
        )
    } ?: plainTextOrPayment(rawValue, currentYear)

    Barcode.TYPE_PHONE ->
        fields.phoneNumber.nonBlank()?.let { ScannedContent.Phone(it) } ?: plainTextOrPayment(rawValue, currentYear)

    Barcode.TYPE_EMAIL ->
        fields.emailAddress.nonBlank()?.let { ScannedContent.Email(it, capped(fields.emailSubject), capped(fields.emailBody)) }
            ?: plainTextOrPayment(rawValue, currentYear)

    Barcode.TYPE_SMS ->
        fields.smsPhoneNumber.nonBlank()?.let { ScannedContent.Sms(it, capped(fields.smsMessage)) }
            ?: plainTextOrPayment(rawValue, currentYear)

    Barcode.TYPE_GEO -> {
        val lat = fields.geoLat
        val lng = fields.geoLng
        if (lat != null && lng != null) ScannedContent.GeoPoint(lat, lng) else plainTextOrPayment(rawValue, currentYear)
    }

    Barcode.TYPE_CONTACT_INFO -> ScannedContent.Contact(
        name = capped(fields.contactFormattedName),
        phones = cappedList(fields.contactPhones),
        emails = cappedList(fields.contactEmails),
        organization = capped(fields.contactOrganization),
        title = capped(fields.contactTitle),
        addresses = cappedList(fields.contactAddresses),
        urls = cappedList(fields.contactUrls),
    )

    Barcode.TYPE_CALENDAR_EVENT -> ScannedContent.CalendarEvent(
        summary = capped(fields.calendarSummary),
        start = fields.calendarStart,
        end = fields.calendarEnd,
        location = capped(fields.calendarLocation),
        description = capped(fields.calendarDescription),
    )

    Barcode.TYPE_ISBN, Barcode.TYPE_PRODUCT -> ScannedContent.ProductNumber(rawValue)

    // The raw AAMVA payload first (strict, one parser for every path), then ML Kit's own
    // parsed fields; a license with no usable name falls back like any other text.
    Barcode.TYPE_DRIVER_LICENSE -> parseAamvaDriverLicense(rawValue)
        ?: fields.driverLicense?.let(::driverLicenseFromFields)
        ?: plainTextOrPayment(rawValue, currentYear)

    // TYPE_TEXT, TYPE_UNKNOWN and anything else ML Kit might report: try GS1, then
    // the EMVCo payment parser, before giving up to plain text.
    else -> plainTextOrPayment(rawValue, currentYear)
}

/**
 * The shared fallback for every value type whose own typed field was missing or blank:
 * `:guidance-core`'s [contentFromUntypedText] (payments, documents, GS1, then plain text),
 * the same fallback a ZXing read of text with no known prefix gets.
 */
private fun plainTextOrPayment(rawValue: String, currentYear: Int): ScannedContent = contentFromUntypedText(rawValue, currentYear)

private fun driverLicenseFromFields(license: DriverLicenseFields): ScannedContent.DriverLicense? = driverLicenseOf(
    firstName = license.firstName,
    middleName = license.middleName,
    lastName = license.lastName,
    gender = license.gender,
    licenseNumber = license.licenseNumber,
    birthDate = license.birthDate,
    issueDate = license.issueDate,
    expiryDate = license.expiryDate,
    street = license.addressStreet,
    city = license.addressCity,
    state = license.addressState,
    zip = license.addressZip,
    country = license.issuingCountry,
)

/** A blank typed field would leave an empty slot in the spoken sentence; treat it as missing. */
private fun String?.nonBlank(): String? = this?.takeIf { it.isNotBlank() }

/**
 * ML Kit's parsed fields of a driver license (`Barcode.DriverLicense`), reduced to plain
 * strings so [scannedContentOf] stays JVM-testable. Personal data: [toString] is redacted so
 * no log line of [BarcodeTypedFields] can leak a field. Dates are as ML Kit reports them
 * (`MMDDYYYY` for the US, `YYYYMMDD` for Canada, resolved by [issuingCountry]).
 */
data class DriverLicenseFields(
    val firstName: String? = null,
    val middleName: String? = null,
    val lastName: String? = null,
    val gender: String? = null,
    val licenseNumber: String? = null,
    val birthDate: String? = null,
    val issueDate: String? = null,
    val expiryDate: String? = null,
    val addressStreet: String? = null,
    val addressCity: String? = null,
    val addressState: String? = null,
    val addressZip: String? = null,
    val issuingCountry: String? = null,
) {
    override fun toString(): String = "DriverLicenseFields(redacted)"
}

/**
 * Marks an eight-digit product number read as a UPC-E ([upcE]), the one fact its digits alone cannot
 * give (an EAN-8 has the same shape); the rule lives in `:guidance-core`'s `withUpcEMark`.
 */
internal fun withUpcEMark(content: ScannedContent, upcE: Boolean): ScannedContent = coreWithUpcEMark(content, upcE)
