package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [parseMeCardContact] covers the MeCard basics: `N` (first name first), TEL, EMAIL, URL,
 * ADR, BDAY, NOTE, and `NICKNAME` deliberately ignored. Test data is invented, never real
 * personal data.
 */
class MeCardParserTest {

    @Test
    fun `N becomes the contact name - first name first`() {
        val mecard = "MECARD:N:Ñandú,José Martín;;"

        assertEquals(ScannedContent.Contact("José Martín Ñandú"), parseMeCardContact(mecard))
    }

    @Test
    fun `no N field is a nameless contact`() {
        val mecard = "MECARD:TEL:+541122334455;;"

        assertEquals(null, parseMeCardContact(mecard).name)
    }

    @Test
    fun `TEL - EMAIL and URL become their own list - multiple entries kept in order`() {
        val mecard = "MECARD:N:Ñandú,José;TEL:+541100000001;TEL:+541100000002;EMAIL:jose@example.test;URL:https://example.test/jose;;"

        val contact = parseMeCardContact(mecard)
        assertEquals(listOf("+541100000001", "+541100000002"), contact.phones)
        assertEquals(listOf("jose@example.test"), contact.emails)
        assertEquals(listOf("https://example.test/jose"), contact.urls)
    }

    @Test
    fun `ADR - BDAY and NOTE are kept`() {
        val mecard = "MECARD:N:Ñandú,José;ADR:Calle Falsa 123;BDAY:19800101;NOTE:Cliente frecuente;;"

        val contact = parseMeCardContact(mecard)
        assertEquals(listOf("Calle Falsa 123"), contact.addresses)
        assertEquals("19800101", contact.birthday)
        assertEquals("Cliente frecuente", contact.note)
    }

    @Test
    fun `NICKNAME is ignored - it has no field in the model`() {
        val mecard = "MECARD:N:Ñandú,José;NICKNAME:Pepe;;"

        assertEquals(ScannedContent.Contact("José Ñandú"), parseMeCardContact(mecard))
    }

    @Test
    fun `escaped comma and semicolon in the name are unescaped`() {
        val mecard = "MECARD:N:Doe\\, Jr.\\;Esq.,José;;"

        assertEquals("José Doe, Jr.;Esq.", parseMeCardContact(mecard).name)
    }

    @Test
    fun `malformed text never throws and yields a contact with no fields`() {
        assertEquals(ScannedContent.Contact(null), parseMeCardContact("not a mecard at all"))
    }
}
