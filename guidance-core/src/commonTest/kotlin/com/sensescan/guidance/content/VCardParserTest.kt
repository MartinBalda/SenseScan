package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [parseVCardContact] covers the vCard 2.1/3.0/4.0 basics a real-world QR encoder uses:
 * `FN`, the `N` fallback, multiple TEL/EMAIL/URL, ADR joining, ORG/TITLE/BDAY/NOTE,
 * property groups, parameters, line folding and escaping. Test data is invented, never
 * real personal data.
 */
class VCardParserTest {

    @Test
    fun `FN names the contact when present`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:José Martín Ñandú\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact("José Martín Ñandú"), parseVCardContact(vcard))
    }

    @Test
    fun `N is used as a fallback when FN is missing - first name first`() {
        val vcard = "BEGIN:VCARD\r\nN:Ñandú;José Martín;;;\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact("José Martín Ñandú"), parseVCardContact(vcard))
    }

    @Test
    fun `FN wins over N when both are present`() {
        val vcard = "BEGIN:VCARD\r\nN:Ñandú;José;;;\r\nFN:Dr. José Ñandú\r\nEND:VCARD\r\n"

        assertEquals(ScannedContent.Contact("Dr. José Ñandú"), parseVCardContact(vcard))
    }

    @Test
    fun `no FN and no N is a nameless contact`() {
        val vcard = "BEGIN:VCARD\r\nORG:Panadería Ñandú\r\nEND:VCARD\r\n"

        assertEquals("Panadería Ñandú", parseVCardContact(vcard).organization)
        assertEquals(null, parseVCardContact(vcard).name)
    }

    @Test
    fun `a property group prefix does not stop the property from being read`() {
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nitem1.TEL:+541122334455\r\nEND:VCARD\r\n"

        assertEquals(listOf("+541122334455"), parseVCardContact(vcard).phones)
    }

    @Test
    fun `parameters on a property are ignored - only its value is kept`() {
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nTEL;TYPE=CELL:+541122334455\r\nEMAIL;TYPE=WORK:jose@example.test\r\nEND:VCARD\r\n"

        val contact = parseVCardContact(vcard)
        assertEquals(listOf("+541122334455"), contact.phones)
        assertEquals(listOf("jose@example.test"), contact.emails)
    }

    @Test
    fun `multiple TEL - EMAIL and URL properties all become list entries - in order`() {
        val vcard = "BEGIN:VCARD\r\n" +
            "FN:José Ñandú\r\n" +
            "TEL:+541100000001\r\n" +
            "TEL:+541100000002\r\n" +
            "EMAIL:jose@example.test\r\n" +
            "EMAIL:jose.work@example.test\r\n" +
            "URL:https://example.test/jose\r\n" +
            "URL:https://example.test/jose2\r\n" +
            "END:VCARD\r\n"

        val contact = parseVCardContact(vcard)
        assertEquals(listOf("+541100000001", "+541100000002"), contact.phones)
        assertEquals(listOf("jose@example.test", "jose.work@example.test"), contact.emails)
        assertEquals(listOf("https://example.test/jose", "https://example.test/jose2"), contact.urls)
    }

    @Test
    fun `ADR parts are joined with a comma - empty parts skipped`() {
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nADR:;;Calle Falsa 123;Springfield;;1234;Argentina\r\nEND:VCARD\r\n"

        assertEquals(listOf("Calle Falsa 123, Springfield, 1234, Argentina"), parseVCardContact(vcard).addresses)
    }

    @Test
    fun `multiple ADR properties become multiple address entries`() {
        val vcard = "BEGIN:VCARD\r\n" +
            "FN:José Ñandú\r\n" +
            "ADR:;;Calle Falsa 123;Springfield;;;\r\n" +
            "ADR:;;Avenida Siempre Viva 742;Springfield;;;\r\n" +
            "END:VCARD\r\n"

        assertEquals(
            listOf("Calle Falsa 123, Springfield", "Avenida Siempre Viva 742, Springfield"),
            parseVCardContact(vcard).addresses,
        )
    }

    @Test
    fun `ORG keeps only its first component`() {
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nORG:Panadería Ñandú;Ventas;Sucursal Centro\r\nEND:VCARD\r\n"

        assertEquals("Panadería Ñandú", parseVCardContact(vcard).organization)
    }

    @Test
    fun `TITLE - BDAY and NOTE are kept as plain strings`() {
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nTITLE:Panadero\r\nBDAY:19800101\r\nNOTE:Cliente frecuente\r\nEND:VCARD\r\n"

        val contact = parseVCardContact(vcard)
        assertEquals("Panadero", contact.title)
        assertEquals("19800101", contact.birthday)
        assertEquals("Cliente frecuente", contact.note)
    }

    @Test
    fun `a folded line is joined back with the line it continues`() {
        val vcard = "BEGIN:VCARD\r\nNOTE:Cliente frec\r\n uente y puntual\r\nFN:José Ñandú\r\nEND:VCARD\r\n"

        assertEquals("Cliente frecuente y puntual", parseVCardContact(vcard).note)
    }

    @Test
    fun `escaped comma semicolon and newline are unescaped in every field`() {
        val vcard = "BEGIN:VCARD\r\nFN:Doe\\, Jr.\\;Esq.\r\nNOTE:Line one\\nLine two\r\nEND:VCARD\r\n"

        val contact = parseVCardContact(vcard)
        assertEquals("Doe, Jr.;Esq.", contact.name)
        assertEquals("Line one\nLine two", contact.note)
    }

    @Test
    fun `more than the list cap worth of TEL entries is trimmed to the cap`() {
        val telLines = (1..15).joinToString("") { "TEL:+5411000000$it\r\n" }
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\n${telLines}END:VCARD\r\n"

        assertEquals(MAX_CONTENT_LIST_ENTRIES, parseVCardContact(vcard).phones.size)
    }

    @Test
    fun `an absurdly long note is trimmed to the value cap`() {
        val longNote = "a".repeat(2000)
        val vcard = "BEGIN:VCARD\r\nFN:José Ñandú\r\nNOTE:$longNote\r\nEND:VCARD\r\n"

        assertEquals(MAX_CONTENT_VALUE_LENGTH, parseVCardContact(vcard).note?.length)
    }

    @Test
    fun `malformed text never throws and yields a contact with no fields`() {
        assertEquals(ScannedContent.Contact(null), parseVCardContact("garbage, no structure at all"))
    }

    @Test
    fun `a quoted GEO parameter containing a colon does not break ADR value parsing`() {
        // RFC 6350's own ADR example: the ':' inside the quoted GEO parameter value must
        // not be mistaken for the name/value separator.
        val vcard = "BEGIN:VCARD\r\n" +
            "FN:José Ñandú\r\n" +
            "ADR;GEO=\"geo:37.386013,-122.082932\":;;Suite D2-630;2875 Laurel Street;Mountain View;CA;94040;USA\r\n" +
            "END:VCARD\r\n"

        assertEquals(
            listOf("Suite D2-630, 2875 Laurel Street, Mountain View, CA, 94040, USA"),
            parseVCardContact(vcard).addresses,
        )
    }

    @Test
    fun `an unterminated quoted parameter does not throw and yields no address for that line`() {
        val vcard = "BEGIN:VCARD\r\n" +
            "FN:José Ñandú\r\n" +
            "ADR;GEO=\"geo:37.386013,-122.082932:;;Suite D2-630\r\n" +
            "END:VCARD\r\n"

        assertEquals(emptyList(), parseVCardContact(vcard).addresses)
    }
}
