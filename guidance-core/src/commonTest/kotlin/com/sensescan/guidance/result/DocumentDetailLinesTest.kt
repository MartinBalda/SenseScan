package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatBirthday
import com.sensescan.guidance.content.formatEventTime
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The detail lines of the kinds that carry dates or identify a person or a document.
 * Expectations are copied from `ScannedContentDetailsTest`, `LinkOpensInAppFollowUpTest` and the
 * `*ResultTest` classes in `:ui-android`, without their leading "Format" line, which the dispatcher
 * adds. Dates are platform locale data, so they are composed here with the core formatters; the
 * literal dates and amounts are pinned on the JVM by `DocumentDetailLinesJvmTest`.
 */
class DocumentDetailLinesTest {

    private val today = Gs1Date(2026, 11, 25)
    private val enLocale = platformLocaleOf("en", "US")
    private val esLocale = platformLocaleOf("es", "US")
    private val english = ResultWording(WordingLanguage.ENGLISH, enLocale, today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, esLocale, today)

    private val birth = Gs1Date(1990, 2, 1)
    private val issue = Gs1Date(2020, 4, 3)

    private val dni = ScannedContent.ArgentineDni(
        procedureNumber = "00000000001", surnames = "PEREZ GOMEZ", givenNames = "ANA LUCIA", sex = "F",
        documentNumber = "10000001", copyLetter = "A", birthDate = birth, issueDate = issue, cuilFragment = "123",
    )
    private val arca = ScannedContent.ArcaInvoice(
        date = Gs1Date(2020, 10, 13),
        issuerCuit = "30000000007",
        amount = "12100",
        currency = "DOL",
        pointOfSale = "10",
        voucherType = "1",
        voucherNumber = "94",
        url = "https://www.arca.gob.ar/fe/qr/?p=abc",
    )
    private val spainUrl = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=1&fecha=01-09-2024&importe=241.40"
    private val spain = ScannedContent.SpainInvoice(
        issuerNif = "89890001K",
        invoiceNumber = "12345678-G33",
        date = Gs1Date(2024, 9, 1),
        amount = "241.40",
        url = spainUrl,
    )

    // -- Contact and calendar event --------------------------------------------------------

    @Test
    fun `a contact's details carry every field one line each`() {
        val contact = ScannedContent.Contact(
            name = "Martín",
            phones = listOf("+54 11 2233 4455"),
            emails = listOf("martin@example.com"),
            organization = "Acme",
            title = "Engineer",
            addresses = listOf("123 Main St"),
            urls = listOf("https://martin.example"),
            birthday = "1990-05-20",
            note = "met at a conference",
        )
        assertEquals(
            listOf(
                "Name: Martín",
                "Phone: +54 11 2233 4455",
                "Email: martin@example.com",
                "Organization: Acme",
                "Job title: Engineer",
                "Address: 123 Main St",
                "Web: https://martin.example",
                "Birthday: ${formatBirthday("1990-05-20", enLocale)}",
                "Note: met at a conference",
            ),
            contactDetailLines(english, contact),
        )
        assertEquals(
            listOf("Nombre: Martín", "Teléfono: +54 11 2233 4455", "Correo electrónico: martin@example.com"),
            contactDetailLines(spanish, contact).take(3),
        )
    }

    @Test
    fun `a nameless contact has no lines and several phones and emails keep their order`() {
        assertEquals(emptyList<String>(), contactDetailLines(english, ScannedContent.Contact(name = null)))
        assertEquals(
            listOf("Name: Ana", "Phone: 1", "Phone: 2", "Phone: 3", "Email: a@x.com", "Email: b@x.com"),
            contactDetailLines(english, ScannedContent.Contact(name = "Ana", phones = listOf("1", "2", "3"), emails = listOf("a@x.com", "b@x.com"))),
        )
    }

    @Test
    fun `a calendar event's details carry title start end location and description`() {
        val start = ScannedContent.EventTime(2027, 8, 31, 14, 0, isUtc = true)
        val end = ScannedContent.EventTime(2027, 8, 31, 15, 0, isUtc = true)
        val event = ScannedContent.CalendarEvent(summary = "Team sync", start = start, end = end, location = "Room 4", description = "Quarterly review")
        val lines = calendarEventDetailLines(english, event)

        assertEquals(
            listOf(
                "Title: Team sync",
                "Starts: ${formatEventTime(start, enLocale)}",
                "Ends: ${formatEventTime(end, enLocale)}",
                "Location: Room 4",
                "Description: Quarterly review",
            ),
            lines,
        )
        assertTrue(lines[1].endsWith("UTC"))
        assertEquals("Comienza: ${formatEventTime(start, esLocale)}", calendarEventDetailLines(spanish, event)[1])
    }

    // -- GS1 product -----------------------------------------------------------------------

    @Test
    fun `a gs1 product's details show the product code expiry batch serial and medicine code`() {
        assertEquals(
            listOf(
                "Product code: 07622300123456",
                "Expires: ${formatGs1Date(Gs1Date(2027, 8, 31), enLocale)}",
                "Batch: L2309A",
                "Serial number: SN-1",
            ),
            gs1ProductDetailLines(english, ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2027, 8, 31), batch = "L2309A", serial = "SN-1")),
        )
        assertEquals(
            listOf("Product code: 08436531242879", "Batch: B007", "Serial number: 553M2VRX8D79H5", "National medicine code: 6981375"),
            gs1ProductDetailLines(
                english,
                ScannedContent.Gs1Product(gtin = "08436531242879", batch = "B007", serial = "553M2VRX8D79H5", nationalMedicineCode = "6981375"),
            ),
        )
    }

    @Test
    fun `an already-expired gs1 product says so right after the date against the wording's today`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", expiry = Gs1Date(2025, 3, 31))

        assertEquals("Expires: ${formatGs1Date(Gs1Date(2025, 3, 31), enLocale)}, expired", gs1ProductDetailLines(english, product)[1])
        assertEquals("Vence: ${formatGs1Date(Gs1Date(2025, 3, 31), esLocale)}, vencido", gs1ProductDetailLines(spanish, product)[1])
        val before = ResultWording(WordingLanguage.ENGLISH, enLocale, Gs1Date(2025, 3, 1))
        assertEquals("Expires: ${formatGs1Date(Gs1Date(2025, 3, 31), enLocale)}", gs1ProductDetailLines(before, product)[1])
    }

    @Test
    fun `a gs1 Digital Link keeps its warnings and Address line with Opens in just before`() {
        val link = "http://example.com/01/07622300123456"
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", link = link)

        assertEquals(
            listOf("Product code: 07622300123456", "Warning: It does not use a secure connection.", "Address: $link"),
            gs1ProductDetailLines(english, product),
        )
        assertEquals(
            listOf("Product code: 07622300123456", "Opens in: WhatsApp", "Warning: It does not use a secure connection.", "Address: $link"),
            gs1ProductDetailLines(english, product, opensIn = "WhatsApp"),
        )
        assertEquals("Aviso: No usa una conexión segura.", gs1ProductDetailLines(spanish, product)[1])
    }

    // -- Identity documents ----------------------------------------------------------------

    @Test
    fun `a DNI's details are one labelled line per field in order never the CUIL fragment`() {
        assertEquals(
            listOf(
                "Procedure number: 00000000001",
                "Surnames: Perez Gomez",
                "Given names: Ana Lucia",
                "Sex: F",
                "Document number: 10000001",
                "Copy: A",
                "Date of birth: ${formatGs1Date(birth, enLocale)}",
                "Issue date: ${formatGs1Date(issue, enLocale)}",
            ),
            argentineDniDetailLines(english, dni),
        )
        assertEquals(
            listOf(
                "Número de trámite: 00000000001",
                "Apellidos: Perez Gomez",
                "Nombres: Ana Lucia",
                "Sexo: F",
                "Número de documento: 10000001",
                "Ejemplar: A",
                "Fecha de nacimiento: ${formatGs1Date(birth, esLocale)}",
                "Fecha de emisión: ${formatGs1Date(issue, esLocale)}",
            ),
            argentineDniDetailLines(spanish, dni),
        )
        assertFalse(argentineDniDetailLines(english, dni).any { it.contains("123") || it.contains("CUIL") })
    }

    @Test
    fun `a driver license's details are one labelled line per field and skip missing ones`() {
        val license = ScannedContent.DriverLicense(
            firstName = "MICHAEL", middleName = "JOHN", lastName = "SAMPLE", sex = "M", licenseNumber = "T64235789",
            birthDate = Gs1Date(1991, 6, 22), issueDate = Gs1Date(2017, 6, 22), expiryDate = Gs1Date(2025, 6, 22),
            address = "2300 WEST BROAD STREET, RICHMOND, VA 232690000", issuer = "VA", country = "USA",
        )
        assertEquals(
            listOf(
                "Last name: Sample",
                "First name: Michael",
                "Middle name: John",
                "Sex: M",
                "License number: T64235789",
                "Date of birth: ${formatGs1Date(Gs1Date(1991, 6, 22), enLocale)}",
                "Issue date: ${formatGs1Date(Gs1Date(2017, 6, 22), enLocale)}",
                "Expiration date: ${formatGs1Date(Gs1Date(2025, 6, 22), enLocale)}",
                "Address: 2300 WEST BROAD STREET, RICHMOND, VA 232690000",
                "State or province: VA",
                "Country: USA",
            ),
            driverLicenseDetailLines(english, license),
        )
        assertEquals(
            listOf("Apellido: Sample", "Nombre: Michael", "Fecha de nacimiento: ${formatGs1Date(Gs1Date(1991, 6, 22), esLocale)}"),
            driverLicenseDetailLines(spanish, ScannedContent.DriverLicense(lastName = "SAMPLE", firstName = "MICHAEL", birthDate = Gs1Date(1991, 6, 22))),
        )
    }

    @Test
    fun `a health card's details name the province and skip missing fields`() {
        val ontario = ScannedContent.HealthCard(
            issuer = ScannedContent.HealthCardIssuer.ONTARIO,
            name = "ANA PEREZ",
            healthNumber = "1234-567-897-XY",
            cardNumber = "AB1234567",
            birthDate = Gs1Date(1990, 1, 2),
            issueDate = Gs1Date(2020, 3, 4),
            expiryDate = Gs1Date(2025, 1, 2),
        )
        val quebec = ScannedContent.HealthCard(
            issuer = ScannedContent.HealthCardIssuer.QUEBEC,
            name = "ANA PEREZ",
            healthNumber = "PERA 9001 0212",
            sex = "F",
            birthDate = Gs1Date(1990, 1, 2),
            expiryDate = Gs1Date(2027, 10, 31),
        )
        assertEquals(
            listOf(
                "Name: Ana Perez",
                "Health number: 1234-567-897-XY",
                "Card number: AB1234567",
                "Date of birth: ${formatGs1Date(Gs1Date(1990, 1, 2), enLocale)}",
                "Issue date: ${formatGs1Date(Gs1Date(2020, 3, 4), enLocale)}",
                "Expiration date: ${formatGs1Date(Gs1Date(2025, 1, 2), enLocale)}",
                "Province: Ontario",
            ),
            healthCardDetailLines(english, ontario),
        )
        assertEquals(
            listOf(
                "Nombre: Ana Perez",
                "Número de salud: PERA 9001 0212",
                "Sexo: F",
                "Fecha de nacimiento: ${formatGs1Date(Gs1Date(1990, 1, 2), esLocale)}",
                "Fecha de vencimiento: ${formatGs1Date(Gs1Date(2027, 10, 31), esLocale)}",
                "Provincia: Quebec",
            ),
            healthCardDetailLines(spanish, quebec),
        )
    }

    @Test
    fun `an Italian tax code's details are the code the birth date and the sex`() {
        val taxCode = ScannedContent.ItalianTaxCode(code = "RSSMRA80A01H501U", birthDate = Gs1Date(1980, 1, 1), sex = "M")

        assertEquals(
            listOf("Tax code: RSSMRA80A01H501U", "Date of birth: ${formatGs1Date(Gs1Date(1980, 1, 1), enLocale)}", "Sex: M"),
            italianTaxCodeDetailLines(english, taxCode),
        )
        assertEquals(
            listOf("Código fiscal: RSSMRA80A01H501U", "Fecha de nacimiento: ${formatGs1Date(Gs1Date(1980, 1, 1), esLocale)}", "Sexo: M"),
            italianTaxCodeDetailLines(spanish, taxCode),
        )
    }

    // -- Invoices --------------------------------------------------------------------------

    @Test
    fun `an ARCA invoice's details are labelled show only the host and never the receiver`() {
        val lines = arcaInvoiceDetailLines(english, arca)

        assertEquals(
            listOf(
                "Date: ${formatGs1Date(Gs1Date(2020, 10, 13), enLocale)}",
                "Issuer CUIT: 30-00000000-7",
                "Amount: ${invoiceAmountText(english, "12100", "DOL", invoiceAmountLocale(english, arca))}",
                "Voucher type: Invoice A",
                "Point of sale: 10",
                "Number: 94",
                "Address: www.arca.gob.ar",
            ),
            lines,
        )
        assertFalse(lines.any { it.contains("?p=") })
        assertTrue(arcaInvoiceDetailLines(english, arca.copy(voucherType = "999")).contains("Voucher type: 999"))
        assertTrue(arcaInvoiceDetailLines(spanish, arca.copy(voucherType = "6")).contains("Tipo de comprobante: Factura B"))
    }

    @Test
    fun `a derived invoice link's Opens in line comes just before its address`() {
        listOf(arcaInvoiceDetailLines(english, arca, opensIn = "WhatsApp"), spainInvoiceDetailLines(english, spain, opensIn = "WhatsApp")).forEach { lines ->
            val at = lines.indexOf("Opens in: WhatsApp")
            assertTrue(at > 0, "$lines")
            assertTrue(lines[at + 1].startsWith("Address: "), "$lines")
        }
        assertTrue(arcaInvoiceDetailLines(spanish, arca, opensIn = "WhatsApp").contains("Se abre en: WhatsApp"))
    }

    @Test
    fun `a Chilean stamp's details are labelled and never hold the receiver`() {
        val receipt = ScannedContent.ChileTaxStamp(
            issuerRut = "97975000-5",
            documentType = "39",
            folio = "27",
            date = Gs1Date(2024, 9, 8),
            amount = "502946",
            firstItem = "Cajon AFECTO",
        )
        assertEquals(
            listOf(
                "Date: ${formatGs1Date(Gs1Date(2024, 9, 8), enLocale)}",
                "Issuer RUT: 97975000-5",
                "Document type: 39",
                "Folio: 27",
                "Amount: ${invoiceAmountText(english, "502946", "CLP", invoiceAmountLocale(english, receipt))}",
                "Item: Cajon AFECTO",
            ),
            chileTaxStampDetailLines(english, receipt),
        )
        assertEquals("RUT del emisor: 97975000-5", chileTaxStampDetailLines(spanish, receipt)[1])
    }

    @Test
    fun `a Spanish invoice's details are labelled and keep the original address`() {
        assertEquals(
            listOf(
                "Date: ${formatGs1Date(Gs1Date(2024, 9, 1), enLocale)}",
                "Issuer NIF: 89890001K",
                "Invoice number: 12345678-G33",
                "Amount: ${invoiceAmountText(english, "241.40", "EUR", invoiceAmountLocale(english, spain))}",
                "Address: $spainUrl",
            ),
            spainInvoiceDetailLines(english, spain),
        )
        assertEquals("NIF del emisor: 89890001K", spainInvoiceDetailLines(spanish, spain)[1])
    }
}
